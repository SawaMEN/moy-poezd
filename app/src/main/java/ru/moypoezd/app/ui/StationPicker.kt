package ru.moypoezd.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationCity
import androidx.compose.material.icons.filled.Train
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ru.moypoezd.app.model.Station
import ru.moypoezd.app.ui.theme.C

@Composable
fun StationPicker(s: UiState, vm: MainViewModel, forFrom: Boolean) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        try {
            focus.requestFocus()
        } catch (_: Exception) {
        }
    }
    val short = s.pickerQuery.trim().length < 2
    val list = if (short) s.recent else s.suggestions

    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { vm.back() }) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
            }
            OutlinedTextField(
                value = s.pickerQuery,
                onValueChange = { vm.onPickerQuery(it) },
                placeholder = { Text(if (forFrom) "Откуда: город или станция" else "Куда: город или станция") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    if (s.pickerQuery.isNotEmpty()) {
                        IconButton(onClick = { vm.onPickerQuery("") }) {
                            Icon(Icons.Filled.Close, contentDescription = "Очистить")
                        }
                    }
                },
                modifier = Modifier.weight(1f).focusRequester(focus),
            )
        }
        if (s.suggestLoading) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = C.Yellow)
        } else {
            Spacer(Modifier.height(4.dp))
        }
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            if (s.suggestError != null && !short) {
                item {
                    Box(Modifier.padding(bottom = 8.dp)) { NoteBanner(s.suggestError) }
                }
            }
            if (short && s.recent.isNotEmpty()) {
                item {
                    Text(
                        "Недавние", style = MaterialTheme.typography.titleSmall, color = C.Sub,
                        modifier = Modifier.padding(8.dp),
                    )
                }
            }
            if (short && s.recent.isEmpty()) {
                item {
                    Text(
                        "Начните вводить название города или станции",
                        color = C.Sub, modifier = Modifier.padding(16.dp),
                    )
                }
            }
            if (!short && !s.suggestLoading && list.isEmpty() && s.suggestError == null) {
                item {
                    Text("Ничего не найдено", color = C.Sub, modifier = Modifier.padding(16.dp))
                }
            }
            items(list) { st -> StationItem(st) { vm.pickStation(st) } }
        }
    }
}

@Composable
private fun StationItem(st: Station, onClick: () -> Unit) {
    val isCity = st.code.startsWith("c")
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(C.Card2),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (isCity) Icons.Filled.LocationCity else Icons.Filled.Train,
                contentDescription = null,
                tint = if (isCity) C.Yellow else C.Teal,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                st.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val sub = if (isCity) "${st.subtitle} · все вокзалы" else st.subtitle
            if (sub.isNotBlank()) {
                Text(
                    sub, style = MaterialTheme.typography.bodySmall, color = C.Sub,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
