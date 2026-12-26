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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.SavedMeasurement
import com.wadamski.ut61dconnect.model.SavedMeasurementSummary
import com.wadamski.ut61dconnect.model.MeasurementChart
import com.wadamski.ut61dconnect.storage.MeasurementStore
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CaptureToolbar(
    isConnected: Boolean,
    paused: Boolean,
    captureCount: Int,
    saving: Boolean,
    onTogglePause: () -> Unit,
    onSnapshot: () -> Unit,
    onSaveSeries: () -> Unit
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = onTogglePause, enabled = isConnected, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp)) {
                Text(if (paused) "Wznów" else "Pauza", fontSize = 12.sp)
            }
            Button(onClick = onSnapshot, enabled = captureCount > 0 && !saving, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp)) {
                Text("Snapshot", fontSize = 12.sp)
            }
            Button(onClick = onSaveSeries, enabled = captureCount > 0 && !saving, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 7.dp)) {
                Text("Zapisz serię", fontSize = 12.sp)
            }
        }
        Text(
            text = if (captureCount >= MeasurementStore.MAX_CAPTURE)
                "Limit serii: $captureCount. Zapisz serię i rozpocznij nową (Reset)." else
                "Bufor zapisu: $captureCount • " + if (saving) "zapisywanie…" else if (paused) "pauza pomiarów" else "zapis ręczny",
            fontSize = 11.sp,
            color = if (captureCount >= MeasurementStore.MAX_CAPTURE) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun SavedMeasurementsView(
    records: List<SavedMeasurementSummary>,
    onOpen: (String) -> Unit,
    onExport: (SavedMeasurementSummary) -> Unit,
    onDelete: (String) -> Unit
) {
    var deleting by remember { mutableStateOf<SavedMeasurementSummary?>(null) }
    if (records.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Nie ma zapisów. Użyj Snapshot lub Zapisz serię.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(records, key = { it.id }) { record ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${record.title} • ${formatTime(record.savedAt)}", fontWeight = FontWeight.Bold)
                        Text("${record.count} pomiar(y/ów) | ${record.units.joinToString()} | ${record.lastValue}",
                            style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            TextButton(onClick = { onOpen(record.id) }) { Text("Otwórz") }
                            TextButton(onClick = { onExport(record) }) { Text("CSV") }
                            TextButton(onClick = { deleting = record }) { Text("Usuń") }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { record ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Usunąć zapis?") },
            text = { Text("${record.title} • ${formatTime(record.savedAt)}. Tej operacji nie można cofnąć.") },
            confirmButton = { TextButton(onClick = { onDelete(record.id); deleting = null }) { Text("Usuń") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Anuluj") } })
    }
}

@Composable
fun SavedMeasurementDialog(
    record: SavedMeasurement,
    onDismiss: () -> Unit,
    onExport: (SavedMeasurementSummary) -> Unit,
    onExportPng: (SavedMeasurementSummary, Int) -> Unit,
    advancedMode: Boolean = true
) {
    val segments = remember(record) { record.segments() }
    var selected by remember(record.summary.id) { mutableIntStateOf(0) }
    val segment = segments.getOrNull(selected).orEmpty()
    val chart = remember(segment) { MeasurementChart.from(segment.asReversed(), maxSamples = maxOf(1, segment.size)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(record.summary.title, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(formatTime(record.summary.savedAt), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onExport(record.summary) }) { Text("CSV") }
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                if (record.summary.kind == RecordKind.SNAPSHOT) {
                    val r = record.readings.single()
                    Spacer(Modifier.height(20.dp))
                    Text("${r.formattedValue} ${r.unit}", fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Text(formatTime(r.timestamp))
                    Text(listOfNotNull(if (r.isAc) "AC" else if (r.isDc) "DC" else null,
                        if (r.isAutoRange) "AUTO" else null, if (r.isHold) "HOLD" else null).joinToString(" • "))
                    Spacer(Modifier.height(12.dp))
                    Text("RAW: ${r.rawHex}", style = MaterialTheme.typography.bodySmall)
                } else {
                    if (segments.size > 1) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { selected-- }, enabled = selected > 0) { Text("‹") }
                            Text("Seria ${selected + 1}/${segments.size} • ${segment.size} ramek • ${segment.lastOrNull()?.unit.orEmpty()}")
                            TextButton(onClick = { selected++ }, enabled = selected < segments.lastIndex) { Text("›") }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { onExportPng(record.summary, selected) }, enabled = chart != null) { Text("Zapisz PNG") }
                    }
                    MeasurementChartView(
                        readings = segment.asReversed(), paused = true, isConnected = false,
                        hasLiveReading = false, expanded = true, onTogglePause = {}, onToggleExpand = {},
                        modifier = Modifier.fillMaxWidth().weight(1f), archived = true,
                        maxSamples = maxOf(1, segment.size),
                        advancedMode = advancedMode
                    )
                }
            }
        }
    }
}

private fun formatTime(value: Long) = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(value))
