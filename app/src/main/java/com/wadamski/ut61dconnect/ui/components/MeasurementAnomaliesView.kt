package com.wadamski.ut61dconnect.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MeasurementAnomaliesDialog(samples: List<Ut61dReading>, onDismiss: () -> Unit) {
    // Freeze the analyzed window on opening; do not pause USB or recording.
    val snapshot = remember { samples.toList() }
    val result by produceState<AnomalyReport?>(null, snapshot) {
        value = withContext(Dispatchers.Default) { MeasurementAnomalies.from(snapshot) }
    }
    val report = result
    val formatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }
    fun time(value: Long) = formatter.format(Date(value))
    fun number(value: Double?) = value?.let { String.format(Locale.getDefault(), "%.6g", it) } ?: "—"

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Analiza anomalii", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                if (report == null) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("Analizowanie próbek…")
                } else LazyColumn(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Text("Okno przy otwarciu: ${report.samplesAnalyzed} próbek", fontWeight = FontWeight.Medium)
                        Text("Odbiór USB i rejestrator działają dalej.", style = MaterialTheme.typography.bodySmall)
                    }
                    item {
                        ElevatedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Podejrzane pojedyncze skoki: ${report.spikeCount}", fontWeight = FontWeight.Bold)
                                Text("Przerwy ≥ ${report.gapMillis / 1000} s: ${report.gapCount}")
                                Text("Odczyty nieliczbowe (np. OL): ${report.nonNumericCount}")
                                if (report.samplesOmitted > 0) Text("Pominięto najstarsze ${report.samplesOmitted} próbek (limit analizy).")
                            }
                        }
                    }
                    item {
                        Text("Skok jest wskazówką do sprawdzenia, nie dowodem błędu miernika. " +
                            "Rzeczywiste krótkie zdarzenie także może zostać oznaczone. " +
                            "Do oceny potrzebne są sąsiednie zgodne próbki przed i po skoku. " +
                            "Przerwa to odstęp między dostępnymi próbkami; nie ustala przyczyny. " +
                            "NCV nie jest pomiarem liczbowym. Dane źródłowe pozostają bez zmian.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (report.totalCount == 0) Text("Brak oznaczonych zdarzeń w tym oknie. Nie gwarantuje to braku błędów.")
                        else if (report.totalCount > report.events.size)
                            Text("Najświeższe ${report.events.size} z ${report.totalCount} oznaczeń.")
                    }
                    items(report.events) { event ->
                        OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(when (event.kind) {
                                    AnomalyKind.SPIKE -> "Podejrzany skok"
                                    AnomalyKind.GAP -> "Przerwa między próbkami"
                                    AnomalyKind.NON_NUMERIC -> "Odczyt nieliczbowy"
                                }, fontWeight = FontWeight.Bold,
                                    color = if (event.kind == AnomalyKind.SPIKE) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.onSurface)
                                when (event.kind) {
                                    AnomalyKind.SPIKE -> {
                                        Text("${time(event.timestamp)} • ${number(event.value)} ${event.unit}")
                                        Text("Poziom sąsiednich próbek: ${number(event.reference)} ${event.unit}",
                                            style = MaterialTheme.typography.bodySmall)
                                    }
                                    AnomalyKind.GAP ->
                                        Text("${time(event.timestamp)} – ${time(event.endTimestamp)} • ${number(event.durationMillis / 1000.0)} s")
                                    AnomalyKind.NON_NUMERIC ->
                                        Text("${time(event.timestamp)} • ${event.displayed.ifBlank { "brak wartości" }} ${event.unit}")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
