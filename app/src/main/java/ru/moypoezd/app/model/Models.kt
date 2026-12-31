package ru.moypoezd.app.model

import org.json.JSONArray
import org.json.JSONObject

enum class Source(val label: String) {
    YANDEX("Яндекс.Расписания"),
    RZD("РЖД")
}

data class Station(
    val code: String,
    val title: String,
    val subtitle: String = "",
    val expressCode: String? = null,
)

/** Рейс между выбранными станциями (результат поиска). Время — epoch ms, смещения — минуты от UTC. */
data class Segment(
    val source: Source,
    val uid: String,
    val number: String,
    val title: String,
    val kind: String,
    val info: String,
    val fromCode: String,
    val fromTitle: String,
    val toCode: String,
    val toTitle: String,
    val departure: Long,
    val depOffset: Int,
    val arrival: Long,
    val arrOffset: Int,
    val startDate: String,
)

data class Stop(
    val code: String,
    val title: String,
    val arrival: Long?,
    val departure: Long?,
    val offset: Int,
    val stopMin: Int?,
    val platform: String = "",
)

data class Trip(
    val id: String,
    val segment: Segment,
    val stops: List<Stop>,
    val fromIndex: Int,
    val toIndex: Int,
    val savedAt: Long,
    val partial: Boolean = false,
)

val Trip.fromStop: Stop get() = stops[fromIndex]
val Trip.toStop: Stop get() = stops[toIndex]
val Trip.startTime: Long get() = fromStop.departure ?: fromStop.arrival ?: segment.departure
val Trip.endTime: Long get() = toStop.arrival ?: toStop.departure ?: segment.arrival

// ---------- JSON helpers ----------

fun JSONObject.str(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val v = optString(key, "")
    return if (v.isBlank() || v == "null") null else v
}

fun JSONObject.strAny(vararg keys: String): String? {
    for (k in keys) {
        val v = str(k)
        if (v != null) return v
    }
    return null
}

fun JSONObject.obj(key: String): JSONObject? = if (has(key) && !isNull(key)) optJSONObject(key) else null
fun JSONObject.arr(key: String): JSONArray? = if (has(key) && !isNull(key)) optJSONArray(key) else null
fun JSONObject.longOrNull(key: String): Long? = if (has(key) && !isNull(key)) optLong(key) else null
fun JSONObject.intOrNull(key: String): Int? {
    if (!has(key) || isNull(key)) return null
    val v = opt(key)
    return when (v) {
        is Number -> v.toInt()
        is String -> v.trim().toDoubleOrNull()?.toInt()
        else -> null
    }
}

inline fun <T> JSONArray.mapObjects(f: (JSONObject) -> T?): List<T> {
    val out = ArrayList<T>()
    for (i in 0 until length()) {
        val o = optJSONObject(i) ?: continue
        val r = f(o)
        if (r != null) out.add(r)
    }
    return out
}

// ---------- Serialization ----------

fun Station.toJson(): JSONObject = JSONObject()
    .put("code", code)
    .put("title", title)
    .put("subtitle", subtitle)
    .put("express", expressCode ?: "")

fun stationFromJson(o: JSONObject) = Station(
    code = o.optString("code"),
    title = o.optString("title"),
    subtitle = o.optString("subtitle"),
    expressCode = o.str("express"),
)

fun Segment.toJson(): JSONObject = JSONObject()
    .put("source", source.name)
    .put("uid", uid)
    .put("number", number)
    .put("title", title)
    .put("kind", kind)
    .put("info", info)
    .put("fromCode", fromCode)
    .put("fromTitle", fromTitle)
    .put("toCode", toCode)
    .put("toTitle", toTitle)
    .put("departure", departure)
    .put("depOffset", depOffset)
    .put("arrival", arrival)
    .put("arrOffset", arrOffset)
    .put("startDate", startDate)

fun segmentFromJson(o: JSONObject) = Segment(
    source = runCatching { Source.valueOf(o.optString("source")) }.getOrDefault(Source.YANDEX),
    uid = o.optString("uid"),
    number = o.optString("number"),
    title = o.optString("title"),
    kind = o.optString("kind", "train"),
    info = o.optString("info"),
    fromCode = o.optString("fromCode"),
    fromTitle = o.optString("fromTitle"),
    toCode = o.optString("toCode"),
    toTitle = o.optString("toTitle"),
    departure = o.optLong("departure"),
    depOffset = o.optInt("depOffset", 180),
    arrival = o.optLong("arrival"),
    arrOffset = o.optInt("arrOffset", 180),
    startDate = o.optString("startDate"),
)

fun Stop.toJson(): JSONObject {
    val o = JSONObject()
        .put("code", code)
        .put("title", title)
        .put("offset", offset)
        .put("platform", platform)
    if (arrival != null) o.put("arr", arrival)
    if (departure != null) o.put("dep", departure)
    if (stopMin != null) o.put("stopMin", stopMin)
    return o
}

fun stopFromJson(o: JSONObject) = Stop(
    code = o.optString("code"),
    title = o.optString("title"),
    arrival = o.longOrNull("arr"),
    departure = o.longOrNull("dep"),
    offset = o.optInt("offset", 180),
    stopMin = o.intOrNull("stopMin"),
    platform = o.optString("platform"),
)

fun Trip.toJson(): JSONObject {
    val a = JSONArray()
    stops.forEach { a.put(it.toJson()) }
    return JSONObject()
        .put("id", id)
        .put("segment", segment.toJson())
        .put("stops", a)
        .put("fromIndex", fromIndex)
        .put("toIndex", toIndex)
        .put("savedAt", savedAt)
        .put("partial", partial)
}

fun tripFromJson(o: JSONObject): Trip {
    val stops = o.getJSONArray("stops").mapObjects { stopFromJson(it) }
    val fi = o.optInt("fromIndex").coerceIn(0, stops.lastIndex)
    val ti = o.optInt("toIndex", stops.lastIndex).coerceIn(fi, stops.lastIndex)
    return Trip(
        id = o.getString("id"),
        segment = segmentFromJson(o.getJSONObject("segment")),
        stops = stops,
        fromIndex = fi,
        toIndex = ti,
        savedAt = o.optLong("savedAt"),
        partial = o.optBoolean("partial"),
    )
}
