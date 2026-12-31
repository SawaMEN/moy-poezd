package ru.moypoezd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.moypoezd.app.model.Segment
import ru.moypoezd.app.ui.theme.C
import ru.moypoezd.app.util.TimeFmt

@Composable
fun ResultsScreen(s: UiState, vm: MainViewModel) {
    val now = rememberNow(15_000)
    Column(Modifier.fillMaxSize().systemBarsPadding()) {
        TopBar(
            title = "${s.from?.title ?: ""} → ${s.to?.title ?: ""}",
            subtitle = TimeFmt.dayLong(s.date) + if (s.number.isNotBlank()) " · № ${s.number}" else "",
            onBack = { vm.back() },
        ) {
            IconButton(onClick = { vm.search() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "Обновить", tint = C.Sub)
            }
        }

        val error = s.error
        when {
            s.searching -> CenterLoading("Загружаем расписание…\nПри плохой связи это может занять до минуты")
            error != null -> ErrorBox(error) { vm.search() }
            else -> {
                val listState = rememberLazyListState()
                val header = if (s.resultsNote != null) 1 else 0
                LaunchedEffect(s.results) {
                    val first = s.results.indexOfFirst { it.departure >= System.currentTimeMillis() }
                    if (first > 0) listState.scrollToItem(first + header)
                }
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (s.resultsNote != null) {
                        item { NoteBanner(s.resultsNote) }
                    }
                    if (s.results.isEmpty()) {
                        item { EmptyResults(s, vm) }
                    }
                    itemsIndexed(s.results, key = { i, seg -> "$i|${seg.uid}|${seg.departure}" }) { _, seg ->
                        SegmentCard(seg, now) { vm.openSegment(seg) }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyResults(s: UiState, vm: MainViewModel) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 40.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (s.number.isNotBlank() && s.totalFound > 0) {
            Text(
                "Поезд № ${s.number} не найден среди ${s.totalFound} рейсов на эту дату",
                textAlign = TextAlign.Center, color = C.Text,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { vm.clearNumberFilter() }) { Text("Показать все рейсы") }
        } else {
            Text(
                "На эту дату рейсов без пересадок не найдено.\nПопробуйте другую дату или станцию.",
                textAlign = TextAlign.Center, color = C.Sub,
            )
        }
    }
}

@Composable
private fun ErrorBox(text: String, onRetry: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Filled.ErrorOutline, contentDescription = null, tint = C.Red)
        Spacer(Modifier.height(12.dp))
        Text("Не удалось загрузить расписание", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(text, color = C.Sub, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(20.dp))
        GradientButton("Повторить", Icons.Filled.Refresh, Modifier.width(220.dp), onRetry)
    }
}

@Composable
private fun SegmentCard(seg: Segment, now: Long, onClick: () -> Unit) {
    val past = seg.departure < now
    Column(
        Modifier
            .fillMaxWidth()
            .alpha(if (past) 0.5f else 1f)
            .clip(RoundedCornerShape(20.dp))
            .background(C.Card)
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            NumberBadge(seg.number)
            Spacer(Modifier.width(10.dp))
            Text(
                kindLabel(seg.kind), style = MaterialTheme.typography.labelLarge,
                color = if (seg.kind == "suburban") C.Teal else C.Yellow,
            )
            Spacer(Modifier.weight(1f))
            Text(
                if (past) "ушёл" else "через ${TimeFmt.duration(seg.departure - now)}",
                style = MaterialTheme.typography.labelLarge,
                color = if (past) C.Sub else C.Yellow,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                TimePair(seg.departure, seg.depOffset)
                Text(
                    seg.fromTitle, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 6.dp)) {
                Text(
                    TimeFmt.duration(seg.arrival - seg.departure),
                    style = MaterialTheme.typography.labelSmall, color = C.Sub,
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(48.dp).height(2.dp).background(C.Line))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TimePair(seg.arrival, seg.arrOffset, align = Alignment.End)
                Text(
                    seg.toTitle, style = MaterialTheme.typography.bodySmall,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End,
                )
            }
        }
        val extra = listOf(seg.title, seg.info).filter { it.isNotBlank() }.joinToString(" · ")
        if (extra.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                extra, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
