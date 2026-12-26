package com.wadamski.ut61dconnect.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.wadamski.ut61dconnect.model.*
import kotlinx.coroutines.CancellationException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class LoadedSeries(val id: String? = null, val record: SavedMeasurement? = null, val error: String? = null)

@Composable
private fun selectedRecord(id: String?, load: suspend (String) -> SavedMeasurement): LoadedSeries {
    val result by produceState(LoadedSeries(),id) {
        value = LoadedSeries(id)
        if (id != null) {
            value = try { LoadedSeries(id, load(id)) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { LoadedSeries(id, error = "Nie można odczytać zapisu.") }
        }
    }
    return if (result.id == id) result else LoadedSeries(id)
}

@Composable
fun SessionComparisonDialog(records: List<SavedMeasurementSummary>, load: suspend (String) -> SavedMeasurement, onDismiss: () -> Unit) {
    val choices = remember(records) { records.filter { it.count >= 2 } }
    var idA by rememberSaveable { mutableStateOf<String?>(null) }
    var idB by rememberSaveable { mutableStateOf<String?>(null) }
    var indexA by rememberSaveable { mutableIntStateOf(0) }
    var indexB by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(choices) {
        if (idA != null && choices.none { it.id == idA }) { idA = null; indexA = 0 }
        if (idB != null && choices.none { it.id == idB }) { idB = null; indexB = 0 }
    }
    val a = selectedRecord(idA, load)
    val b = selectedRecord(idB, load)
    val segmentsA = remember(a.record) { a.record?.segments().orEmpty() }
    val segmentsB = remember(b.record) { b.record?.segments().orEmpty() }
    val result = remember(segmentsA,segmentsB,indexA,indexB,idA,idB) {
        if (idA == null || idB == null || idA == idB) null
        else {
            val first = segmentsA.getOrNull(indexA)
            val second = segmentsB.getOrNull(indexB)
            if (first == null || second == null) null else runCatching { SessionComparison.create(first,second) }
        }
    }
    val comparison = result?.getOrNull()
    val colorA = MaterialTheme.colorScheme.primary
    val colorB = MaterialTheme.colorScheme.tertiary
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(8.dp), shape = MaterialTheme.shapes.medium) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Porównanie serii", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Zamknij") }
                }
                Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Wybierz dwa zapisane przebiegi. Oś czasu rozpoczyna się od zera osobno dla każdego segmentu; nie są to pomiary równoczesne.",
                        style = MaterialTheme.typography.bodySmall)
                    CompareSelector("A", colorA, choices.filter { it.id != idB }, idA, { idA = it; indexA = 0 },
                        a, segmentsA, indexA, { indexA = it })
                    CompareSelector("B", colorB, choices.filter { it.id != idA }, idB, { idB = it; indexB = 0 },
                        b, segmentsB, indexB, { indexB = it })
                    if (comparison != null) {
                        Text("Wspólna jednostka: ${comparison.key.label}", fontWeight = FontWeight.Bold)
                        ComparisonPlot(comparison, colorA, colorB)
                        Text("Czas od początku segmentu [s] • przerwy OL, HOLD i >5 s nie są łączone.", style = MaterialTheme.typography.bodySmall)
                        ComparisonStats("A", colorA, comparison.a, comparison.key.unit)
                        ComparisonStats("B", colorB, comparison.b, comparison.key.unit)
                        Text("Δ średnich B−A: ${number(comparison.b.stats.average - comparison.a.stats.average)} ${comparison.key.unit}",
                            fontWeight = FontWeight.Bold)
                    } else {
                        Text(result?.exceptionOrNull()?.message ?: "Wybierz dwie serie i kompatybilne segmenty.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareSelector(label: String, color: Color, choices: List<SavedMeasurementSummary>, id: String?,
    onSelect: (String) -> Unit, loaded: LoadedSeries, segments: List<List<Ut61dReading>>, index: Int, onIndex: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text("Seria $label", color = color, fontWeight = FontWeight.Bold)
            Box {
                OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(choices.firstOrNull { it.id == id }?.let { recordLabel(it) } ?: "Wybierz zapis", maxLines = 2)
                }
                DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    choices.forEach { choice ->
                        DropdownMenuItem(text = { Text(recordLabel(choice), maxLines = 2) }, onClick = {
                            open = false; onSelect(choice.id)
                        })
                    }
                }
            }
            if (loaded.error != null) Text(loaded.error, color = MaterialTheme.colorScheme.error)
            else if (id != null && loaded.record == null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else if (segments.isNotEmpty()) {
                val segment = segments.getOrNull(index)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onIndex(index-1) }, enabled = index > 0) { Text("‹") }
                    Text("Segment ${index+1}/${segments.size}: ${segment?.size ?: 0} ramek • " +
                        (segment?.lastOrNull()?.let { MeasurementKey.from(it).label } ?: ""), modifier = Modifier.weight(1f))
                    TextButton(onClick = { onIndex(index+1) }, enabled = index < segments.lastIndex) { Text("›") }
                }
            }
        }
    }
}

