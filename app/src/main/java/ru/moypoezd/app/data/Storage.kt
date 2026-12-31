package ru.moypoezd.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Trip
import ru.moypoezd.app.model.endTime
import ru.moypoezd.app.model.mapObjects
import ru.moypoezd.app.model.segmentFromJson
import ru.moypoezd.app.model.stationFromJson
import ru.moypoezd.app.model.toJson
import ru.moypoezd.app.model.tripFromJson
import java.io.File
import java.net.URLEncoder

/** Локальное хранилище: всё, что загружено, доступно без сети. */
class Storage(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("moypoezd", Context.MODE_PRIVATE)
    private val tripsDir = File(ctx.filesDir, "trips").apply { mkdirs() }
    private val searchDir = File(ctx.filesDir, "search").apply { mkdirs() }

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(v) = prefs.edit().putString("api_key", v.trim()).apply()

    var lastFrom: Station?
        get() = readStation("last_from")
        set(v) = writeStation("last_from", v)

    var lastTo: Station?
        get() = readStation("last_to")
        set(v) = writeStation("last_to", v)

    private fun readStation(key: String): Station? = try {
        prefs.getString(key, null)?.let { stationFromJson(JSONObject(it)) }
    } catch (_: Exception) {
        null
    }

    private fun writeStation(key: String, st: Station?) {
        prefs.edit().putString(key, st?.toJson()?.toString()).apply()
    }

    fun recentStations(): List<Station> = try {
        JSONArray(prefs.getString("recent", "[]")).mapObjects { stationFromJson(it) }
    } catch (_: Exception) {
        emptyList()
    }

    fun addRecent(st: Station): List<Station> {
        val list = (listOf(st) + recentStations().filter { it.code != st.code }).take(15)
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        prefs.edit().putString("recent", a.toString()).apply()
        return list
    }

    // ---------- Поездки ----------

    private fun fileName(id: String) = URLEncoder.encode(id, "UTF-8") + ".json"

    fun saveTrip(t: Trip) = write(File(tripsDir, fileName(t.id)), t.toJson().toString())

    fun trip(id: String): Trip? = read(File(tripsDir, fileName(id)))?.let {
        try {
            tripFromJson(JSONObject(it))
        } catch (_: Exception) {
            null
        }
    }

    fun trips(): List<Trip> = tripsDir.listFiles()
        ?.filter { it.name.endsWith(".json") }
        ?.mapNotNull { f ->
            try {
                tripFromJson(JSONObject(f.readText()))
            } catch (_: Exception) {
                null
            }
        } ?: emptyList()

    fun deleteTrip(id: String) {
        File(tripsDir, fileName(id)).delete()
    }

    // ---------- Кэш поиска ----------

    fun saveSearch(key: String, list: List<Segment>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        val o = JSONObject().put("savedAt", System.currentTimeMillis()).put("segments", a)
        write(File(searchDir, fileName(key)), o.toString())
    }

    fun loadSearch(key: String): Pair<List<Segment>, Long>? {
        val text = read(File(searchDir, fileName(key))) ?: return null
        return try {
            val o = JSONObject(text)
            o.getJSONArray("segments").mapObjects { segmentFromJson(it) } to o.optLong("savedAt")
        } catch (_: Exception) {
            null
        }
    }

    /** Чистим старый кэш поиска (>10 дней) и поездки, завершившиеся больше 7 дней назад. */
    fun cleanup() {
        val now = System.currentTimeMillis()
        searchDir.listFiles()?.forEach {
            if (now - it.lastModified() > 10L * 24 * 3600_000) it.delete()
        }
        trips().forEach {
            if (now - it.endTime > 7L * 24 * 3600_000) deleteTrip(it.id)
        }
    }

    private fun read(f: File): String? = if (f.exists()) {
        try {
            f.readText()
        } catch (_: Exception) {
            null
        }
    } else null

    private fun write(f: File, text: String) {
        val tmp = File(f.path + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) {
            f.writeText(text)
            tmp.delete()
        }
    }
}
