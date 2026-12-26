package com.wadamski.ut61dconnect.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wadamski.ut61dconnect.model.MeasurementChart
import com.wadamski.ut61dconnect.model.SessionMarker
import com.wadamski.ut61dconnect.model.MeasurementUnits
import com.wadamski.ut61dconnect.model.ChartWindow
import com.wadamski.ut61dconnect.model.VisibleStatistics
import com.wadamski.ut61dconnect.model.fullWindow
import com.wadamski.ut61dconnect.model.windowed
import com.wadamski.ut61dconnect.model.nearestNumeric
import com.wadamski.ut61dconnect.model.movingAverage
import com.wadamski.ut61dconnect.model.needsScrollableChart
import com.wadamski.ut61dconnect.model.Ut61dReading
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MeasurementChartView(
    readings: List<Ut61dReading>,
    paused: Boolean,
    isConnected: Boolean,
    hasLiveReading: Boolean,
    expanded: Boolean,
    onTogglePause: () -> Unit,
    onToggleExpand: () -> Unit,
    modifier: Modifier = Modifier,
    archived: Boolean = false,
    maxSamples: Int = MeasurementChart.MAX_LIVE_SAMPLES,
    automationStatus: String? = null,
    automationAlarm: Boolean = false,
    advancedMode: Boolean = true,
    markers: List<SessionMarker> = emptyList(),
    onMarkCursor: ((Long) -> Unit)? = null
) {
    val effectiveMaxSamples = if (advancedMode || archived) maxSamples else minOf(maxSamples, MeasurementChart.MAX_SAMPLES)
    val fullChart = remember(readings, effectiveMaxSamples) { MeasurementChart.from(readings, effectiveMaxSamples) }
    val last = readings.firstOrNull()
    val seriesKey = last?.let { listOf(MeasurementUnits.family(it.measurementMode), it.isAc, it.isDc, it.isRel,
        if (it.measurementMode == null) it.unit else null, if (archived) readings.lastOrNull()?.timestamp else null, advancedMode) }
    var durationMs by remember(seriesKey) { mutableStateOf<Long?>(if (archived || !advancedMode) null else 60_000L) }
    var manualWindow by remember(seriesKey) { mutableStateOf<ChartWindow?>(null) }
    var cursorMode by remember(seriesKey) { mutableStateOf(false) }
    var cursorA by remember(seriesKey) { mutableStateOf<Long?>(null) }
    var cursorB by remember(seriesKey) { mutableStateOf<Long?>(null) }
    var chooseA by remember(seriesKey) { mutableStateOf(true) }
    var averageLine by remember(seriesKey) { mutableStateOf(false) }
    val window = fullChart?.let { manualWindow?.clamp(it.fullWindow) ?: it.fullWindow.latest(durationMs) }
    val chart = remember(fullChart, window) { if (fullChart != null && window != null) fullChart.windowed(window) else null }
    val stats = remember(chart) { chart?.let { VisibleStatistics.from(it.samples) } }
    val a = fullChart?.samples?.firstOrNull { it.timestamp == cursorA && it.value?.isFinite() == true }
    val b = fullChart?.samples?.firstOrNull { it.timestamp == cursorB && it.value?.isFinite() == true }
    val selectionStats = remember(fullChart, a, b) {
        if (fullChart != null && a != null && b != null) {
            VisibleStatistics.from(fullChart.samples.filter { it.timestamp in minOf(a.timestamp,b.timestamp)..maxOf(a.timestamp,b.timestamp) })
        } else null
    }
    fun transform(zoom: Double, pan: Double, anchor: Double) {
        val bounds = fullChart?.fullWindow ?: return
        val current = manualWindow?.clamp(bounds) ?: window ?: return
        manualWindow = current.zoom(zoom, anchor, bounds).pan(pan, bounds)
    }
    fun chooseCursor(fraction: Double) {
        if (!cursorMode || window == null || chart == null) return
        val sample = chart.nearestNumeric(window.timeAt(fraction)) ?: return
        manualWindow = window
        if (chooseA) cursorA = sample.timestamp else cursorB = sample.timestamp
        chooseA = !chooseA
    }
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scrollable = needsScrollableChart(maxHeight.value - (if (advancedMode) 130f else 0f) - (if (automationStatus.isNullOrBlank()) 0f else 24f) - (if (cursorMode) 52f else 0f) - (if (cursorMode && onMarkCursor != null) 48f else 0f), LocalDensity.current.fontScale)
            Column(
                modifier = (if (scrollable) Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    else Modifier.fillMaxSize()).padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        when {
                            archived -> "ZAPISANY WYKRES"
                            paused -> "PAUZA"
                            isConnected && hasLiveReading -> "NA ŻYWO"
                            isConnected -> "BRAK NOWYCH DANYCH"
                            else -> "ARCHIWUM"
                        },
                        color = if (paused || !isConnected || !hasLiveReading) colorScheme.onSurfaceVariant else colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = chart?.let { "${it.validCount}/${it.samples.size} pomiarów • ${it.unit}" }
                            ?: "Brak danych liczbowych",
                        fontSize = 12.sp,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (!automationStatus.isNullOrBlank()) {
                    Text(automationStatus, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                        color = if (automationAlarm) colorScheme.error else colorScheme.primary)
                }
                if (!archived) Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onTogglePause,
                        enabled = paused || readings.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(if (paused) "Wznów widok" else "Wstrzymaj widok")
                    }
                    Button(onClick = onToggleExpand, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                        Text(if (expanded) "Zamknij" else "Pełny ekran")
                    }
                }

                if (chart == null) {
                    Box(if (scrollable) Modifier.fillMaxWidth().height(150.dp) else Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            if (readings.isEmpty()) "Oczekiwanie na pomiary…" else "Brak wartości do narysowania (OL / NCV).",
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    if (last != null) {
                        Text(
                            "Ostatni: ${last.formattedValue} ${last.unit}",
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                    if (advancedMode) ChartNavigation(
                        durationMs = durationMs,
                        manual = manualWindow != null,
                        cursorMode = cursorMode,
                        averageLine = averageLine,
                        onRange = { selected -> durationMs = selected; manualWindow = null; cursorA = null; cursorB = null; chooseA = true },
                        onZoom = { factor -> transform(factor, 0.0, 0.5) },
                        onPan = { fraction -> transform(1.0, fraction, 0.5) },
                        onReset = { manualWindow = null; cursorA = null; cursorB = null; chooseA = true },
                        onCursor = {
                            cursorMode = !cursorMode
                            if (!cursorMode) { cursorA = null; cursorB = null; chooseA = true }
                        },
                        onAverage = { averageLine = !averageLine }
                    )
                    if (advancedMode && stats != null) {
                        Text("Okno: MIN " + shortNumber(stats.min) + " • MAX " + shortNumber(stats.max) +
                            " • ŚR " + shortNumber(stats.average) + " • σ " + shortNumber(stats.stdDev) + " " + chart.unit,
                            fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
                    } else if (advancedMode) Text("Brak wartości liczbowych w wybranym oknie.", fontSize = 11.sp)
                    if (advancedMode && cursorMode) {
                        Text("Dotknij wykresu: kursor " + (if (chooseA) "A" else "B") +
                            " • A: " + (a?.value?.let(::shortNumber) ?: "–") +
                            " • B: " + (b?.value?.let(::shortNumber) ?: "–") + " " + chart.unit,
                            fontSize = 11.sp, color = colorScheme.primary)
                        if (a != null && onMarkCursor != null) {
                            TextButton(onClick = { onMarkCursor(a.timestamp) }) { Text("+ Znacznik A") }
                        }
                        if (a != null && b != null && a.value != null && b.value != null) {
                            val deltaT = (b.timestamp - a.timestamp) / 1000.0
                            val delta = b.value - a.value
                            Text("Δt " + shortNumber(deltaT) + " s • Δ " + shortNumber(delta) + " " + chart.unit +
                                if (deltaT != 0.0) " • Δ/t " + shortNumber(delta / deltaT) + " " + chart.unit + "/s" else "",
                                fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            if (selectionStats != null) Text("A–B: " + selectionStats.count + " próbek • ŚR " + shortNumber(selectionStats.average) + " • σ " + shortNumber(selectionStats.stdDev) + " " + chart.unit, fontSize = 11.sp)
                        }
                    }
                    ChartCanvas(chart, if (scrollable) Modifier.fillMaxWidth().height(200.dp)
                        else Modifier.fillMaxWidth().weight(1f),
                        interactive = advancedMode, cursorMode = cursorMode, cursorA = cursorA, cursorB = cursorB,
                        averageLine = averageLine, markers = markers, onTransform = ::transform, onTap = ::chooseCursor)
                    Text(
                        when {
                            archived && advancedMode -> "Czas HH:mm:ss • przesuń lub uszczypnij wykres"
                            archived -> "Czas HH:mm:ss • zapisane ramki"
                            advancedMode -> "Czas HH:mm:ss • ostatnie maks. $effectiveMaxSamples ramek • przesuń lub uszczypnij wykres"
                            else -> "Czas HH:mm:ss • ostatnie maks. $effectiveMaxSamples ramek"
                        },
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

private fun shortNumber(value: Double): String = String.format(Locale.getDefault(), "%.5g", value)

@Composable
private fun ChartNavigation(
    durationMs: Long?, manual: Boolean, cursorMode: Boolean, averageLine: Boolean,
    onRange: (Long?) -> Unit, onZoom: (Double) -> Unit, onPan: (Double) -> Unit,
    onReset: () -> Unit, onCursor: () -> Unit, onAverage: () -> Unit
) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("1 min" to 60_000L, "5 min" to 300_000L, "15 min" to 900_000L, "60 min" to 3_600_000L, "Całość" to null)
            .forEach { (label, duration) ->
                FilterChip(selected = !manual && durationMs == duration, onClick = { onRange(duration) },
                    label = { Text(label, fontSize = 11.sp) })
            }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = { onPan(-0.3) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("◀") }
        TextButton(onClick = { onZoom(0.5) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("−") }
        TextButton(onClick = { onZoom(2.0) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+") }
        TextButton(onClick = { onPan(0.3) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("▶") }
        FilterChip(selected = cursorMode, onClick = onCursor, label = { Text("Kursory", fontSize = 11.sp) })
        FilterChip(selected = averageLine, onClick = onAverage, label = { Text("ŚR 10", fontSize = 11.sp) })
        TextButton(onClick = onReset) { Text(if (manual) "Śledź" else "Reset", fontSize = 11.sp) }
    }
}

@Composable
private fun ChartCanvas(
    chart: MeasurementChart, modifier: Modifier = Modifier,
    interactive: Boolean, cursorMode: Boolean, cursorA: Long?, cursorB: Long?, averageLine: Boolean,
    markers: List<SessionMarker>, onTransform: (Double, Double, Double) -> Unit, onTap: (Double) -> Unit
) {
    val lineColor = MaterialTheme.colorScheme.primary
    val axisColor = MaterialTheme.colorScheme.onSurfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val locale = Locale.getDefault()
    val timeFormatter = remember(locale) { SimpleDateFormat("HH:mm:ss", locale) }
    val yLabels = remember(chart.lowerBound, chart.upperBound, locale) {
        (0..4).map { tick ->
            val value = chart.upperBound - (chart.upperBound - chart.lowerBound) * tick / 4.0
            String.format(locale, "%.5g", value)
        }
    }
    val xLabels = remember(chart.startTime, chart.endTime, timeFormatter) {
        (0..2).map { tick ->
            val time = chart.startTime + (chart.endTime - chart.startTime) * tick / 2
            timeFormatter.format(Date(time))
        }
    }
    val currentLabels by rememberUpdatedState(yLabels)
    val currentTransform by rememberUpdatedState(onTransform)
    val currentTap by rememberUpdatedState(onTap)
    val averages = remember(chart, averageLine) { if (averageLine) chart.movingAverage() else emptyList() }
    val averageColor = MaterialTheme.colorScheme.tertiary
    val cursorColor = MaterialTheme.colorScheme.secondary
    val pointerModifier = if (!interactive) Modifier else Modifier.pointerInput(Unit) {
        detectTransformGestures { centroid, pan, zoom, _ ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.sp.toPx() }
            val left = (currentLabels.maxOf { paint.measureText(it) } + 8.dp.toPx()).coerceAtMost(size.width * 0.4f)
            val right = size.width - 6.dp.toPx()
            val width = (right - left).coerceAtLeast(1f)
            val anchor = ((centroid.x - left) / width).coerceIn(0f, 1f)
            if (zoom != 1f || kotlin.math.abs(pan.x) > 0.5f) currentTransform(zoom.toDouble(), (-pan.x / width).toDouble(), anchor.toDouble())
        }
    }.then(if (cursorMode) Modifier.pointerInput(Unit) {
        detectTapGestures { point ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.sp.toPx() }
            val left = (currentLabels.maxOf { paint.measureText(it) } + 8.dp.toPx()).coerceAtMost(size.width * 0.4f)
            val right = size.width - 6.dp.toPx()
            if (point.x in left..right && right > left) currentTap(((point.x - left) / (right - left)).toDouble())
        }
    } else Modifier)
    Canvas(
        modifier = modifier.then(pointerModifier).semantics {
            contentDescription = "Wykres pomiarów ${chart.unit}, ${chart.validCount} wartości."
        }
    ) {
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = axisColor.toArgb()
            textSize = 10.sp.toPx()
        }
        val left = (yLabels.maxOf { labelPaint.measureText(it) } + 8.dp.toPx()).coerceAtMost(size.width * 0.4f)
        val right = size.width - 6.dp.toPx()
        val top = 10.dp.toPx()
        val bottom = size.height - 23.dp.toPx()
        if (right <= left || bottom <= top) return@Canvas
        val width = right - left
        val height = bottom - top

        val native = drawContext.canvas.nativeCanvas
        for (tick in 0..4) {
            val y = top + height * tick / 4f
            drawLine(gridColor, Offset(left, y), Offset(right, y), strokeWidth = 0.8.dp.toPx())
            labelPaint.textAlign = Paint.Align.RIGHT
            native.drawText(yLabels[tick], left - 5.dp.toPx(), y - (labelPaint.ascent() + labelPaint.descent()) / 2, labelPaint)
        }
        for (tick in 0..2) {
            val x = left + width * tick / 2f
            drawLine(gridColor, Offset(x, top), Offset(x, bottom), strokeWidth = 0.8.dp.toPx())
            if (tick != 1 || width > labelPaint.measureText(xLabels[1]) * 3 + 16.dp.toPx()) {
                labelPaint.textAlign = when (tick) {
                    0 -> Paint.Align.LEFT
                    2 -> Paint.Align.RIGHT
                    else -> Paint.Align.CENTER
                }
                native.drawText(xLabels[tick], x, bottom + 15.dp.toPx(), labelPaint)
            }
        }

        drawLine(axisColor, Offset(left, top), Offset(left, bottom), 1.dp.toPx())
        drawLine(axisColor, Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())

        var previous: Offset? = null
        var lastValid: Offset? = null
        var previousTimestamp: Long? = null
        for (sample in chart.samples) {
            val value = sample.value?.takeIf { it.isFinite() }
            if (value == null) {
                previous = null
                previousTimestamp = null
                continue
            }
            val point = Offset(
                x = left + chart.xFraction(sample.timestamp) * width,
                y = bottom - chart.yFraction(value) * height
            )
            // Do not suggest a continuous measurement across a long data gap.
            if (previousTimestamp?.let { sample.timestamp - it <= 5000 } == true) {
                previous?.let { drawLine(lineColor, it, point, 2.dp.toPx(), StrokeCap.Round) }
            }
            drawCircle(lineColor, radius = 2.dp.toPx(), center = point)
            previous = point
            previousTimestamp = sample.timestamp
            lastValid = point
        }
        if (averageLine) {
            var prior: Offset? = null
            var priorTime: Long? = null
            chart.samples.forEachIndexed { index, sample ->
                val value = averages.getOrNull(index)
                if (value == null) { prior = null; priorTime = null }
                else {
                    val point = Offset(left + chart.xFraction(sample.timestamp) * width, bottom - chart.yFraction(value) * height)
                    if (priorTime?.let { sample.timestamp - it <= 5000 } == true) {
                        prior?.let { drawLine(averageColor, it, point, 2.dp.toPx(), StrokeCap.Round) }
                    }
                    prior = point
                    priorTime = sample.timestamp
                }
            }
        }
        markers.forEachIndexed { index, marker ->
            if (marker.timestamp in chart.startTime..chart.endTime) {
                val x = left + chart.xFraction(marker.timestamp) * width
                drawLine(averageColor, Offset(x, top), Offset(x, bottom), 1.5.dp.toPx())
                drawCircle(averageColor, 3.dp.toPx(), Offset(x, top))
                labelPaint.color = averageColor.toArgb()
                labelPaint.textAlign = Paint.Align.CENTER
                native.drawText("◆", x, top + (12 + index % 3 * 10).dp.toPx(), labelPaint)
            }
        }
        if (cursorMode) {
            listOf("A" to cursorA, "B" to cursorB).forEach { (label, time) ->
                if (time != null && time in chart.startTime..chart.endTime) {
                    val sample = chart.samples.firstOrNull { it.timestamp == time && it.value?.isFinite() == true }
                    if (sample?.value != null) {
                        val x = left + chart.xFraction(time) * width
                        val y = bottom - chart.yFraction(sample.value) * height
                        drawLine(cursorColor, Offset(x, top), Offset(x, bottom), 1.5.dp.toPx())
                        drawCircle(cursorColor, 5.dp.toPx(), Offset(x, y))
                        labelPaint.color = cursorColor.toArgb()
                        labelPaint.textAlign = Paint.Align.CENTER
                        native.drawText(label, x, top + 14.dp.toPx(), labelPaint)
                    }
                }
            }
        }
        lastValid?.let { point ->
            drawCircle(surface, radius = 5.dp.toPx(), center = point)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = point)
        }
    }
}