@Composable
private fun ComparisonStats(label: String, color: Color, series: ComparisonSeries, unit: String) {
    val stats = series.stats
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
            Text("Seria $label • ${stats.count}/${series.samples.size} wartości • ${number(series.durationMs/1000.0)} s", color = color, fontWeight = FontWeight.Bold)
            Text("MIN ${number(stats.min)} • MAX ${number(stats.max)} $unit")
            Text("ŚR ${number(stats.average)} • σ ${number(stats.stdDev)} $unit")
        }
    }
}

@Composable
private fun ComparisonPlot(data: SessionComparison, colorA: Color, colorB: Color) {
    val axis = MaterialTheme.colorScheme.onSurfaceVariant
    val grid = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.fillMaxWidth().height(260.dp)) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.sp.toPx(); color = axis.toArgb() }
        val labels = (0..4).map { number(data.upperBound-(data.upperBound-data.lowerBound)*it/4.0) }
        val left = (labels.maxOf { paint.measureText(it) } + 8.dp.toPx()).coerceAtMost(size.width * 0.42f)
        val right = size.width - 6.dp.toPx()
        val top = 8.dp.toPx()
        val bottom = size.height - 25.dp.toPx()
        if (right <= left || bottom <= top) return@Canvas
        val width = right-left
        val height = bottom-top
        val native = drawContext.canvas.nativeCanvas
        for (i in 0..4) {
            val y = top + height*i/4f
            drawLine(grid, Offset(left,y), Offset(right,y))
            paint.textAlign = Paint.Align.RIGHT
            native.drawText(labels[i],left-4.dp.toPx(),y-(paint.ascent()+paint.descent())/2,paint)
        }
        for (i in 0..2) {
            val x = left + width*i/2f
            drawLine(grid,Offset(x,top),Offset(x,bottom))
            paint.textAlign = when (i) { 0 -> Paint.Align.LEFT; 2 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
            native.drawText(number(data.durationMs/1000.0*i/2.0),x,bottom+15.dp.toPx(),paint)
        }
        drawLine(axis,Offset(left,top),Offset(left,bottom))
        drawLine(axis,Offset(left,bottom),Offset(right,bottom))
        for ((series,color) in listOf(data.a to colorA,data.b to colorB)) {
            var prior: Offset? = null
            var priorTime: Long? = null
            for (sample in series.samples) {
                val value = sample.value?.takeIf { it.isFinite() }
                if (value == null) { prior = null; priorTime = null; continue }
                val x = left + width*(sample.timestamp.toDouble()/data.durationMs).toFloat().coerceIn(0f,1f)
                val y = bottom - height*((value-data.lowerBound)/(data.upperBound-data.lowerBound)).toFloat().coerceIn(0f,1f)
                val point = Offset(x,y)
                if (priorTime?.let { sample.timestamp-it <= 5000L } == true) {
                    prior?.let { drawLine(color,it,point,1.8.dp.toPx(),StrokeCap.Round) }
                }
                drawCircle(color,1.8.dp.toPx(),point)
                prior = point
                priorTime = sample.timestamp
            }
        }
    }
}

private fun number(value: Double) = String.format(Locale.getDefault(),"%.5g",value)
private fun recordLabel(s: SavedMeasurementSummary): String =
    s.details.name.ifBlank { s.title } + " • " + SimpleDateFormat("dd.MM HH:mm:ss",Locale.getDefault()).format(Date(s.savedAt))
