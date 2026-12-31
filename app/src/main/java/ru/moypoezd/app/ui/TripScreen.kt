package ru.moypoezd.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.moypoezd.app.model.Stop
import ru.moypoezd.app.model.Trip
import ru.moypoezd.app.model.endTime
import ru.moypoezd.app.model.fromStop
import ru.moypoezd.app.model.startTime
import ru.moypoezd.app.model.toStop
import ru.moypoezd.app.ui.theme.C
import ru.moypoezd.app.ui.theme.HeroBrush
import ru.moypoezd.app.util.TimeFmt

private data class NextInfo(
    val label: String,
    val index: Int,
    val time: Long?,
    val countdown: String?,
)

private fun computeNext(trip: Trip, now: Long): NextInfo {
    val start = trip.startTime
    val end = trip.endTime
    if (now < start) {
        return NextInfo("Отправление через", trip.fromIndex, start, TimeFmt.duration(start - now))
    }
    if (now >= end) return NextInfo("Вы прибыли", trip.toIndex, end, null)
    for (i in (trip.fromIndex + 1)..trip.toIndex) {
        val st = trip.stops[i]
        val arr = st.arrival ?: st.departure ?: continue
        if (arr > now) {
            val label = if (i == trip.toIndex) "Прибытие через" else "Следующая остановка через"
            return NextInfo(label, i, arr, TimeFmt.duration(arr - now))
        }
        val dep = st.departure
        if (dep != null && dep > now) {
            return NextInfo("Стоянка · отправление через", i, dep, TimeFmt.duration(dep - now))
        }
    }
    return NextInfo("Прибытие через", trip.toIndex, end, TimeFmt.duration(end - now))
}

/** Основное время остановки: для станции посадки — отправление, для остальных — прибытие. */
private fun mainTime(trip: Trip, index: Int): Long? {
    val st = trip.stops[index]
    return if (index == trip.fromIndex) st.departure ?: st.arrival else st.arrival ?: st.departure
}

@Composable
fun TripScreen(s: UiState, vm: MainViewModel) {
    val trip = s.trip
    val now = rememberNow(5_000)
    var full by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar(
            title = trip?.let { "№ ${it.segment.number} · ${kindLabel(it.segment.kind)}" } ?: "Поезд",
            subtitle = trip?.segment?.title,
            onBack = { vm.back() },
        ) {
            IconButton(onClick = { vm.refreshTrip() }, enabled = !s.tripLoading && trip != null) {
                if (s.tripLoading) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = C.Yellow)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "Обновить", tint = C.Sub)
                }
            }
        }

        if (trip == null) {
            CenterLoading("Загружаем остановки…")
            return@Column
        }

        val next = computeNext(trip, now)
        val indices = if (full) trip.stops.indices.toList() else (trip.fromIndex..trip.toIndex).toList()

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item { TripHero(trip, next, now) }
            s.tripNote?.let { note ->
                item {
                    Column(Modifier.padding(top = 12.dp)) { NoteBanner(note) }
                }
            }
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        if (full) "Весь маршрут" else "Ваши остановки · ${trip.toIndex - trip.fromIndex + 1}",
                        style = MaterialTheme.typography.titleSmall, color = C.Sub,
                        modifier = Modifier.weight(1f),
                    )
                    if (trip.stops.size > trip.toIndex - trip.fromIndex + 1) {
                        FilterChip(
                            selected = full,
                            onClick = { full = !full },
                            label = { Text("Весь маршрут") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = C.Yellow,
                                selectedLabelColor = C.OnAccent,
                            ),
                        )
                    }
                }
            }
            items(indices, key = { it }) { i ->
                StopRow(
                    trip = trip,
                    index = i,
                    first = i == indices.first(),
                    last = i == indices.last(),
                    isNext = i == next.index && now < trip.endTime,
                    now = now,
                )
            }
            item {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Info, contentDescription = null, tint = C.Sub, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "Источник: ${trip.segment.source.label}. Сохранено ${TimeFmt.deviceDateTime(trip.savedAt)}. " +
                            "Время по расписанию, без учёта опозданий.",
                        style = MaterialTheme.typography.labelSmall, color = C.Sub,
                    )
                }
            }
        }
    }
}

