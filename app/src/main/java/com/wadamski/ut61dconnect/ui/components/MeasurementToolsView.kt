package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadamski.ut61dconnect.model.*
import java.util.Locale

@Composable
fun MeasurementToolsBar(
    alarm: AlarmRule?,
    alarmStatus: AlarmStatus,
    recorder: RecorderStatus,
    onAlarm: () -> Unit,
    onRecorder: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onAlarm, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text(if (alarm != null) "Alarm • " + alarmStatus.label else "Alarm progowy",
                    fontSize = 12.sp, color = if (alarmStatus.outside) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            OutlinedButton(onClick = onRecorder, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text(if (recorder.active) "REC • " + formatRemaining(recorder.remainingSeconds) else "Rejestrator",
                    fontSize = 12.sp)
            }
        }
        if (recorder.pending || recorder.phase == RecorderPhase.SAVED || recorder.phase == RecorderPhase.EMPTY) {
            Text(recorderLabel(recorder), fontSize = 11.sp,
                color = if (recorder.phase == RecorderPhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun formatRemaining(seconds: Int): String =
    String.format(Locale.ROOT, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)

fun recorderLabel(status: RecorderStatus): String = when (status.phase) {
    RecorderPhase.IDLE -> "Gotowy do rejestracji"
    RecorderPhase.ACTIVE -> "REC • " + formatRemaining(status.remainingSeconds) + " • " + status.count + " próbek"
    RecorderPhase.WAITING_SAVE -> "Oczekiwanie na zapis • " + status.count + " próbek"
    RecorderPhase.SAVING -> "Zapisywanie " + status.count + " próbek…"
    RecorderPhase.SAVED -> "Zapisano automatycznie " + status.count + " próbek"
    RecorderPhase.ERROR -> "Błąd zapisu • " + status.count + " próbek w pamięci, ponów zapis"
    RecorderPhase.EMPTY -> "Zakończono – brak próbek"
}

@Composable
fun AlarmSetupDialog(
    reading: Ut61dReading?,
    rule: AlarmRule?,
    status: AlarmStatus,
    onArm: (AlarmRule) -> Unit,
    onDisable: () -> Unit,
    onTest: (Boolean, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val liveKey = reading?.takeIf { it.value?.isFinite() == true && !it.isHold }?.let { MeasurementKey.from(it) }
    // Keep an existing rule's threshold unit when the meter merely autoranges.
    val key = remember { rule?.key?.takeIf { old -> liveKey == null || old.compatibleWith(liveKey) } ?: liveKey }
    var lower by remember { mutableStateOf(rule?.takeIf { it.key == key }?.lower?.toString().orEmpty()) }
    var upper by remember { mutableStateOf(rule?.takeIf { it.key == key }?.upper?.toString().orEmpty()) }
    var sound by remember { mutableStateOf(rule?.sound ?: true) }
    var vibration by remember { mutableStateOf(rule?.vibration ?: true) }
    val min = lower.trim().replace(',', '.').toDoubleOrNull()
    val max = upper.trim().replace(',', '.').toDoubleOrNull()
    val candidate = if (key != null && (lower.isBlank() || min != null) && (upper.isBlank() || max != null)) {
        runCatching { AlarmRule(key, min, max, sound, vibration) }.getOrNull()
    } else null
    val canArm = candidate != null && liveKey != null && key?.compatibleWith(liveKey) == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Alarm progowy") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (key != null) "Jednostka progów: " + key.label else "Połącz miernik i poczekaj na odczyt liczbowy.")
                if (rule != null) Text("Stan: " + status.label, fontWeight = FontWeight.Bold,
                    color = if (status.outside) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if (key != null && (liveKey == null || !key.compatibleWith(liveKey))) Text("Brak bieżącego odczytu tego rodzaju. Przy zmianie funkcji otwórz ustawienia alarmu ponownie.",
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (key != null && liveKey != null && key.compatibleWith(liveKey) && key.unit != liveKey.unit) {
                    Text("Odczyt w " + liveKey.label + " jest automatycznie przeliczany na " + key.unit + ".", style = MaterialTheme.typography.bodySmall)
                }
                OutlinedTextField(lower, { lower = it }, label = { Text("Dolny próg (opcjonalny)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = lower.isNotBlank() && min?.isFinite() != true)
                OutlinedTextField(upper, { upper = it }, label = { Text("Górny próg (opcjonalny)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = upper.isNotBlank() && max?.isFinite() != true)
                if (min != null && max != null && min >= max) Text("Dolny próg musi być mniejszy od górnego.", color = MaterialTheme.colorScheme.error)
                Text("Podaj co najmniej jeden próg w jednostce pokazanej powyżej. Zmiana zakresu jest przeliczana automatycznie; inny rodzaj pomiaru wstrzymuje alarm.", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Dźwięk", Modifier.weight(1f))
                    Switch(sound, { sound = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wibracja", Modifier.weight(1f))
                    Switch(vibration, { vibration = it })
                }
                OutlinedButton(onClick = { onTest(sound, vibration) }, enabled = sound || vibration,
                    modifier = Modifier.fillMaxWidth()) { Text("Test dźwięku i wibracji") }
                Text("Dźwięk używa systemowej głośności alarmów. Jeśli go nie słychać, sprawdź głośność Alarm oraz tryb Nie przeszkadzać.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Alarm jest pomocniczy; nie zastępuje zabezpieczeń elektrycznych ani alarmu miernika. Brak lub HOLD odczytu nie oznacza bezpiecznej wartości.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rule != null) TextButton(onClick = { onDisable(); onDismiss() }) { Text("Wyłącz alarm") }
            }
        },
        confirmButton = { TextButton(enabled = canArm, onClick = { candidate?.let(onArm); onDismiss() }) { Text("Uzbrój") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}

@Composable
fun RecorderSetupDialog(
    status: RecorderStatus,
    connected: Boolean,
    paused: Boolean,
    onStart: (RecorderConfig) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    var duration by rememberSaveable { mutableStateOf(status.config.durationSeconds.toString()) }
    var interval by rememberSaveable { mutableStateOf(status.config.intervalSeconds.toString()) }
    val config = runCatching { RecorderConfig(duration.toInt(), interval.toInt()) }.getOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatyczny rejestrator") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(recorderLabel(status), fontWeight = FontWeight.Bold,
                    color = if (status.phase == RecorderPhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if (status.reason.isNotBlank()) Text(status.reason, style = MaterialTheme.typography.bodySmall)
                if (status.active) {
                    LinearProgressIndicator(
                        progress = { 1f - status.remainingSeconds.toFloat() / status.config.durationSeconds },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (paused) Text("Pomiary są wstrzymane. Czas sesji nadal płynie; nowych próbek nie zapisujemy.")
                    Text("Zapis nastąpi automatycznie po upływie czasu. Możesz również zakończyć wcześniej.")
                } else if (!status.pending) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("1 min" to 60, "10 min" to 600, "1 h" to 3600).forEach { (label, seconds) ->
                            OutlinedButton(onClick = { duration = seconds.toString() }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp)) { Text(label, fontSize = 12.sp) }
                        }
                    }
                    OutlinedTextField(duration, { duration = it }, label = { Text("Czas rejestracji (s)") },
                        supportingText = { Text("10–14400 s (maks. 4 godziny)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(interval, { interval = it }, label = { Text("Interwał zapisu (s)") },
                        supportingText = { Text("1–60 s; nie szybciej niż odczyty miernika") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    if (!connected || paused) Text("Najpierw połącz miernik i wznów pomiary.", color = MaterialTheme.colorScheme.error)
                    Text("Zapisuje odebrane ramki bez interpolacji. Po rozłączeniu zachowuje dotychczasowe próbki w archiwum.")
                }
                Text("Pozostaw aplikację otwartą. Ekran pozostanie włączony podczas rejestracji; nie jest to usługa działająca w tle.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            when {
                status.active -> TextButton(onClick = onStop) { Text("Zakończ i zapisz") }
                status.phase == RecorderPhase.ERROR -> TextButton(onClick = onRetry) { Text("Ponów zapis") }
                status.pending -> Unit
                else -> TextButton(enabled = connected && !paused && config != null,
                    onClick = { config?.let(onStart); onDismiss() }) { Text("Rozpocznij") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}
