package com.wadamski.ut61dconnect.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlinx.coroutines.CancellationException
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.wadamski.ut61dconnect.model.SessionDetails
import com.wadamski.ut61dconnect.model.SessionMarker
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
                Text("Zapisz odczyt", fontSize = 12.sp)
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
    onDelete: (String) -> Unit,
    advancedMode: Boolean = false,
    onCompare: () -> Unit = {}
) {
    var deleting by remember { mutableStateOf<SavedMeasurementSummary?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var projectFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var showProjects by remember { mutableStateOf(false) }
    val projects = remember(records) { records.map { it.details.project }.distinct().sorted() }
    LaunchedEffect(projects) { if (projectFilter != null && projectFilter !in projects) projectFilter = null }
    var newest by rememberSaveable { mutableStateOf(true) }
    val visible = remember(records, query, newest, advancedMode, projectFilter) {
        if (!advancedMode) records else records.filter { record ->
            (projectFilter == null || record.details.project == projectFilter) && listOf(record.details.project, record.details.name, record.details.notes, record.title, record.units.joinToString())
                .any { it.contains(query.trim(), ignoreCase = true) }
        }.let { if (newest) it.sortedByDescending { r -> r.savedAt } else it.sortedBy { r -> r.savedAt } }
    }
    if (records.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Nie ma zapisów. Użyj Snapshot lub Zapisz serię.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (advancedMode) item {
                OutlinedTextField(query, { query = it.take(100) }, label = { Text("Szukaj projektu, sesji lub notatki") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        TextButton(onClick = { showProjects = true }) {
                            Text(projectFilter?.let { it.ifBlank { "Bez projektu" } } ?: "Wszystkie projekty", maxLines = 1)
                        }
                        DropdownMenu(expanded = showProjects, onDismissRequest = { showProjects = false }) {
                            DropdownMenuItem(text = { Text("Wszystkie projekty") }, onClick = { projectFilter = null; showProjects = false })
                            projects.forEach { project ->
                                DropdownMenuItem(text = { Text(project.ifBlank { "Bez projektu" }) },
                                    onClick = { projectFilter = project; showProjects = false })
                            }
                        }
                    }
                    TextButton(onClick = { newest = !newest }) { Text(if (newest) "Najnowsze ↓" else "Najstarsze ↑") }
                }
                OutlinedButton(onClick = onCompare, enabled = records.count { it.count >= 2 } >= 2,
                    modifier = Modifier.fillMaxWidth()) { Text("Porównaj dwie serie") }
                if (visible.isEmpty()) Text("Brak pasujących zapisów.")
            }
            items(visible, key = { it.id }) { record ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${if (advancedMode) record.details.name.ifBlank { record.title } else record.title} • ${formatTime(record.savedAt)}", fontWeight = FontWeight.Bold)
                        if (advancedMode && record.details.project.isNotBlank()) Text("Projekt: " + record.details.project, style = MaterialTheme.typography.bodySmall)
                        if (advancedMode && record.photoRevision != null) Text("📷 Zdjęcie", style = MaterialTheme.typography.bodySmall)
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
    advancedMode: Boolean = true,
    onUpdateDetails: (SessionDetails) -> Unit = {},
    onExportJson: (SavedMeasurementSummary) -> Unit = {},
    onExportPdf: (SavedMeasurementSummary, Int, Boolean) -> Unit = { _,_,_ -> },
    photoBusy: Boolean = false,
    onSelectPhoto: () -> Unit = {},
    onRemovePhoto: () -> Unit = {},
    onExportPhoto: () -> Unit = {},
    loadPhoto: suspend () -> Bitmap? = { null }
) {
    var pdfDialog by remember(record.summary.id) { mutableStateOf(false) }
    var photoDialog by remember(record.summary.id) { mutableStateOf(false) }
    var editDetails by remember(record.summary.id) { mutableStateOf(false) }
    var markerTime by remember(record.summary.id) { mutableStateOf<Long?>(null) }
    val details = record.summary.details
    val segments = remember(record.readings) { record.segments() }
    var selected by remember(record.summary.id) { mutableIntStateOf(0) }
    val segment = segments.getOrNull(selected).orEmpty()
    val segmentTimes = remember(segment) { segment.map { it.timestamp }.toHashSet() }
    val chart = remember(segment) { MeasurementChart.from(segment.asReversed(), maxSamples = maxOf(1, segment.size)) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (advancedMode) details.name.ifBlank { record.summary.title } else record.summary.title, fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 2)
                        Text(formatTime(record.summary.savedAt), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onExport(record.summary) }) { Text("CSV") }
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                if (advancedMode) {
                    if (details.project.isNotBlank()) Text("Projekt: " + details.project, maxLines = 1)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { editDetails = true }) { Text("Opis / znaczniki") }
                        TextButton(onClick = { onExportJson(record.summary) }) { Text("JSON") }
                        TextButton(onClick = {
                            if (record.summary.photoRevision != null || segments.size > 1) pdfDialog = true
                            else onExportPdf(record.summary,selected,false)
                        }) { Text("PDF") }
                        TextButton(onClick = { photoDialog = true }) { Text(if (record.summary.photoRevision != null) "Zdjęcie" else "+ Zdjęcie") }
                    }
                }
                if (record.summary.kind == RecordKind.SNAPSHOT) {
                    val r = record.readings.single()
                    Spacer(Modifier.height(20.dp))
                    Text("${r.formattedValue} ${r.unit}", fontSize = 48.sp, fontWeight = FontWeight.Bold)
                    Text(formatTime(r.timestamp))
                    Text(listOfNotNull(if (r.isAc) "AC" else if (r.isDc) "DC" else null,
                        if (r.isAutoRange) "AUTO" else null, if (r.isHold) "HOLD" else null).joinToString(" • "))
                    Spacer(Modifier.height(12.dp))
                    if (advancedMode) Text("RAW: ${r.rawHex}", style = MaterialTheme.typography.bodySmall)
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
                        advancedMode = advancedMode,
                        markers = if (advancedMode) details.markers.filter { marker -> marker.timestamp in segmentTimes } else emptyList(),
                        onMarkCursor = if (advancedMode && details.markers.size < 100) ({ time: Long -> markerTime = time }) else null
                    )
                }
            }
        }
    }
    if (pdfDialog && advancedMode) {
        var includePhoto by rememberSaveable { mutableStateOf(false) }
        AlertDialog(onDismissRequest = { pdfDialog = false },title = { Text("Raport PDF") },
            text = { Column {
                Text("Raport obejmuje wybrany segment ${selected+1}/${segments.size}, opis sesji, statystyki i znaczniki. CSV i JSON zawierają cały zapis.")
                if (record.summary.photoRevision != null) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(includePhoto,{ includePhoto = it })
                    Text("Dołącz zdjęcie")
                }
            } },
            confirmButton = { TextButton(onClick = {
                onExportPdf(record.summary,selected,includePhoto && record.summary.photoRevision != null)
                pdfDialog = false
            }) { Text("Zapisz PDF") } },
            dismissButton = { TextButton(onClick = { pdfDialog = false }) { Text("Anuluj") } })
    }
    if (photoDialog && advancedMode) {
        SessionPhotoDialog(record.summary, photoBusy, loadPhoto, onSelectPhoto, onRemovePhoto, onExportPhoto,
            onDismiss = { photoDialog = false })
    }
    if (editDetails && advancedMode) {
        SessionDetailsDialog(details, onDismiss = { editDetails = false }, onSave = {
            onUpdateDetails(it); editDetails = false
        })
    }
    markerTime?.let { time ->
        if (advancedMode) {
            var label by remember(time) { mutableStateOf("") }
            AlertDialog(onDismissRequest = { markerTime = null }, title = { Text("Dodaj znacznik") },
                text = { Column {
                    Text(formatTime(time))
                    OutlinedTextField(label, { label = it.take(100) }, label = { Text("Opis zdarzenia") }, singleLine = true)
                } },
                confirmButton = { TextButton(enabled = label.isNotBlank(), onClick = {
                    onUpdateDetails(details.copy(markers = details.markers + SessionMarker(time, label.trim())))
                    markerTime = null
                }) { Text("Dodaj") } },
                dismissButton = { TextButton(onClick = { markerTime = null }) { Text("Anuluj") } })
        }
    }
}

