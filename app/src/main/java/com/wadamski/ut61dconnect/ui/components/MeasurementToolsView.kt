package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.text.SimpleDateFormat
import java.util.Date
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
    onRecorder: () -> Unit,
    showRecorder: Boolean,
    onTests: (() -> Unit)? = null,
    testSummary: String? = null
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (alarm != null) OutlinedButton(onClick = onAlarm, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text("Alarm • " + alarmStatus.label, fontSize = 12.sp,
                    color = if (alarmStatus.outside) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
            if (showRecorder) OutlinedButton(onClick = onRecorder, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text(if (recorder.active) "REC • " + formatRemaining(recorder.remainingSeconds) else "Rejestrator",
                    fontSize = 12.sp)
            }
            if (onTests != null) OutlinedButton(onClick = onTests, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text("Test aktywny",fontSize = 12.sp)
            }
        }
        if (!testSummary.isNullOrBlank()) Text(testSummary, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    RecorderPhase.ACTIVE -> "REC • " + formatRemaining(status.remainingSeconds) + " • " + status.count + " próbek" +
        if (status.checkpointError) " • błąd dziennika" else " • utrwalono " + status.checkpointed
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
    draft: AlarmRule?,
    status: AlarmStatus,
    onArm: (AlarmRule) -> Unit,
    onDisable: () -> Unit,
    onClearDraft: () -> Unit,
    onTest: (Boolean, Boolean) -> Unit,
    onOpenJournal: () -> Unit,
    onDismiss: () -> Unit,
    advancedMode: Boolean = true
) {
    val liveKey = reading?.takeIf { it.value?.isFinite() == true && !it.isHold }?.let { MeasurementKey.from(it) }
    // A profile may prepare an alarm without arming it; retain its threshold unit.
    val preset = rule ?: draft
    val key = remember { if (rule == null && draft != null) draft.key else preset?.key?.takeIf { old -> liveKey == null || old.compatibleWith(liveKey) } ?: liveKey }
    var lower by remember { mutableStateOf(preset?.takeIf { it.key == key }?.lower?.toString().orEmpty()) }
    var upper by remember { mutableStateOf(preset?.takeIf { it.key == key }?.upper?.toString().orEmpty()) }
    var sound by remember { mutableStateOf(preset?.sound ?: true) }
    var vibration by remember { mutableStateOf(preset?.vibration ?: true) }
    var hysteresis by remember { mutableStateOf(preset?.takeIf { it.key == key }?.hysteresis?.toString() ?: "0") }
    var dwell by remember { mutableStateOf((preset?.dwellSeconds ?: 0).toString()) }
    var trigger by remember { mutableStateOf(preset?.triggerRecording != null) }
    var stopOnReturn by remember { mutableStateOf(preset?.stopRecordingOnReturn ?: false) }
    var triggerDuration by remember { mutableStateOf((preset?.triggerRecording?.durationSeconds ?: 60).toString()) }
    var triggerInterval by remember { mutableStateOf((preset?.triggerRecording?.intervalSeconds ?: 1).toString()) }
    var preTrigger by remember { mutableStateOf((preset?.preTriggerSeconds ?: 0).toString()) }
    val preSeconds = preTrigger.trim().toIntOrNull()
    val h = hysteresis.trim().replace(',', '.').toDoubleOrNull()
    val d = dwell.trim().toIntOrNull()
    val rec = if (trigger) runCatching { RecorderConfig(triggerDuration.trim().toInt(), triggerInterval.trim().toInt()) }.getOrNull() else null
    val min = lower.trim().replace(',', '.').toDoubleOrNull()
    val max = upper.trim().replace(',', '.').toDoubleOrNull()
    val candidate = if (key != null && (lower.isBlank() || min != null) && (upper.isBlank() || max != null) && h != null && d != null && (!trigger || (rec != null && preSeconds != null))) {
        runCatching { AlarmRule(key, min, max, sound, vibration, h, d, rec, stopRecordingOnReturn = trigger && stopOnReturn,
            preTriggerSeconds = if (trigger) preSeconds ?: 0 else 0) }.getOrNull()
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
                OutlinedTextField(hysteresis, { hysteresis = it },
                    label = { Text("Histereza (jednostka progu)") },
                    supportingText = { Text("0 = bez histerezy. Alarm znika po cofnięciu się o tę wartość; maks. połowa zakresu.") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                    isError = h == null || !h.isFinite() || h < 0 || (min != null && max != null && h > (max - min) / 2))
                OutlinedTextField(dwell, { dwell = it }, label = { Text("Opóźnienie wyzwolenia (s)") },
                    supportingText = { Text("0–300 s; wymagane kolejne aktualne odczyty poza progiem.") },
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), isError = d == null || d !in 0..300)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Rozpocznij rejestrację po alarmie", Modifier.weight(1f))
                    Switch(trigger, { trigger = it })
                }
                if (trigger) {
                    OutlinedTextField(triggerDuration, { triggerDuration = it }, label = { Text("Czas rejestracji (s)") },
                        supportingText = { Text("10–14400 s") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(triggerInterval, { triggerInterval = it }, label = { Text("Interwał próbek (s)") },
                        supportingText = { Text("0 = każda ramka, 1–60 s") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    if (advancedMode) OutlinedTextField(preTrigger, { preTrigger = it }, label = { Text("Bufor przed alarmem (s)") },
                        supportingText = { Text("0 = wyłączony, 1–300 s. Zbiera ramki od uzbrojenia alarmu z wybranym interwałem.") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(), isError = preSeconds == null || preSeconds !in 0..300)
                    if (advancedMode && (preSeconds ?: 0) > 0) Text("Zapis obejmuje do 5000 próbek sprzed potwierdzonego alarmu (tylko zgodny tryb) i późniejsze odczyty. Bufor RAM zeruje się przy zmianie trybu, rozłączeniu, pauzie lub resecie. Znacznik alarmu pojawi się na zapisanym wykresie. Łączny limit to 20 000 próbek; czas liczy się od alarmu. Pozostaw aplikację otwartą.", style = MaterialTheme.typography.bodySmall)
                    if (rec == null) Text("Sprawdź czas i interwał rejestracji.", color = MaterialTheme.colorScheme.error)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Zakończ po powrocie do zakresu", Modifier.weight(1f))
                        Switch(stopOnReturn, { stopOnReturn = it })
                    }
                    Text("Każde nowe potwierdzone przekroczenie uruchamia zapis, jeśli rejestrator jest wolny. Zapis zakończy się najpóźniej po ustalonym czasie.", style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Dźwięk", Modifier.weight(1f))
                    Switch(sound, { sound = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Wibracja", Modifier.weight(1f))
                    Switch(vibration, { vibration = it })
                }
                OutlinedButton(onClick = onOpenJournal, modifier = Modifier.fillMaxWidth()) { Text("Dziennik zdarzeń") }
                OutlinedButton(onClick = { onTest(sound, vibration) }, enabled = sound || vibration,
                    modifier = Modifier.fillMaxWidth()) { Text("Test dźwięku i wibracji") }
                Text("Dźwięk używa systemowej głośności alarmów. Jeśli go nie słychać, sprawdź głośność Alarm oraz tryb Nie przeszkadzać.",
                    style = MaterialTheme.typography.bodySmall)
                Text("Alarm jest pomocniczy; nie zastępuje zabezpieczeń elektrycznych ani alarmu miernika. Brak lub HOLD odczytu nie oznacza bezpiecznej wartości.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (rule != null) TextButton(onClick = { onDisable(); onDismiss() }) { Text("Wyłącz alarm") }
                else if (draft != null) TextButton(onClick = { onClearDraft(); onDismiss() }) { Text("Nowa konfiguracja alarmu") }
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
    backgroundStarting: Boolean = false,
    backgroundRecording: Boolean = false,
    onStartBackground: (RecorderConfig) -> Unit = onStart,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    var background by rememberSaveable { mutableStateOf(true) }
    var duration by rememberSaveable { mutableStateOf(status.config.durationSeconds.toString()) }
    var interval by rememberSaveable { mutableStateOf(if (status.config.everyFrame) "1" else status.config.intervalSeconds.toString()) }
    var everyFrame by rememberSaveable { mutableStateOf(status.config.everyFrame) }
    val config = runCatching { RecorderConfig(duration.toInt(), if (everyFrame) 0 else interval.toInt()) }.getOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Automatyczny rejestrator") },
        text = {
            Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(recorderLabel(status), fontWeight = FontWeight.Bold,
                    color = if (status.phase == RecorderPhase.ERROR) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                if (status.preTriggerCount > 0) Text("Przed alarmem: ${status.preTriggerCount} próbek", style = MaterialTheme.typography.bodySmall)
                if (status.reason.isNotBlank()) Text(status.reason, style = MaterialTheme.typography.bodySmall)
                if (status.checkpointError) Text("Błąd dziennika: zapisz pomiary przed zamknięciem aplikacji.", color = MaterialTheme.colorScheme.error)
                if (status.active) {
                    LinearProgressIndicator(
                        progress = { 1f - status.remainingSeconds.toFloat() / status.config.durationSeconds },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (paused) Text("Pomiary są wstrzymane. Czas sesji nadal płynie; nowych próbek nie zapisujemy.")
                    Text("Zapis nastąpi automatycznie po upływie czasu. Możesz również zakończyć wcześniej.")
                } else if (!status.pending && !backgroundStarting) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("1 min" to 60, "10 min" to 600, "1 h" to 3600).forEach { (label, seconds) ->
                            OutlinedButton(onClick = { duration = seconds.toString() }, modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 2.dp)) { Text(label, fontSize = 12.sp) }
                        }
                    }
                    OutlinedTextField(duration, { duration = it }, label = { Text("Czas rejestracji (s)") },
                        supportingText = { Text("10–14400 s (maks. 4 godziny)") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(everyFrame,{ everyFrame = it })
                        Text("Zapisuj każdą odebraną ramkę (BETA)")
                    }
                    if (everyFrame) Text("Limit 20 000 ramek może zakończyć szybką sesję przed ustawionym czasem.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(interval, { interval = it }, enabled = !everyFrame, label = { Text("Interwał zapisu (s)") },
                        supportingText = { Text("1–60 s; nie szybciej niż odczyty miernika") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = background,onCheckedChange = { background = it })
                        Text("Rejestruj również w tle (powiadomienie)")
                    }
                    if (!connected || paused) Text("Najpierw połącz miernik i wznów pomiary.", color = MaterialTheme.colorScheme.error)
                    Text("Zapisuje odebrane ramki bez interpolacji. Po rozłączeniu zachowuje dotychczasowe próbki w archiwum.")
                }
                if (backgroundStarting) Text("Uruchamianie usługi USB…")
                Text(if (backgroundRecording || (!status.active && !status.pending && background))
                    "Możesz wygasić ekran. Powiadomienie umożliwia zakończenie i zapis. Android może przerwać usługę; utrwalone próbki zostaną odzyskane po ponownym uruchomieniu."
                    else "Pozostaw aplikację otwartą. Ekran pozostanie włączony podczas rejestracji.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            when {
                status.active -> TextButton(onClick = onStop) { Text("Zakończ i zapisz") }
                status.phase == RecorderPhase.ERROR -> TextButton(onClick = onRetry) { Text("Ponów zapis") }
                status.pending || backgroundStarting -> Unit
                else -> TextButton(enabled = connected && !paused && config != null,
                    onClick = { config?.let { if (background) onStartBackground(it) else onStart(it) }; onDismiss() }) { Text("Rozpocznij") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Zamknij") } }
    )
}


@Composable
fun AlarmJournalDialog(
    events: List<AlarmEvent>,
    onExport: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmClear by remember { mutableStateOf(false) }
    val time = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Text("Dziennik alarmów (" + events.size + ")", style = MaterialTheme.typography.titleLarge)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onExport, enabled = events.isNotEmpty()) { Text("CSV") }
                    TextButton(onClick = { confirmClear = true }, enabled = events.isNotEmpty()) { Text("Wyczyść") }
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                Text("Ostatnie 500 potwierdzonych zdarzeń, zapisane w pamięci aplikacji.", style = MaterialTheme.typography.bodySmall)
                if (events.isEmpty()) Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("Brak zdarzeń.")
                } else LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(events) { event ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                Text(time.format(Date(event.timestamp)), style = MaterialTheme.typography.labelSmall)
                                Text(event.status.label + " • " + String.format(Locale.getDefault(), "%.6g", event.value) + " " + event.unit,
                                    color = if (event.status.outside) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold)
                                if (event.startedRecording) Text("Uruchomiono rejestrator", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        if (confirmClear) AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Usunąć cały dziennik?") },
            text = { Text("Zapisane serie pomiarów pozostaną. Możesz najpierw wyeksportować zdarzenia do CSV.") },
            confirmButton = { TextButton(onClick = { onClear(); confirmClear = false }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Anuluj") } }
        )
    }
}
