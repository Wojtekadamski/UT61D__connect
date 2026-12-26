package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.*
import java.util.Locale

@Composable
fun ProfileManagerDialog(
    profiles: List<MeasurementProfile>,
    alarm: AlarmRule?,
    recorder: RecorderStatus,
    stability: StabilityConfig?,
    activeAlarm: Boolean,
    onSave: (String, Boolean) -> Unit,
    onApply: (String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var includeAlarm by rememberSaveable { mutableStateOf(alarm != null) }
    var deleting by remember { mutableStateOf<MeasurementProfile?>(null) }
    val canApply = !activeAlarm && !recorder.active && !recorder.pending
    val currentSize = profiles.size
    var lastSize by remember { mutableStateOf(currentSize) }
    LaunchedEffect(currentSize) {
        if (currentSize > lastSize) name = ""
        lastSize = currentSize
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Profile pomiarów", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Zapisz bieżącą konfigurację", fontWeight = FontWeight.Bold)
                                Text("Rejestrator: " + recorder.config.durationSeconds + " s, co " + recorder.config.intervalSeconds + " s")
                                if (stability != null) Text("Test stabilności: " + stability.seconds + " s • " + stability.tolerance + " " + stability.key.label)
                                OutlinedTextField(name, { name = it }, singleLine = true,
                                    label = { Text("Nazwa profilu") }, modifier = Modifier.fillMaxWidth())
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Uwzględnij konfigurację alarmu", Modifier.weight(1f))
                                    Checkbox(checked = includeAlarm && alarm != null,
                                        enabled = alarm != null, onCheckedChange = { includeAlarm = it })
                                }
                                Button(onClick = { onSave(name, includeAlarm && alarm != null) },
                                    enabled = name.trim().length in 1..60 && profiles.none { it.name.equals(name.trim(), true) },
                                    modifier = Modifier.fillMaxWidth()) { Text("Zapisz profil") }
                            }
                        }
                    }
                    item {
                        Text("Zapisane profile (" + profiles.size + ")", style = MaterialTheme.typography.titleMedium)
                        Text("Wczytanie ustawia parametry, ale nie uzbraja alarmu ani nie uruchamia rejestracji.", style = MaterialTheme.typography.bodySmall)
                        if (!canApply) Text("Najpierw wyłącz alarm i zakończ poprzednią rejestrację.", color = MaterialTheme.colorScheme.error)
                    }
                    if (profiles.isEmpty()) item { Text("Brak zapisanych profili.") }
                    items(profiles, key = { it.id }) { profile ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(profile.name, fontWeight = FontWeight.Bold)
                                Text("Rejestrator " + profile.recorder.durationSeconds + " s • " + profile.recorder.intervalSeconds + " s")
                                profile.alarm?.let {
                                    Text("Alarm " + (it.lower?.toString() ?: "–") + " / " + (it.upper?.toString() ?: "–") + " " + it.key.label,
                                        style = MaterialTheme.typography.bodySmall)
                                }
                                profile.stability?.let { Text("Stabilność: " + it.seconds + " s / " + it.tolerance + " " + it.key.label, style = MaterialTheme.typography.bodySmall) }
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    TextButton(onClick = { deleting = profile }) { Text("Usuń") }
                                    Button(onClick = { onApply(profile.id); onDismiss() }, enabled = canApply) { Text("Wczytaj") }
                                }
                            }
                        }
                    }
                }
            }
        }
        deleting?.let { profile ->
            AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Usunąć profil?") },
                text = { Text(profile.name + " zostanie usunięty. Zapisane pomiary pozostaną.") },
                confirmButton = { TextButton(onClick = { onDelete(profile.id); deleting = null }) { Text("Usuń") } },
                dismissButton = { TextButton(onClick = { deleting = null }) { Text("Anuluj") } })
        }
    }
}

@Composable
fun StabilityDialog(
    reading: Ut61dReading?,
    config: StabilityConfig?,
    result: StabilityResult?,
    onStart: (StabilityConfig) -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    val liveKey = reading?.takeIf { !it.isHold && it.value?.isFinite() == true }?.let { MeasurementKey.from(it) }
    val key = remember { config?.key ?: liveKey }
    var seconds by remember { mutableStateOf((config?.seconds ?: 10).toString()) }
    var tolerance by remember { mutableStateOf(config?.tolerance?.toString() ?: "0.01") }
    val candidate = if (key != null) runCatching {
        StabilityConfig(key, seconds.trim().toInt(), tolerance.trim().replace(',', '.').toDouble())
    }.getOrNull() else null
    val canStart = candidate != null && liveKey != null && key?.compatibleWith(liveKey) == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Test stabilności") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (config != null && result != null) {
                    Text(result.status.label, fontWeight = FontWeight.Bold,
                        color = if (result.status == StabilityStatus.STABLE) MaterialTheme.colorScheme.primary
                        else if (result.status == StabilityStatus.UNSTABLE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    Text("Próbki: " + result.count +
                        (result.spread?.let { " • MAX−MIN: " + String.format(Locale.getDefault(), "%.5g", it) + " " + config.key.unit } ?: ""))
                }
                Text(if (key != null) "Jednostka tolerancji: " + key.label else "Najpierw połącz miernik i poczekaj na aktualny odczyt.")
                OutlinedTextField(seconds, { seconds = it }, label = { Text("Okno czasu (s)") },
                    supportingText = { Text("3–60 s") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(tolerance, { tolerance = it }, label = { Text("Maks. różnica MAX−MIN") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("Test ocenia rzeczywiste próbki z pełnego okna czasu (co najmniej trzy). HOLD, OL, przerwy lub zmiana funkcji uniemożliwiają potwierdzenie stabilności. To nie jest pomiar dokładności ani zabezpieczenie.", style = MaterialTheme.typography.bodySmall)
                if (config != null) TextButton(onClick = { onStop(); onDismiss() }) { Text("Zakończ test") }
            }
        },
        confirmButton = { TextButton(enabled = canStart, onClick = { candidate?.let(onStart) }) { Text("Uruchom") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}
