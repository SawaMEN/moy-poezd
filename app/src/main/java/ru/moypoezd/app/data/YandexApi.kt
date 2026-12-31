package ru.moypoezd.app.data

import org.json.JSONArray
import org.json.JSONObject
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.model.Source
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Stop
import ru.moypoezd.app.model.arr
import ru.moypoezd.app.model.mapObjects
import ru.moypoezd.app.model.obj
import ru.moypoezd.app.model.str
import ru.moypoezd.app.util.ParsedTime
import ru.moypoezd.app.util.TimeFmt
import ru.moypoezd.app.util.TimeFmt.MSK
import ru.moypoezd.app.util.parseTime
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId

/** Официальный API Яндекс.Расписаний v3 + открытые подсказки станций. */
class YandexApi {
    private val base = "https://api.rasp.yandex.net/v3.0"

    private val excludedPrefixes = listOf(
        "авт", "аэроп", "а/п", "мор", "реч", "прист", "вертол", "порт",
    )

    /** Подсказки станций/городов (ключ не нужен). */
    suspend fun suggest(part: String): List<Station> {
        val url = "https://suggests.rasp.yandex.net/all_suggests?format=old&lang=ru&national_version=ru&part=" +
            Http.enc(part)
        val root = JSONArray(Http.get(url))
        val items = root.optJSONArray(1) ?: return emptyList()
        val out = ArrayList<Station>()
        for (i in 0 until items.length()) {
            val a = items.optJSONArray(i) ?: continue
            val code = a.optString(0)
            val title = a.optString(1)
            val full = a.optString(2)
            if (!(code.startsWith("c") || code.startsWith("s"))) continue
            val low = full.lowercase()
            if (excludedPrefixes.any { low.startsWith(it) }) continue
            out += Station(code = code, title = title, subtitle = full)
        }
        return out
    }

    /** Поезда и электрички между станциями на дату. */
    suspend fun search(key: String, from: Station, to: Station, date: LocalDate): List<Segment> {
        val all = ArrayList<Segment>()
        var lastError: Exception? = null
        var ok = 0
        for (type in listOf("train", "suburban")) {
            try {
                all += searchType(key, from, to, date, type)
                ok++
            } catch (e: HttpException) {
                // Неверный ключ — нет смысла пробовать второй тип
                if (e.code == 401 || e.code == 403 || e.body.contains("ключ")) throw e
                lastError = e
            } catch (e: IOException) {
                lastError = e
            }
        }
        if (ok == 0) throw lastError ?: IOException("Нет данных")
        return all.distinctBy { it.uid + "_" + it.departure }.sortedBy { it.departure }
    }

    private suspend fun searchType(
        key: String, from: Station, to: Station, date: LocalDate, type: String,
    ): List<Segment> {
        val out = ArrayList<Segment>()
        var offset = 0
        var pages = 0
        while (true) {
            val url = "$base/search/?apikey=${Http.enc(key)}&format=json&lang=ru_RU" +
                "&from=${Http.enc(from.code)}&to=${Http.enc(to.code)}&date=$date" +
                "&transport_types=$type&transfers=false&limit=200&offset=$offset"
            val o = JSONObject(Http.get(url))
            o.arr("segments")?.mapObjects { parseSegment(it, date) }?.let { out += it }
            val p = o.obj("pagination")
            val total = p?.optInt("total") ?: 0
            val limit = p?.optInt("limit") ?: 0
            pages++
            if (limit <= 0) break
            offset += limit
            if (offset >= total || pages >= 5) break
        }
        return out
    }

    private fun parseSegment(s: JSONObject, date: LocalDate): Segment? {
        val th = s.obj("thread") ?: return null
        val kind = th.str("transport_type") ?: "train"
        if (kind != "train" && kind != "suburban") return null
        val uid = th.str("uid") ?: return null
        val dep = parseTime(s.str("departure")) ?: return null
        val arr = parseTime(s.str("arrival")) ?: return null
        val depOff = dep.offset ?: MSK
        val arrOff = arr.offset ?: MSK
        val from = s.obj("from")
        val to = s.obj("to")
        val express = when (th.str("express_type")) {
            "express" -> "Экспресс"
            "aeroexpress" -> "Аэроэкспресс"
            else -> null
        }
        val info = listOfNotNull(
            express,
            th.obj("transport_subtype")?.str("title"),
            th.obj("carrier")?.str("title"),
            s.str("stops")?.takeIf { it.length < 60 },
        ).distinct().joinToString(" · ")
        return Segment(
            source = Source.YANDEX,
            uid = uid,
            number = th.str("number") ?: "",
            title = th.str("title") ?: "",
            kind = kind,
            info = info,
            fromCode = from?.str("code") ?: "",
            fromTitle = from?.str("title") ?: "",
            toCode = to?.str("code") ?: "",
            toTitle = to?.str("title") ?: "",
            departure = dep.epoch(depOff),
            depOffset = depOff,
            arrival = arr.epoch(arrOff),
            arrOffset = arrOff,
            startDate = s.str("start_date") ?: date.toString(),
        )
    }

    /** Все остановки нитки со временем и часовыми поясами станций. */
    suspend fun thread(key: String, seg: Segment): List<Stop> {
        val url = "$base/thread/?apikey=${Http.enc(key)}&format=json&lang=ru_RU&show_systems=all" +
            "&uid=${Http.enc(seg.uid)}&date=${seg.startDate}"
        val raw = JSONObject(Http.get(url)).arr("stops")?.mapObjects { it }
            ?: throw IOException("в ответе нет остановок")

        // Если ни смещения, ни часового пояса в ответе нет — дозапрашиваем в московском времени
        // и вычисляем смещение каждой станции как разницу.
        val needMsk = raw.any { st ->
            val t = parseTime(st.str("arrival") ?: st.str("departure"))
            t != null && t.offset == null && st.obj("station")?.str("time_zone") == null
        }
        val msk: List<JSONObject>? = if (needMsk) {
            try {
                JSONObject(Http.get("$url&result_timezone=Europe/Moscow")).arr("stops")?.mapObjects { it }
            } catch (e: Exception) {
                null
            }
        } else null

        return raw.mapIndexed { i, st ->
            val station = st.obj("station")
            val arrT = parseTime(st.str("arrival"))
            val depT = parseTime(st.str("departure"))
            val ref: ParsedTime? = arrT ?: depT
            val off = resolveOffset(ref, station?.str("time_zone"), msk?.getOrNull(i))
            val arrival = arrT?.epoch(arrT.offset ?: off)
            val departure = depT?.epoch(depT.offset ?: off)
            val stopMin = if (arrival != null && departure != null) {
                ((departure - arrival) / 60_000).toInt()
            } else null
            Stop(
                code = station?.str("code") ?: "",
                title = station?.str("title") ?: station?.str("popular_title") ?: "—",
                arrival = arrival,
                departure = departure,
                offset = off,
                stopMin = stopMin,
                platform = st.str("platform") ?: "",
            )
        }
    }

    private fun resolveOffset(ref: ParsedTime?, tz: String?, mskStop: JSONObject?): Int {
        if (ref == null) return MSK
        ref.offset?.let { return it }
        if (tz != null) {
            try {
                return ZoneId.of(tz).rules.getOffset(ref.local).totalSeconds / 60
            } catch (_: Exception) {
            }
        }
        if (mskStop != null) {
            val m = parseTime(mskStop.str("arrival") ?: mskStop.str("departure"))
            if (m != null) {
                val diff = Duration.between(m.local, ref.local).toMinutes().toInt()
                return TimeFmt.roundTo15(diff + MSK)
            }
        }
        return MSK
    }
}
