package ru.moypoezd.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.moypoezd.app.ui.theme.BgBrush
import ru.moypoezd.app.ui.theme.C

@Composable
fun App(vm: MainViewModel = viewModel()) {
    val s by vm.state.collectAsStateWithLifecycle()

    Box(Modifier.fillMaxSize().background(BgBrush)) {
        when (val sc = s.screen) {
            Screen.Home -> HomeScreen(s, vm)
            Screen.Results -> ResultsScreen(s, vm)
            Screen.TripView -> TripScreen(s, vm)
            is Screen.Picker -> StationPicker(s, vm, sc.forFrom)
        }
        if (s.showSettings) {
            SettingsDialog(
                current = s.apiKey,
                onSave = { vm.saveApiKey(it) },
                onDismiss = { vm.showSettings(false) },
            )
        }
    }

    BackHandler(enabled = s.screen != Screen.Home) { vm.back() }
}

@Composable
private fun SettingsDialog(current: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf(current) }
    val uri = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.Card,
        title = { Text("Источник расписания") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Основной источник — API Яндекс.Расписаний: поезда и электрички по всей России. " +
                        "Нужен бесплатный ключ (до 500 запросов в сутки).\n\n" +
                        "Без ключа или при ошибке используется запасной источник — РЖД " +
                        "(только поезда дальнего следования).",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = key,
                    onValueChange = { key = it },
                    label = { Text("API-ключ Яндекс.Расписаний") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    try {
                        uri.openUri("https://developer.tech.yandex.ru/services/")
                    } catch (_: Exception) {
                    }
                }) { Text("Получить ключ →") }
                Text(
                    "Кабинет разработчика Яндекса → «Подключить API» → «API Яндекс.Расписаний». " +
                        "Скопируйте ключ и вставьте сюда.",
                    style = MaterialTheme.typography.bodySmall, color = C.Sub,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(key) }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
