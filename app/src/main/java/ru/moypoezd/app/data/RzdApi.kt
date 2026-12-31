package ru.moypoezd.app.data

import org.json.JSONObject
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.model.Source
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Stop
import ru.moypoezd.app.model.arr
import ru.moypoezd.app.model.intOrNull
import ru.moypoezd.app.model.mapObjects
import ru.moypoezd.app.model.str
import ru.moypoezd.app.model.strAny
import ru.moypoezd.app.util.TimeFmt
import ru.moypoezd.app.util.TimeFmt.MSK
import ru.moypoezd.app.util.parseTime
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Запасной источник: неофициальный API сайта ticket.rzd.ru.
 * Только поезда дальнего следования. Формат может меняться, поэтому разбор максимально мягкий.
 */
class RzdApi {
    private val headers = mapOf(
        "Origin" to "https://ticket.rzd.ru",
        "Referer" to "https://ticket.rzd.ru/",
        "Accept" to "application/json, text/plain, */*",
    )

    /** Код «Экспресс-3» для станции (по названию). */
    suspend fun expressCode(st: Station): String? {
        st.expressCode?.let { return it }
        val q = st.title.replace(Regex("\\(.*?\\)"), " ").replace('-', ' ').trim()
        val url = "https://ticket.rzd.ru/api/v1/suggests?Query=${Http.enc(q)}" +
            "&TransportType=rail,suburban&GroupResults=true&RailwaySortPriority=true&SynonymOn=1&Language=ru"
        val o = JSONObject(Http.get(url, headers))
        val groups = if (st.code.startsWith("c")) listOf("city", "train") else listOf("train", "city")
        for (g in groups) {
            val a = o.arr(g) ?: continue
            for (i in 0 until a.length()) {
                val x = a.optJSONObject(i) ?: continue
                val c = x.strAny("expressCode", "ExpressCode", "code")
                if (c != null && c.all { it.isDigit() }) return c
            }
        }
        return null
    }

    suspend fun search(
        fromCode: String, toCode: String, fromTitle: String, toTitle: String, date: LocalDate,
    ): List<Segment> {
        val body = JSONObject()
            .put("Origin", fromCode)
            .put("Destination", toCode)
            .put("DepartureDate", "${date}T00:00:00")
            .put("TimeFrom", 0)
            .put("TimeTo", 24)
            .put("CarGrouping", "DontGroup")
            .put("GetByLocalTime", true)
            .put("SpecialPlacesDemand", "StandardPlacesAndForDisabledPersons")
            .put("CarIssuingType", "All")
            .put("GetTrainsFromSchedule", true)
        val o = JSONObject(
            Http.postJson(
                "https://ticket.rzd.ru/apib2b/p/Railway/V1/Search/TrainPricing?service_provider=B2B_RZD",
                body.toString(), headers,
            )
        )
        val trains = o.arr("Trains") ?: return emptyList()
        return trains.mapObjects { t ->
            val number = t.strAny("DisplayTrainNumber", "TrainNumber") ?: return@mapObjects null
            val depM = parseTime(t.str("DepartureDateTime")) ?: return@mapObjects null
            val arrM = parseTime(t.str("ArrivalDateTime")) ?: return@mapObjects null
            val depL = parseTime(t.str("LocalDepartureDateTime"))
            val arrL = parseTime(t.str("LocalArrivalDateTime"))
            val depOff = depL?.let { TimeFmt.roundTo15(Duration.between(depM.local, it.local).toMinutes().toInt() + MSK) } ?: MSK
            val arrOff = arrL?.let { TimeFmt.roundTo15(Duration.between(arrM.local, it.local).toMinutes().toInt() + MSK) } ?: MSK
            val route = listOfNotNull(t.str("InitialStationName"), t.str("FinalStationName"))
                .joinToString(" — ")
            val info = listOfNotNull(
                t.str("TrainName")?.let { "«$it»" },
                t.strAny("CarrierDisplayName", "Carrier"),
            ).joinToString(" · ")
            Segment(
                source = Source.RZD,
                uid = t.str("TrainNumber") ?: number,
                number = number,
                title = route.ifBlank { "$fromTitle — $toTitle" },
                kind = "train",
                info = info,
                fromCode = t.str("OriginStationCode") ?: fromCode,
                fromTitle = t.strAny("OriginStationName", "OriginName") ?: fromTitle,
                toCode = t.str("DestinationStationCode") ?: toCode,
                toTitle = t.strAny("DestinationStationName", "DestinationName") ?: toTitle,
                departure = depM.epoch(MSK),
                depOffset = depOff,
                arrival = arrM.epoch(MSK),
                arrOffset = arrOff,
                startDate = depL?.local?.toLocalDate()?.toString() ?: date.toString(),
            )
        }
    }

    suspend fun route(seg: Segment): List<Stop> {
        val body = JSONObject()
            .put("TrainNumber", seg.uid)
            .put("Origin", seg.fromCode)
            .put("Destination", seg.toCode)
            .put("DepartureDate", "${seg.startDate}T00:00:00")
        val o = JSONObject(
            Http.postJson(
                "https://ticket.rzd.ru/apib2b/p/Railway/V1/Search/TrainRoute?service_provider=B2B_RZD",
                body.toString(), headers,
            )
        )
        val route = o.arr("Routes")?.optJSONObject(0) ?: throw IOException("РЖД не вернул маршрут")
        val stops = route.arr("RouteStops") ?: throw IOException("РЖД не вернул остановки")

        val baseDate = runCatching { LocalDate.parse(seg.startDate) }.getOrDefault(LocalDate.now())
        var mskCursor: LocalDateTime? = null
        var localCursor: LocalDateTime? = null

        // Поддержка как полных дат, так и «HH:mm» (тогда считаем переходы через полночь).
        fun resolve(s: String?, local: Boolean): LocalDateTime? {
            if (s.isNullOrBlank()) return null
            val p = parseTime(s)
            val cursor = if (local) localCursor else mskCursor
            val result: LocalDateTime = if (p != null) {
                p.local
            } else {
                val m = Regex("(\\d{1,2}):(\\d{2})").find(s) ?: return null
                val h = m.groupValues[1].toInt()
                val mi = m.groupValues[2].toInt()
                var t = (cursor?.toLocalDate() ?: baseDate).atTime(h % 24, mi)
                if (cursor != null && t.isBefore(cursor)) t = t.plusDays(1)
                t
            }
            if (local) localCursor = result else mskCursor = result
            return result
        }

        return stops.mapObjects { st ->
            val arrM = resolve(st.str("ArrivalTime"), false)
            val depM = resolve(st.str("DepartureTime"), false)
            val arrL = resolve(st.str("LocalArrivalTime"), true)
            val depL = resolve(st.str("LocalDepartureTime"), true)
            val refM = arrM ?: depM ?: return@mapObjects null
            val refL = arrL ?: depL
            val off = if (refL != null) {
                TimeFmt.roundTo15(Duration.between(refM, refL).toMinutes().toInt() + MSK)
            } else MSK
            val z = TimeFmt.zone(MSK)
            val arrival = arrM?.toInstant(z)?.toEpochMilli()
            val departure = depM?.toInstant(z)?.toEpochMilli()
            Stop(
                code = st.strAny("StationCode", "Code") ?: "",
                title = st.strAny("StationName", "Name") ?: "—",
                arrival = arrival,
                departure = departure,
                offset = off,
                stopMin = st.intOrNull("StopDuration")
                    ?: if (arrival != null && departure != null) ((departure - arrival) / 60_000).toInt() else null,
            )
        }
    }
}
