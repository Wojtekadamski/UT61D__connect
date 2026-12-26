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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.*
import java.util.Locale

private fun number(v: Double?) = v?.let { String.format(Locale.getDefault(), "%.6g", it) } ?: "—"

fun autoCaptureLabel(status: AutoCaptureStatus): String = when (status.phase) {
    AutoCapturePhase.IDLE -> "Gotowy"
    AutoCapturePhase.ARMED -> "Czekam na stabilny odczyt • " + (status.observation?.status?.label ?: "")
    AutoCapturePhase.WAITING_SAVE -> "Stabilny odczyt – czeka na zapis"
    AutoCapturePhase.SAVING -> "Zapisywanie snapshotu…"
    AutoCapturePhase.COMPLETE -> "Zakończono – stabilny odczyt"
    AutoCapturePhase.ERROR -> "Błąd zapisu – ponów snapshot"
}

@Composable
fun MeasurementTestsDialog(
    reading: Ut61dReading?,
    passConfig: PassFailConfig?,
    passResult: PassFailResult?,
    reference: ReferenceMeasurement?,
    relative: RelativeMeasurement?,
    auto: AutoCaptureStatus,
    held: Boolean,
    onPass: (PassFailConfig) -> Unit,
    onClearPass: () -> Unit,
    onArm: (AutoCaptureConfig) -> Unit,
    onCancelAuto: () -> Unit,
    onRetry: () -> Unit,
    onReleaseHold: () -> Unit,
    onReference: () -> Unit,
    onClearReference: () -> Unit,
    onDismiss: () -> Unit
) {
    var selected by rememberSaveable { mutableIntStateOf(if (auto.active || auto.pending || held) 1 else 0) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Testy pomiarowe", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                TabRow(selectedTabIndex = selected) {
                    listOf("PASS/FAIL", "Auto Hold", "Odniesienie").forEachIndexed { index, title ->
                        Tab(selected = selected == index, onClick = { selected = index }, text = { Text(title) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (selected) {
                        0 -> PassFailPanel(reading, passConfig, passResult, onPass, onClearPass)
                        1 -> AutoPanel(reading, auto, held, onArm, onCancelAuto, onRetry, onReleaseHold)
                        2 -> ReferencePanel(reading, reference, relative, onReference, onClearReference)
                    }
                }
            }
        }
    }
}

