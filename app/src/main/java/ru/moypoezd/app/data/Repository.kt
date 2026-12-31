package ru.moypoezd.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.model.Source
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Stop
import ru.moypoezd.app.model.Trip
import java.io.IOException
import java.time.LocalDate

data class SearchResult(
    val segments: List<Segment>,
    val source: Source?,
    /** Не null, если сеть недоступна и показан сохранённый ранее результат. */
    val cachedAt: Long?,
    val warning: String?,
)

class Repository(ctx: Context) {
    val storage = Storage(ctx)
    private val yandex = YandexApi()
    private val rzd = RzdApi()

    suspend fun suggest(q: String): List<Station> = yandex.suggest(q)

    /** Яндекс → РЖД → сохранённый кэш. */
    suspend fun search(from: Station, to: Station, date: LocalDate): SearchResult {
        val key = "${from.code}|${to.code}|$date"
        val errors = ArrayList<String>()
        val apiKey = storage.apiKey

        if (apiKey.isNotBlank()) {
            try {
                val r = yandex.search(apiKey, from, to, date)
                io { storage.saveSearch(key, r) }
                return SearchResult(r, Source.YANDEX, null, null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errors += "Яндекс: " + humanError(e)
            }
        } else {
            errors += "Яндекс: не указан API-ключ (⚙ Настройки)"
        }

        try {
            val fc = rzd.expressCode(from) ?: throw IOException("станция «${from.title}» не найдена")
            val tc = rzd.expressCode(to) ?: throw IOException("станция «${to.title}» не найдена")
            val r = rzd.search(fc, tc, from.title, to.title, date)
            io { storage.saveSearch(key, r) }
            return SearchResult(r, Source.RZD, null, errors.joinToString("\n"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            errors += "РЖД: " + humanError(e)
        }

        val cached = io { storage.loadSearch(key) }
        if (cached != null) {
            return SearchResult(cached.first, cached.first.firstOrNull()?.source, cached.second, errors.joinToString("\n"))
        }
        throw IOException(errors.joinToString("\n"))
    }

    fun tripId(seg: Segment) =
        "${seg.source}_${seg.uid}_${seg.startDate}_${seg.fromCode}_${seg.toCode}"

    suspend fun loadTrip(seg: Segment): Trip {
        val stops = when (seg.source) {
            Source.YANDEX -> yandex.thread(storage.apiKey, seg)
            Source.RZD -> rzd.route(seg)
        }
        if (stops.isEmpty()) throw IOException("пустой маршрут")

        var fi = stops.indexOfFirst { it.code.isNotEmpty() && it.code == seg.fromCode }
        if (fi < 0) fi = stops.indexOfFirst { it.departure == seg.departure }
        if (fi < 0) fi = stops.indexOfFirst { sameName(it.title, seg.fromTitle) }
        if (fi < 0) fi = 0
        var ti = stops.indexOfLast { it.code.isNotEmpty() && it.code == seg.toCode }
        if (ti < fi) ti = stops.indexOfLast { it.arrival == seg.arrival }
        if (ti < fi) ti = stops.indexOfLast { sameName(it.title, seg.toTitle) }
        if (ti < fi) ti = stops.lastIndex

        val trip = Trip(tripId(seg), seg, stops, fi, ti, System.currentTimeMillis())
        io { storage.saveTrip(trip) }
        return trip
    }

    /** Если остановки загрузить не удалось — сохраняем хотя бы отправление и прибытие. */
    suspend fun partialTrip(seg: Segment): Trip {
        val stops = listOf(
            Stop(seg.fromCode, seg.fromTitle, null, seg.departure, seg.depOffset, null),
            Stop(seg.toCode, seg.toTitle, seg.arrival, null, seg.arrOffset, null),
        )
        val trip = Trip(tripId(seg), seg, stops, 0, 1, System.currentTimeMillis(), partial = true)
        io {
            if (storage.trip(trip.id) == null) storage.saveTrip(trip)
            Unit
        }
        return trip
    }

    private fun sameName(a: String, b: String): Boolean {
        fun n(s: String) = s.lowercase().replace('ё', 'е').replace(Regex("[^a-zа-я0-9]"), "")
        val x = n(a)
        val y = n(b)
        return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.startsWith(y) || y.startsWith(x))
    }

    private suspend fun <T> io(block: () -> T): T = withContext(Dispatchers.IO) { block() }
}