@Composable
private fun TripHero(trip: Trip, next: NextInfo, now: Long) {
    val start = trip.startTime
    val end = trip.endTime
    val progress = if (end > start) ((now - start).toFloat() / (end - start)).coerceIn(0f, 1f) else 0f
    val nextStop = trip.stops[next.index]

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(HeroBrush)
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    trip.fromStop.title, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TimePair(start, trip.fromStop.offset, big = false)
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(
                    trip.toStop.title, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                TimePair(end, trip.toStop.offset, big = false, align = Alignment.End)
            }
        }
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = C.Yellow,
            trackColor = Color.White.copy(alpha = 0.12f),
        )
        Text(
            "в пути ${TimeFmt.duration(end - start)}" +
                if (now in start until end) " · осталось ${TimeFmt.duration(end - now)}" else "",
            style = MaterialTheme.typography.labelSmall, color = C.Sub,
            modifier = Modifier.padding(top = 6.dp),
        )

        Spacer(Modifier.height(16.dp))
        Text(next.label, style = MaterialTheme.typography.labelLarge, color = C.Sub)
        if (next.countdown != null) {
            Text(
                next.countdown,
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = C.Yellow,
            )
        }
        Text(
            nextStop.title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
        )
        if (next.time != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "местное ${TimeFmt.hm(next.time, nextStop.offset)} · МСК ${TimeFmt.hm(next.time, TimeFmt.MSK)}" +
                    (nextStop.stopMin?.takeIf { it > 0 }?.let { " · стоянка $it мин" } ?: ""),
                style = MaterialTheme.typography.bodyMedium, color = C.Text,
            )
        }
    }
}

@Composable
private fun StopRow(trip: Trip, index: Int, first: Boolean, last: Boolean, isNext: Boolean, now: Long) {
    val st: Stop = trip.stops[index]
    val inSegment = index in trip.fromIndex..trip.toIndex
    val endpoint = index == trip.fromIndex || index == trip.toIndex
    val main = mainTime(trip, index)
    val leaveTime = st.departure ?: st.arrival ?: 0L
    val passed = leaveTime < now && !isNext

    val (status, statusColor) = when {
        main == null -> "" to C.Sub
        main > now -> "через ${TimeFmt.duration(main - now)}" to (if (isNext) C.Yellow else C.Text)
        st.departure != null && st.departure > now -> "стоянка · отправление через ${TimeFmt.duration(st.departure - now)}" to C.Teal
        index == trip.fromIndex -> "отправились" to C.Sub
        else -> "пройдена" to C.Sub
    }

    val dotColor = when {
        isNext -> C.Yellow
        passed -> C.Sub
        endpoint -> C.Teal
        else -> C.Text
    }
    val lineColor = if (inSegment) C.Line else C.Line.copy(alpha = 0.4f)

    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .alpha(if (!inSegment) 0.45f else if (passed) 0.55f else 1f)
    ) {
        Canvas(Modifier.width(30.dp).fillMaxHeight()) {
            val x = size.width / 2
            val cy = 26.dp.toPx()
            val w = 3.dp.toPx()
            if (!first) drawLine(lineColor, Offset(x, 0f), Offset(x, cy), strokeWidth = w)
            if (!last) drawLine(lineColor, Offset(x, cy), Offset(x, size.height), strokeWidth = w)
            val r = if (endpoint || isNext) 7.dp.toPx() else 5.dp.toPx()
            drawCircle(dotColor, radius = r, center = Offset(x, cy))
            if (isNext) {
                drawCircle(
                    C.Yellow.copy(alpha = 0.35f), radius = r + 5.dp.toPx(), center = Offset(x, cy),
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(start = 6.dp, top = 12.dp, bottom = 12.dp)
                .then(
                    if (isNext) Modifier.clip(RoundedCornerShape(14.dp)).background(C.Yellow.copy(alpha = 0.08f))
                    else Modifier
                )
                .padding(horizontal = if (isNext) 10.dp else 0.dp, vertical = if (isNext) 6.dp else 0.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    st.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (endpoint || isNext) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (main != null) {
                    Text(
                        TimeFmt.hm(main, st.offset),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val details = buildList {
                    if (st.arrival != null && st.departure != null && (st.stopMin ?: 0) > 0) {
                        add("${TimeFmt.hm(st.arrival, st.offset)}–${TimeFmt.hm(st.departure, st.offset)}")
                        add("стоянка ${st.stopMin} мин")
                    }
                    if (st.platform.isNotBlank()) add("путь/пл. ${st.platform}")
                }.joinToString(" · ")
                Text(
                    details, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                    modifier = Modifier.weight(1f),
                )
                if (main != null) {
                    Text(
                        if (st.offset == TimeFmt.MSK) "МСК" else "МСК ${TimeFmt.hm(main, TimeFmt.MSK)}",
                        style = MaterialTheme.typography.labelSmall, color = C.Sub,
                    )
                }
            }
            if (status.isNotEmpty()) {
                Text(
                    status, style = MaterialTheme.typography.labelLarge, color = statusColor,
                    fontWeight = if (isNext) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
