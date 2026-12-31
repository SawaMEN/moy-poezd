package ru.moypoezd.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object TimeFmt {
    const val MSK = 180

    private val ru: Locale = Locale.forLanguageTag("ru")
    private val hmF = DateTimeFormatter.ofPattern("HH:mm", ru)
    private val dayLongF = DateTimeFormatter.ofPattern("d MMMM, EEEE", ru)
    private val dayShortF = DateTimeFormatter.ofPattern("d MMM", ru)
    private val dateTimeF = DateTimeFormatter.ofPattern("d MMM HH:mm", ru)

    fun zone(offsetMin: Int): ZoneOffset = ZoneOffset.ofTotalSeconds(offsetMin * 60)

    fun hm(t: Long, offsetMin: Int): String =
        Instant.ofEpochMilli(t).atOffset(zone(offsetMin)).format(hmF)

    fun dayShort(t: Long, offsetMin: Int): String =
        Instant.ofEpochMilli(t).atOffset(zone(offsetMin)).format(dayShortF)

    fun dayShort(d: LocalDate): String = d.format(dayShortF)
    fun dayLong(d: LocalDate): String = d.format(dayLongF)

    /** Дата/время в часовом поясе устройства — для «сохранено …». */
    fun deviceDateTime(t: Long): String =
        Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).format(dateTimeF)

    /** «МСК», «МСК+4», «МСК−1». */
    fun offsetLabel(offsetMin: Int): String {
        val d = offsetMin - MSK
        if (d == 0) return "МСК"
        val a = abs(d)
        val v = if (a % 60 == 0) "${a / 60}" else "${a / 60}:${"%02d".format(a % 60)}"
        return "МСК" + (if (d > 0) "+" else "−") + v
    }

    /** Длительность с округлением вверх до минуты: «47 мин», «1 ч 05 мин», «2 д 3 ч». */
    fun duration(ms: Long): String {
        if (ms <= 0) return "0 мин"
        val totalMin = (ms + 59_999) / 60_000
        val d = totalMin / 1440
        val h = (totalMin % 1440) / 60
        val m = totalMin % 60
        return when {
            d > 0 -> if (h > 0) "$d д $h ч" else "$d д"
            h > 0 -> if (m > 0) "$h ч ${"%02d".format(m)} мин" else "$h ч"
            else -> "$m мин"
        }
    }

    fun roundTo15(min: Int): Int = ((min / 15.0).roundToInt()) * 15
}

data class ParsedTime(val local: LocalDateTime, val offset: Int?) {
    fun epoch(offsetMin: Int): Long = local.toInstant(TimeFmt.zone(offsetMin)).toEpochMilli()
}

/** Разбирает «2027-01-02 05:30:00», «2027-01-02T05:30:00», «2027-01-02T05:30:00+07:00». */
fun parseTime(s: String?): ParsedTime? {
    if (s.isNullOrBlank() || s == "null") return null
    val t = s.trim().replace(' ', 'T')
    try {
        val o = OffsetDateTime.parse(t)
        return ParsedTime(o.toLocalDateTime(), o.offset.totalSeconds / 60)
    } catch (_: Exception) {
    }
    try {
        return ParsedTime(LocalDateTime.parse(t), null)
    } catch (_: Exception) {
    }
    return null
}
