package com.wadamski.ut61dconnect.ui.components

import android.graphics.Paint
import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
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
    maxSamples: Int = MeasurementChart.MAX_SAMPLES,
    automationStatus: String? = null,
    automationAlarm: Boolean = false
) {
    val chart = remember(readings, maxSamples) { MeasurementChart.from(readings, maxSamples) }
    val last = readings.firstOrNull()
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        color = colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val scrollable = needsScrollableChart(maxHeight.value - if (automationStatus.isNullOrBlank()) 0f else 24f, LocalDensity.current.fontScale)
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
                    ChartCanvas(chart, if (scrollable) Modifier.fillMaxWidth().height(180.dp)
                        else Modifier.fillMaxWidth().weight(1f))
                    Text(
                        if (archived) "Czas (HH:mm:ss) • zapisane ramki" else "Czas (HH:mm:ss) • ostatnie maks. $maxSamples ramek",
                        color = colorScheme.onSurfaceVariant,
                        fontSize = 10.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun ChartCanvas(chart: MeasurementChart, modifier: Modifier = Modifier) {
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
    Canvas(
        modifier = modifier.semantics {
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
        lastValid?.let { point ->
            drawCircle(surface, radius = 5.dp.toPx(), center = point)
            drawCircle(lineColor, radius = 3.5.dp.toPx(), center = point)
        }
    }
}
