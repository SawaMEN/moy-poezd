package ru.moypoezd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.model.Trip
import ru.moypoezd.app.model.endTime
import ru.moypoezd.app.model.fromStop
import ru.moypoezd.app.model.startTime
import ru.moypoezd.app.model.toStop
import ru.moypoezd.app.ui.theme.AccentBrush
import ru.moypoezd.app.ui.theme.C
import ru.moypoezd.app.util.TimeFmt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun HomeScreen(s: UiState, vm: MainViewModel) {
    val now = rememberNow(15_000)
    var showDate by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().systemBarsPadding(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Header(onSettings = { vm.showSettings(true) }) }
        item { SearchCard(s, vm, onPickDate = { showDate = true }) }
        if (s.apiKey.isBlank()) {
            item {
                Box(Modifier.clickable { vm.showSettings(true) }) {
                    NoteBanner(
                        "Добавьте бесплатный ключ API Яндекс.Расписаний в настройках — тогда будут " +
                            "доступны электрички и точное расписание. Без ключа используется запасной " +
                            "источник РЖД (только поезда дальнего следования).",
                        icon = Icons.Filled.Key,
                    )
                }
            }
        }
        if (s.saved.isNotEmpty()) {
            item {
                Text(
                    "Сохранённые поездки · доступны без сети",
                    style = MaterialTheme.typography.titleSmall, color = C.Sub,
                    modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                )
            }
            items(s.saved, key = { it.id }) { t ->
                SavedTripCard(t, now, onOpen = { vm.openTrip(t) }, onDelete = { vm.deleteTrip(t.id) })
            }
        } else {
            item {
                Text(
                    "Выберите станции и найдите свой поезд. Открытое расписание сохранится на телефоне " +
                        "и будет работать даже без связи.",
                    style = MaterialTheme.typography.bodyMedium, color = C.Sub,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (showDate) {
        DateDialog(s.date, onPick = { vm.setDate(it) }, onDismiss = { showDate = false })
    }
}

@Composable
private fun Header(onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(AccentBrush),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Train, contentDescription = null, tint = C.OnAccent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("Мой поезд", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Расписание, которое работает без сети",
                style = MaterialTheme.typography.bodySmall, color = C.Sub,
            )
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Filled.Settings, contentDescription = "Настройки", tint = C.Sub)
        }
    }
}

@Composable
private fun SearchCard(s: UiState, vm: MainViewModel, onPickDate: () -> Unit) {
    val today = LocalDate.now()
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(C.Card)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StationRow("Откуда", s.from, C.Teal) { vm.openPicker(true) }
                StationRow("Куда", s.to, C.Yellow) { vm.openPicker(false) }
            }
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(C.Bg2)
                    .border(1.dp, C.Line, CircleShape)
                    .clickable { vm.swap() },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.SwapVert, contentDescription = "Поменять местами", tint = C.Yellow)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tomorrow = today.plusDays(1)
            val other = s.date != today && s.date != tomorrow
            DateChip("Сегодня", s.date == today, null, Modifier.weight(1f)) { vm.setDate(today) }
            DateChip("Завтра", s.date == tomorrow, null, Modifier.weight(1f)) { vm.setDate(tomorrow) }
            DateChip(
                if (other) TimeFmt.dayShort(s.date) else "Дата",
                other, Icons.Filled.CalendarMonth, Modifier.weight(1f), onPickDate,
            )
        }

        OutlinedTextField(
            value = s.number,
            onValueChange = { vm.setNumber(it) },
            label = { Text("Номер поезда (необязательно)") },
            placeholder = { Text("например 6001, 102М, 006Ч") },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (s.number.isNotEmpty()) {
                    IconButton(onClick = { vm.setNumber("") }) {
                        Icon(Icons.Filled.Close, contentDescription = "Очистить")
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { vm.search() }),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        s.homeMessage?.let {
            Text(it, color = C.Red, style = MaterialTheme.typography.bodySmall)
        }

        GradientButton("Найти расписание", Icons.Filled.Search) { vm.search() }
    }
}

@Composable
private fun StationRow(label: String, station: Station?, dot: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(C.Card2)
            .clickable(onClick = onClick)
            .padding(start = 14.dp, end = 60.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = C.Sub)
            Text(
                station?.title ?: "Выберите станцию",
                style = MaterialTheme.typography.titleMedium,
                color = if (station == null) C.Sub else C.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DateChip(
    text: String, selected: Boolean, icon: ImageVector?, modifier: Modifier, onClick: () -> Unit,
) {
    val fg = if (selected) C.OnAccent else C.Text
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(AccentBrush) else Modifier.background(C.Card2))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(text, color = fg, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let {
                    onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                onDismiss()
            }) { Text("Готово") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun SavedTripCard(t: Trip, now: Long, onOpen: () -> Unit, onDelete: () -> Unit) {
    val start = t.startTime
    val end = t.endTime
    val (status, color) = when {
        now < start -> "отправление через ${TimeFmt.duration(start - now)}" to C.Yellow
        now < end -> "в пути · до прибытия ${TimeFmt.duration(end - now)}" to C.Teal
        else -> "поездка завершена" to C.Sub
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(C.Card)
            .clickable(onClick = onOpen)
            .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NumberBadge(t.segment.number)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "${t.fromStop.title} → ${t.toStop.title}",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${TimeFmt.dayShort(start, t.fromStop.offset)} · ${TimeFmt.hm(start, t.fromStop.offset)} – " +
                    TimeFmt.hm(end, t.toStop.offset) + " (местное)",
                style = MaterialTheme.typography.bodySmall, color = C.Sub,
            )
            Spacer(Modifier.height(2.dp))
            Text(status, style = MaterialTheme.typography.labelMedium, color = color)
        }
        IconButton(onClick = onDelete) {
            Icon(Icons.Filled.Delete, contentDescription = "Удалить", tint = C.Sub)
        }
    }
}
