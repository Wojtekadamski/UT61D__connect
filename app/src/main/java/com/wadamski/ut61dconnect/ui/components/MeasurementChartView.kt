package com.wadamski.ut61dconnect.ui.components

import android.graphics.Paint
import android.view.MotionEvent
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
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
import androidx.compose.ui.input.pointer.RequestDisallowInterceptTouchEvent
import androidx.compose.ui.input.pointer.pointerInteropFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import com.wadamski.ut61dconnect.model.MeasurementKey
import com.wadamski.ut61dconnect.model.normalizedTo
import com.wadamski.ut61dconnect.model.ChartWindow
import com.wadamski.ut61dconnect.model.VisibleStatistics
import com.wadamski.ut61dconnect.model.fullWindow
import com.wadamski.ut61dconnect.model.windowed
import com.wadamski.ut61dconnect.model.nearestNumeric
import com.wadamski.ut61dconnect.model.cursorStep
import com.wadamski.ut61dconnect.model.pickCursorA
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
    onMarkCursor: ((Long) -> Unit)? = null,
    scrollWithParent: Boolean = false
) {
    val effectiveMaxSamples = if (advancedMode || archived) maxSamples else minOf(maxSamples, MeasurementChart.MAX_SAMPLES)
    val last = readings.firstOrNull()
    val seriesKey = last?.let { listOf(MeasurementUnits.family(it.measurementMode), it.isAc, it.isDc, it.isRel,
        if (it.measurementMode == null) it.unit else null, if (archived) readings.lastOrNull()?.timestamp else null, advancedMode) }
    var durationMs by remember(seriesKey) { mutableStateOf<Long?>(if (archived || !advancedMode) null else 60_000L) }
    var inspection by remember(seriesKey) { mutableStateOf<List<Ut61dReading>?>(null) }
    val chartInput = inspection ?: readings
    val fullChart = remember(chartInput,effectiveMaxSamples) { MeasurementChart.from(chartInput,effectiveMaxSamples) }
    var manualWindow by remember(seriesKey) { mutableStateOf<ChartWindow?>(null) }
    var cursorMode by remember(seriesKey) { mutableStateOf(false) }
    var cursorA by remember(seriesKey) { mutableStateOf<Long?>(null) }
    var cursorB by remember(seriesKey) { mutableStateOf<Long?>(null) }
    var chooseA by remember(seriesKey) { mutableStateOf(true) }
    var touchCount by remember(seriesKey) { mutableStateOf(0) }
    val cursorTimeFormatter = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }
    var averageLine by remember(seriesKey) { mutableStateOf(false) }
    var analysisSelection by remember(advancedMode) { mutableStateOf<ChartAnalysisSnapshot?>(null) }
    var analysisPage by remember { mutableStateOf(0) }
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
    fun openAnalysis() {
        // Snapshot what the user is looking at, not the next live frame.
        val latest = chartInput.firstOrNull() ?: return
        val samples = chart?.samples ?: chartInput.take(effectiveMaxSamples)
            .takeWhile { MeasurementKey.from(it).compatibleWith(MeasurementKey.from(latest)) }
            .filter { durationMs == null || it.timestamp >= latest.timestamp - checkNotNull(durationMs) }
            .map { it.normalizedTo(latest.unit) }.sortedBy { it.timestamp }
        val selection = if (cursorMode && a != null && b != null && fullChart != null)
            fullChart.samples.filter { it.timestamp in minOf(a.timestamp,b.timestamp)..maxOf(a.timestamp,b.timestamp) }
        else null
        analysisSelection = ChartAnalysisSnapshot(samples.toList(), selection?.toList(), chart?.unit ?: latest.unit)
        analysisPage = 0
    }
    fun inspect() {
        if (!archived && inspection == null) inspection = readings.toList()
    }
    fun resetInspection() {
        inspection = null; manualWindow = null; cursorA = null; cursorB = null; cursorMode = false; chooseA = true
    }
    fun transform(zoom: Double, pan: Double, anchor: Double) {
        val bounds = fullChart?.fullWindow ?: return
        val current = window ?: return
        val next = current.zoom(zoom, anchor, bounds).pan(pan, bounds)
        if (next != current) { inspect(); manualWindow = next }
    }
    fun chooseCursor(targetA: Boolean, fraction: Double) {
        if (!cursorMode || window == null || chart == null) return
        val sample = chart.nearestNumeric(window.timeAt(fraction)) ?: return
        chooseA = targetA
        if (targetA) cursorA = sample.timestamp else cursorB = sample.timestamp
    }
    fun stepCursor(direction: Int) {
        val sample = chart?.cursorStep(if (chooseA) cursorA else cursorB,direction) ?: return
        if (chooseA) cursorA = sample.timestamp else cursorB = sample.timestamp
    }
    val colorScheme = MaterialTheme.colorScheme
    if (advancedMode) analysisSelection?.let { snapshot ->
        when (analysisPage) {
            0 -> AlertDialog(
                onDismissRequest = { analysisSelection = null },
                title = { Text("Analiza danych") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Analiza wybranego okna. Odczyty i zapis nadal działają.")
                        OutlinedButton(onClick = { analysisPage = 1 }, modifier = Modifier.fillMaxWidth()) {
                            Text("Statystyka i histogram")
                        }
                        OutlinedButton(onClick = { analysisPage = 2 }, modifier = Modifier.fillMaxWidth()) {
                            Text("Anomalie w oknie")
                        }
                        if (!snapshot.selection.isNullOrEmpty()) OutlinedButton(onClick = { analysisPage = 3 }, modifier = Modifier.fillMaxWidth()) {
                            Text("Anomalie między A i B")
                        }
                        Text("Podejrzane skoki, przerwy i próbki nieliczbowe. Surowe dane pozostają bez zmian.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { analysisSelection = null }) { Text("Zamknij") } }
            )
            1 -> AdvancedStatisticsDialog(windowSamples = snapshot.window, unit = snapshot.unit,
                cursorSamples = snapshot.selection, onDismiss = { analysisSelection = null })
            2 -> MeasurementAnomaliesDialog(samples = snapshot.window, onDismiss = { analysisSelection = null })
            3 -> MeasurementAnomaliesDialog(samples = snapshot.selection.orEmpty(), onDismiss = { analysisSelection = null })
        }
    }
    Surface(
        modifier = modifier,
        color = colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp
    ) {
        BoxWithConstraints(if (scrollWithParent) Modifier.fillMaxWidth() else Modifier.fillMaxSize()) {
            val scrollable = !scrollWithParent && needsScrollableChart(maxHeight.value - (if (advancedMode) 253f else 0f) - (if (automationStatus.isNullOrBlank()) 0f else 24f) - (if (cursorMode) 179f else 0f) - (if (cursorMode && onMarkCursor != null) 48f else 0f), LocalDensity.current.fontScale)
            val fixedPlot = scrollWithParent || scrollable
            Column(
                modifier = (when {
                    scrollWithParent -> Modifier.fillMaxWidth()
                    scrollable -> Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    else -> Modifier.fillMaxSize()
                }).padding(10.dp),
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
                            inspection != null -> "ANALIZA • widok zatrzymany"
                            paused -> "PAUZA WIDOKU"
                            isConnected && hasLiveReading -> "NA ŻYWO"
                            isConnected -> "BRAK NOWYCH DANYCH"
                            else -> "ARCHIWUM"
                        },
                        color = if (paused || inspection != null || !isConnected || !hasLiveReading) colorScheme.onSurfaceVariant else colorScheme.primary,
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
                        onClick = {
                            if (inspection != null) { resetInspection(); if (paused) onTogglePause() }
                            else onTogglePause()
                        },
                        enabled = inspection != null || paused || readings.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    ) {
                        Text(if (paused || inspection != null) "Wznów widok" else "Wstrzymaj widok")
                    }
                    Button(onClick = onToggleExpand, modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)) {
                        Text(if (expanded) "Zamknij" else "Pełny ekran")
                    }
                }

                if (advancedMode && chartInput.isNotEmpty()) {
                    OutlinedButton(onClick = ::openAnalysis, modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                        Text("Analiza danych", fontSize = 12.sp)
                    }
                }
                if (chart == null) {
                    Box(if (fixedPlot) Modifier.fillMaxWidth().height(150.dp) else Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            if (readings.isEmpty()) "Oczekiwanie na pomiary…" else "Brak wartości do narysowania (OL / NCV).",
                            color = colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                } else {
                    val lastVisible = chart.samples.lastOrNull()
                    if (lastVisible != null) {
                        Text(
                            "Ostatni w oknie: ${lastVisible.formattedValue} ${lastVisible.unit}",
                            color = colorScheme.onSurface,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                    if (advancedMode) ChartNavigation(
                        durationMs = durationMs,
                        manual = manualWindow != null,
                        inspecting = inspection != null,
                        window = checkNotNull(window),
                        bounds = checkNotNull(fullChart).fullWindow,
                        cursorMode = cursorMode,
                        averageLine = averageLine,
                        onRange = { selected -> durationMs = selected; manualWindow = null; cursorA = null; cursorB = null; cursorMode = false; chooseA = true },
                        onZoom = { factor -> transform(factor, 0.0, 0.5) },
                        onPan = { fraction -> transform(1.0, fraction, 0.5) },
                        onReset = { resetInspection(); if (archived) durationMs = null },
                        onCursor = {
                            if (cursorMode) { cursorMode = false; cursorA = null; cursorB = null; chooseA = true }
                            else if (chart.validCount > 0) {
                                inspect(); manualWindow = window; cursorMode = true; chooseA = true; touchCount = 0
                                cursorA = chart.samples.firstOrNull { it.value?.isFinite() == true }?.timestamp
                                cursorB = chart.samples.lastOrNull { it.value?.isFinite() == true }?.timestamp
                            }
                        },
                        cursorEnabled = chart.validCount > 0,
                        onAverage = { averageLine = !averageLine }
                    )
                    if (advancedMode && stats != null) {
                        Text("Okno: MIN " + shortNumber(stats.min) + " • MAX " + shortNumber(stats.max) +
                            " • ŚR " + shortNumber(stats.average) + " • σ " + shortNumber(stats.stdDev) + " " + chart.unit,
                            fontSize = 11.sp, color = colorScheme.onSurfaceVariant)
                    } else if (advancedMode) Text("Brak wartości liczbowych w wybranym oknie.", fontSize = 11.sp)
                    if (advancedMode && cursorMode) {
                        Text("Chwyć linię A lub B i przeciągnij. Dotknij innego miejsca, aby ustawić wybrany kursor. Strzałki przesuwają o jedną próbkę.",
                            style = MaterialTheme.typography.bodySmall, color = colorScheme.primary)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),verticalAlignment = Alignment.CenterVertically) {
                            FilterChip(selected = chooseA,onClick = { chooseA = true },label = { Text("Kursor A") })
                            FilterChip(selected = !chooseA,onClick = { chooseA = false },label = { Text("Kursor B") })
                            OutlinedButton(onClick = { stepCursor(-1) },enabled = chart.validCount > 0,
                                contentPadding = PaddingValues(horizontal = 8.dp)) { Text("◀ Punkt") }
                            OutlinedButton(onClick = { stepCursor(1) },enabled = chart.validCount > 0,
                                contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Punkt ▶") }
                        }
                        fun visibleLabel(reading: Ut61dReading?): String = if (reading == null) "–"
                            else shortNumber(reading.value!!) + " @ " + cursorTimeFormatter.format(Date(reading.timestamp)) +
                                if (reading.timestamp in chart.startTime..chart.endTime) "" else " (poza oknem)"
                        Text("A: ${visibleLabel(a)} • B: ${visibleLabel(b)} ${chart.unit}",modifier = Modifier.testTag("chart_cursor_values"),
                            fontSize = 11.sp,color = colorScheme.primary)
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
                    ChartCanvas(chart, if (fixedPlot) Modifier.fillMaxWidth().height(240.dp)
                        else Modifier.fillMaxWidth().weight(1f),
                        interactive = advancedMode, cursorMode = cursorMode, cursorA = cursorA, cursorB = cursorB,
                        averageLine = averageLine, markers = markers, activeA = chooseA, onTransform = ::transform,
                        onCursorMove = ::chooseCursor, onCursorTouch = { touchCount++ })
                    if (advancedMode && cursorMode) {
                        val target = if (chooseA) cursorA else cursorB
                        Text("Suwak kursora ${if (chooseA) "A" else "B"} • dotknięcia wykresu: $touchCount",
                            modifier = Modifier.testTag("chart_touch_count"),fontSize = 11.sp,
                            color = colorScheme.onSurfaceVariant)
                        Slider(value = target?.let { chart.xFraction(it) } ?: 0f,
                            onValueChange = { chooseCursor(chooseA,it.toDouble()) },
                            enabled = chart.validCount > 0,
                            modifier = Modifier.fillMaxWidth().testTag("chart_cursor_slider"))
                    }
                    Text(
                        when {
                            archived && advancedMode -> if (cursorMode) "Czas HH:mm:ss • dotknij lub przeciągnij A/B" else "Czas HH:mm:ss • przesuń lub uszczypnij wykres"
                            archived -> "Czas HH:mm:ss • zapisane ramki"
                            advancedMode -> if (cursorMode) "Czas HH:mm:ss • dotknij lub przeciągnij A/B" else "Czas HH:mm:ss • maks. $effectiveMaxSamples ramek • przesuń lub uszczypnij wykres"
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

private data class ChartAnalysisSnapshot(
    val window: List<Ut61dReading>,
    val selection: List<Ut61dReading>?,
    val unit: String
)

private fun shortNumber(value: Double): String = String.format(Locale.getDefault(), "%.5g", value)

@Composable
private fun ChartNavigation(
    durationMs: Long?, manual: Boolean, inspecting: Boolean, window: ChartWindow, bounds: ChartWindow,
    cursorMode: Boolean, averageLine: Boolean, cursorEnabled: Boolean,
    onRange: (Long?) -> Unit, onZoom: (Double) -> Unit, onPan: (Double) -> Unit,
    onReset: () -> Unit, onCursor: () -> Unit, onAverage: () -> Unit
) {
    Text("Okno: ${shortNumber(window.duration/1000.0)} s z ${shortNumber(bounds.duration/1000.0)} s",modifier = Modifier.testTag("chart_window_duration"),
        fontSize = 12.sp,fontWeight = FontWeight.Medium)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf("1 min" to 60_000L, "5 min" to 300_000L, "15 min" to 900_000L, "60 min" to 3_600_000L, "Całość" to null)
            .forEach { (label, duration) ->
                FilterChip(selected = !manual && durationMs == duration, onClick = { onRange(duration) },
                    label = { Text(label, fontSize = 11.sp) })
            }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onZoom(0.5) },enabled = window.canZoomOut(bounds),modifier = Modifier.testTag("chart_zoom_out"),
            contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Pomniejsz −",fontSize = 11.sp) }
        OutlinedButton(onClick = { onZoom(2.0) },enabled = window.canZoomIn(bounds),modifier = Modifier.testTag("chart_zoom_in"),
            contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Powiększ +",fontSize = 11.sp) }
        TextButton(onClick = { onPan(-0.3) },enabled = window.canPanLeft(bounds),
            contentPadding = PaddingValues(horizontal = 8.dp)) { Text("◀ Wstecz",fontSize = 11.sp) }
        TextButton(onClick = { onPan(0.3) },enabled = window.canPanRight(bounds),
            contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Dalej ▶",fontSize = 11.sp) }
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        FilterChip(selected = cursorMode,enabled = cursorMode || cursorEnabled,onClick = onCursor,label = { Text("Kursory",fontSize = 11.sp) })
        FilterChip(selected = averageLine,onClick = onAverage,label = { Text("ŚR 10",fontSize = 11.sp) })
        TextButton(onClick = onReset) { Text(if (inspecting) "Wróć do odczytu" else if (manual) "Reset okna" else "Reset",fontSize = 11.sp) }
    }
}

@Composable
private fun ChartCanvas(
    chart: MeasurementChart, modifier: Modifier = Modifier,
    interactive: Boolean, cursorMode: Boolean, cursorA: Long?, cursorB: Long?, averageLine: Boolean,
    markers: List<SessionMarker>, activeA: Boolean, onTransform: (Double, Double, Double) -> Unit,
    onCursorMove: (Boolean, Double) -> Unit,
    onCursorTouch: () -> Unit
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
    val currentMove by rememberUpdatedState(onCursorMove)
    val currentTouch by rememberUpdatedState(onCursorTouch)
    val currentChart by rememberUpdatedState(chart)
    val currentA by rememberUpdatedState(cursorA)
    val currentB by rememberUpdatedState(cursorB)
    val currentActiveA by rememberUpdatedState(activeA)
    val averages = remember(chart, averageLine) { if (averageLine) chart.movingAverage() else emptyList() }
    val averageColor = MaterialTheme.colorScheme.tertiary
    val colorA = MaterialTheme.colorScheme.secondary
    val colorB = MaterialTheme.colorScheme.tertiary
    val onColorA = MaterialTheme.colorScheme.onSecondary
    val onColorB = MaterialTheme.colorScheme.onTertiary
    val density = LocalDensity.current
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val disallowIntercept = remember { RequestDisallowInterceptTouchEvent() }
    val gesture = remember(cursorMode) { CursorDragState() }
    // Real MotionEvents allow us to explicitly request no ancestor interception
    // for the active cursor gesture, including the compact dashboard scroll.
    val pointerModifier = when {
        !interactive -> Modifier
        cursorMode -> Modifier.pointerInteropFilter(requestDisallowInterceptTouchEvent = disallowIntercept) { event ->
            with(density) {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.sp.toPx() }
                        val left = (currentLabels.maxOf { paint.measureText(it) } + 8.dp.toPx()).coerceAtMost(canvasSize.width * 0.4f)
                        val right = canvasSize.width - 6.dp.toPx()
                        val width = right - left
                        if (width <= 0f) false else {
                            val displayed = currentChart
                            fun lineX(time: Long?): Float? = time?.takeIf { it in displayed.startTime..displayed.endTime }
                                ?.let { left + displayed.xFraction(it) * width }
                            val ax = lineX(currentA)
                            val bx = lineX(currentB)
                            fun onHandle(x: Float?, y: Float): Boolean = x?.let {
                                val handleX = it.coerceIn(12.dp.toPx(), (canvasSize.width-12.dp.toPx()).coerceAtLeast(12.dp.toPx()))
                                (Offset(event.x,event.y) - Offset(handleX, y)).getDistance() <= 13.dp.toPx()
                            } == true
                            val handleA = onHandle(ax, 22.dp.toPx())
                            val handleB = onHandle(bx, 44.dp.toPx())
                            val targetA = when {
                                handleA && handleB -> currentActiveA
                                handleA -> true
                                handleB -> false
                                else -> pickCursorA(event.x, ax, bx, currentActiveA, 24.dp.toPx())
                            }
                            gesture.begin(event.getPointerId(0), targetA, left, width, event.x)
                            disallowIntercept(true)
                            currentTouch()
                            if (handleA || handleB) {
                                val time = if (targetA) currentA else currentB
                                time?.let { currentMove(targetA, displayed.xFraction(it).toDouble()) }
                            } else currentMove(targetA,gesture.fraction(event.x))
                            true
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val index = event.findPointerIndex(gesture.pointerId)
                        if (index >= 0) {
                            val x = event.getX(index)
                            if (x != gesture.lastX) {
                                gesture.lastX = x
                                currentMove(gesture.targetA,gesture.fraction(x))
                            }
                        }
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                        val index = event.actionIndex
                        if (event.getPointerId(index) == gesture.pointerId) {
                            val x = event.getX(index)
                            if (x != gesture.lastX) currentMove(gesture.targetA,gesture.fraction(x))
                            gesture.end()
                            disallowIntercept(false)
                        }
                        true
                    }
                    MotionEvent.ACTION_CANCEL -> {
                        gesture.end()
                        disallowIntercept(false)
                        true
                    }
                    else -> true
                }
            }
        }
        else -> Modifier.pointerInput(cursorMode) {
            detectTransformGestures { centroid, pan, zoom, _ ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.sp.toPx() }
                val left = (currentLabels.maxOf { paint.measureText(it) } + 8.dp.toPx()).coerceAtMost(size.width * 0.4f)
                val right = size.width - 6.dp.toPx()
                val width = (right-left).coerceAtLeast(1f)
                val anchor = ((centroid.x-left)/width).coerceIn(0f,1f)
                if (zoom != 1f || kotlin.math.abs(pan.x) > 0.5f)
                    currentTransform(zoom.toDouble(),(-pan.x/width).toDouble(),anchor.toDouble())
            }
        }
    }

    Canvas(
        modifier = modifier.testTag("measurement_chart_canvas").onSizeChanged { canvasSize = it }.then(pointerModifier).semantics {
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
        lastValid?.let { point ->
            drawCircle(surface, radius = 5.dp.toPx(), center = point)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = point)
        }
        if (cursorMode) {
            // Draw the active cursor last so its handle remains visible if they overlap.
            listOf("A" to cursorA, "B" to cursorB).sortedBy { (label, _) -> (label == "A") == activeA }.forEach { (label, time) ->
                if (time != null && time in chart.startTime..chart.endTime) {
                    val sample = chart.samples.firstOrNull { it.timestamp == time && it.value?.isFinite() == true }
                    if (sample?.value != null) {
                        val x = left + chart.xFraction(time) * width
                        val y = bottom - chart.yFraction(sample.value) * height
                        val cursorColor = if (label == "A") colorA else colorB
                        val active = (label == "A") == activeA
                        drawLine(cursorColor, Offset(x, top), Offset(x, bottom), (if (active) 2.5.dp else 1.5.dp).toPx())
                        drawCircle(surface, 8.dp.toPx(), Offset(x, y))
                        drawCircle(cursorColor, (if (active) 6.dp else 5.dp).toPx(), Offset(x, y))
                        val handleX = x.coerceIn(12.dp.toPx(), (size.width-12.dp.toPx()).coerceAtLeast(12.dp.toPx()))
                        val handleY = top + (if (label == "A") 12.dp else 34.dp).toPx()
                        drawCircle(cursorColor, 11.dp.toPx(), Offset(handleX, handleY))
                        labelPaint.color = (if (label == "A") onColorA else onColorB).toArgb()
                        labelPaint.textAlign = Paint.Align.CENTER
                        native.drawText(label, handleX, handleY - (labelPaint.ascent() + labelPaint.descent()) / 2, labelPaint)
                    }
                }
            }
        }
    }
}

/** Fixed target and plot geometry for one Android touch stream. */
private class CursorDragState {
    var pointerId = -1
        private set
    var targetA = true
        private set
    private var left = 0f
    private var width = 1f
    var lastX = 0f

    fun begin(id: Int, a: Boolean, plotLeft: Float, plotWidth: Float, x: Float) {
        pointerId = id; targetA = a; left = plotLeft; width = plotWidth.coerceAtLeast(1f); lastX = x
    }
    fun fraction(x: Float): Double = ((x-left)/width).coerceIn(0f,1f).toDouble()
    fun end() { pointerId = -1 }
}