@Composable
private fun PassFailPanel(
    reading: Ut61dReading?, config: PassFailConfig?, result: PassFailResult?,
    onApply: (PassFailConfig) -> Unit, onClear: () -> Unit
) {
    val liveKey = reading?.takeIf { !it.isHold && it.value?.isFinite() == true }?.let { MeasurementKey.from(it) }
    var selectedKey by remember(config) { mutableStateOf(config?.key ?: liveKey) }
    LaunchedEffect(liveKey) { if (selectedKey == null) selectedKey = liveKey }
    val key = selectedKey
    var nominal by remember(config) { mutableStateOf(config?.nominal?.toString() ?: reading?.value?.toString().orEmpty()) }
    var tolerance by remember(config) { mutableStateOf(config?.tolerance?.toString() ?: "5") }
    var percent by remember(config) { mutableStateOf(config?.percent ?: true) }
    val candidate = if (key != null) runCatching {
        PassFailConfig(key, nominal.trim().replace(',', '.').toDouble(),
            tolerance.trim().replace(',', '.').toDouble(), percent)
    }.getOrNull() else null
    if (result != null && config != null) {
        Text(result.status.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = when (result.status) {
                PassFailStatus.FAIL_HIGH, PassFailStatus.FAIL_LOW -> MaterialTheme.colorScheme.error
                PassFailStatus.PASS -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onSurface
            })
        Text("Odczyt: " + number(result.value) + " " + config.key.label +
            " • zakres " + number(config.lower) + "–" + number(config.upper))
    }
    Text("Jednostka nominalna: " + (key?.label ?: "połącz miernik"), fontWeight = FontWeight.Medium)
    OutlinedTextField(nominal, { nominal = it }, label = { Text("Wartość nominalna") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = percent, onClick = { percent = true }, label = { Text("Tolerancja %") })
        FilterChip(selected = !percent, onClick = { percent = false }, label = { Text("Tolerancja " + (key?.unit ?: "abs.")) })
    }
    OutlinedTextField(tolerance, { tolerance = it }, label = { Text("Tolerancja") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
    candidate?.let { Text("Dopuszczalny zakres: " + number(it.lower) + " – " + number(it.upper) + " " + it.key.unit) }
    if (candidate == null) Text("Podaj poprawną wartość i tolerancję; przy nominale 0 wybierz tolerancję bezwzględną.", style = MaterialTheme.typography.bodySmall)
    Button(enabled = candidate != null && liveKey != null && key?.compatibleWith(liveKey) == true,
        onClick = { candidate?.let(onApply) }, modifier = Modifier.fillMaxWidth()) { Text("Rozpocznij test") }
    if (config != null) TextButton(onClick = onClear) { Text("Zakończ test PASS/FAIL") }
    Text("Wynik PASS/FAIL jest oceną pomocniczą względem zadanych progów, nie potwierdzeniem bezpieczeństwa.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun AutoPanel(
    reading: Ut61dReading?, auto: AutoCaptureStatus, held: Boolean,
    onArm: (AutoCaptureConfig) -> Unit, onCancel: () -> Unit, onRetry: () -> Unit, onRelease: () -> Unit
) {
    val key = reading?.takeIf { !it.isHold && it.value?.isFinite() == true }?.let { MeasurementKey.from(it) }
    var seconds by remember { mutableStateOf((auto.config?.stability?.seconds ?: 5).toString()) }
    var hold by remember { mutableStateOf(auto.config?.hold ?: true) }
    var snapshot by remember { mutableStateOf(auto.config?.snapshot ?: true) }
    var selectedKey by remember(auto.config, auto.phase) { mutableStateOf(
        auto.config?.stability?.key?.takeIf { old -> auto.active || auto.pending || key == null || old.compatibleWith(key) } ?: key
    ) }
    LaunchedEffect(key) { if (selectedKey == null) selectedKey = key }
    val configKey = selectedKey
    var tolerance by remember(configKey) { mutableStateOf(auto.config?.stability?.takeIf { it.key == configKey }?.tolerance?.toString() ?: "0.01") }
    val candidate = if (configKey != null) runCatching {
        AutoCaptureConfig(StabilityConfig(configKey, seconds.trim().toInt(), tolerance.trim().replace(',', '.').toDouble()), hold, snapshot)
    }.getOrNull() else null
    Text(autoCaptureLabel(auto), fontWeight = FontWeight.Bold)
    if (auto.observation?.spread != null) Text("MAX−MIN: " + number(auto.observation.spread) + " • " + auto.observation.count + " próbek")
    if (held) OutlinedButton(onClick = onRelease, modifier = Modifier.fillMaxWidth()) { Text("Wznów wyświetlacz") }
    if (auto.active) OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Anuluj oczekiwanie") }
    else if (auto.phase == AutoCapturePhase.ERROR) Button(onClick = onRetry, modifier = Modifier.fillMaxWidth()) { Text("Ponów zapis snapshotu") }
    else if (!auto.pending) {
        Text("Tolerancja w jednostce: " + (configKey?.label ?: "połącz miernik"))
        OutlinedTextField(seconds, { seconds = it }, label = { Text("Czas stabilności (s)") }, supportingText = { Text("3–60 s") },
            modifier = Modifier.fillMaxWidth(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
        OutlinedTextField(tolerance, { tolerance = it }, label = { Text("Maks. różnica MAX−MIN") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Auto Hold: zamroź wyświetlacz", Modifier.weight(1f)); Checkbox(hold, { hold = it })
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Auto Snapshot: zapisz odczyt", Modifier.weight(1f)); Checkbox(snapshot, { snapshot = it })
        }
        Button(enabled = candidate != null && key != null && configKey?.compatibleWith(key) == true,
            onClick = { candidate?.let(onArm) }, modifier = Modifier.fillMaxWidth()) { Text("Uzbrój jeden automatyczny pomiar") }
    }
    Text("Działa jeden raz po każdym uzbrojeniu i czeka na pełne okno nowych aktualnych próbek. Auto Hold zamraża tylko wyświetlacz; odbiór USB, alarm i rejestrowanie pracują nadal.",
        style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun ReferencePanel(
    reading: Ut61dReading?, reference: ReferenceMeasurement?, result: RelativeMeasurement?,
    onReference: () -> Unit, onClear: () -> Unit
) {
    Text("Pomiar względem odniesienia", style = MaterialTheme.typography.titleLarge)
    Text("Zapisz bieżącą wartość jako punkt odniesienia. Aplikacja odejmuje ją od następnych zgodnych odczytów, bez zmieniania surowego pomiaru ani zapisów.")
    if (reference != null) {
        Text("Odniesienie: " + number(reference.reference) + " " + reference.key.label, fontWeight = FontWeight.Medium)
        if (result != null) {
            Text("Δ " + number(result.delta) + " " + result.unit,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Text("Odczyt: " + number(result.current) + " " + result.unit)
            Text("Odchylenie: " + (result.percent?.let { number(it) + "%" } ?: "nie dotyczy (odniesienie 0)"))
        } else Text("Brak aktualnego zgodnego odczytu.")
    }
    Button(onClick = onReference, enabled = reading?.let { it.value?.isFinite() == true && !it.isHold && !it.isRel } == true,
        modifier = Modifier.fillMaxWidth()) { Text("Zapisz aktualne odniesienie") }
    if (reference != null) TextButton(onClick = onClear) { Text("Wyczyść odniesienie") }
    Text("Przykład: w trybie Ω odłącz badany obwód od zasilania, zmierz rezystancję samych zwartych przewodów i zapisz odniesienie. Wyłącz sprzętowy REL przed użyciem. To kompensacja pomocnicza, nie kalibracja.",
        style = MaterialTheme.typography.bodySmall)
}