@Composable
private fun SessionDetailsDialog(details: SessionDetails, onDismiss: () -> Unit, onSave: (SessionDetails) -> Unit) {
    var project by rememberSaveable { mutableStateOf(details.project) }
    var name by rememberSaveable { mutableStateOf(details.name) }
    var notes by rememberSaveable { mutableStateOf(details.notes) }
    var markers by remember { mutableStateOf(details.markers) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Opis sesji", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Anuluj") }
                    TextButton(onClick = { onSave(SessionDetails(project, name, notes, markers)) }) { Text("Zapisz") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(project, { project = it.take(100) }, label = { Text("Projekt") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(name, { name = it.take(100) }, label = { Text("Nazwa sesji") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(notes, { notes = it.take(4000) }, label = { Text("Notatki") }, minLines = 4, modifier = Modifier.fillMaxWidth())
                    Text("Znaczniki (${markers.size}/100)", fontWeight = FontWeight.Bold)
                    Text("Aby dodać znacznik, włącz Kursory na zapisanym wykresie, wybierz punkt A i dotknij + Znacznik.")
                    markers.forEachIndexed { index, marker ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(marker.label)
                                Text(formatTime(marker.timestamp), style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = { markers = markers.filterIndexed { i, _ -> i != index } }) { Text("Usuń") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionPhotoDialog(summary: SavedMeasurementSummary, busy: Boolean, loadPhoto: suspend () -> Bitmap?,
    onSelect: () -> Unit, onRemove: () -> Unit, onExport: () -> Unit, onDismiss: () -> Unit) {
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmReplace by remember { mutableStateOf(false) }
    val bitmap by produceState<Bitmap?>(null, summary.id, summary.photoRevision) {
        value = null
        if (summary.photoRevision != null) {
            value = try { loadPhoto() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Zdjęcie sesji", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val image = bitmap
                    if (image != null) Image(image.asImageBitmap(), contentDescription = "Zdjęcie badanego urządzenia",
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else Text(if (summary.photoRevision == null) "Dodaj zdjęcie badanego urządzenia." else "Wczytywanie zdjęcia lub błąd odczytu.")
                }
                Text("Zdjęcie jest przechowywane lokalnie, maks. 1600 px, bez metadanych. Eksport JPEG osobno.", style = MaterialTheme.typography.bodySmall)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                    TextButton(enabled = !busy, onClick = {
                        if (summary.photoRevision != null) confirmReplace = true else onSelect()
                    }) { Text(if (summary.photoRevision != null) "Zmień" else "Wybierz zdjęcie") }
                    TextButton(enabled = !busy && summary.photoRevision != null, onClick = onExport) { Text("JPEG") }
                    TextButton(enabled = !busy && summary.photoRevision != null, onClick = { confirmRemove = true }) { Text("Usuń") }
                }
            }
        }
    }
    if (confirmRemove || confirmReplace) {
        AlertDialog(onDismissRequest = { confirmRemove = false; confirmReplace = false },
            title = { Text(if (confirmRemove) "Usunąć zdjęcie?" else "Zastąpić zdjęcie?") },
            text = { Text(if (confirmRemove) "Pomiary i opis pozostaną bez zmian." else "Poprzednie zdjęcie zostanie zastąpione dopiero po poprawnym imporcie.") },
            confirmButton = { TextButton(onClick = {
                if (confirmRemove) onRemove() else onSelect()
                confirmRemove = false; confirmReplace = false
            }) { Text("Potwierdź") } },
            dismissButton = { TextButton(onClick = { confirmRemove = false; confirmReplace = false }) { Text("Anuluj") } })
    }
}

private fun formatTime(value: Long) = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault()).format(Date(value))
