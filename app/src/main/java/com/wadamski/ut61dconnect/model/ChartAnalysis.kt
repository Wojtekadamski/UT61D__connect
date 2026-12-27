package com.wadamski.ut61dconnect.model

import kotlin.math.abs
import kotlin.math.roundToLong
import kotlin.math.sqrt

/** Absolute time viewport: new samples do not move a manually explored window. */
data class ChartWindow(val start: Long, val end: Long) {
    init { require(end > start) }
    val duration: Long get() = end - start

    fun clamp(bounds: ChartWindow): ChartWindow {
        val width = duration.coerceAtMost(bounds.duration)
        val left = start.coerceIn(bounds.start, bounds.end - width)
        return ChartWindow(left, left + width)
    }

    fun latest(durationMs: Long?): ChartWindow {
        val width = (durationMs ?: duration).coerceIn(1L, duration)
        return ChartWindow(end - width, end)
    }

    fun zoom(factor: Double, anchorFraction: Double, bounds: ChartWindow): ChartWindow {
        if (!factor.isFinite() || factor <= 0.0) return clamp(bounds)
        val anchor = anchorFraction.coerceIn(0.0, 1.0)
        val current = clamp(bounds)
        val width = (current.duration / factor).roundToLong().coerceIn(minOf(1000L, bounds.duration), bounds.duration)
        val start = current.start + ((current.duration - width) * anchor).roundToLong()
        return ChartWindow(start, start + width).clamp(bounds)
    }

    fun pan(fraction: Double, bounds: ChartWindow): ChartWindow {
        if (!fraction.isFinite()) return clamp(bounds)
        val current = clamp(bounds)
        val delta = (current.duration * fraction.coerceIn(-100.0, 100.0)).roundToLong()
        return ChartWindow(current.start + delta, current.end + delta).clamp(bounds)
    }

    fun canZoomIn(bounds: ChartWindow): Boolean = clamp(bounds).duration > minOf(1000L,bounds.duration)
    fun canZoomOut(bounds: ChartWindow): Boolean = clamp(bounds).duration < bounds.duration
    fun canPanLeft(bounds: ChartWindow): Boolean = clamp(bounds).start > bounds.start
    fun canPanRight(bounds: ChartWindow): Boolean = clamp(bounds).end < bounds.end

    fun timeAt(fraction: Double): Long = start + (duration * fraction.coerceIn(0.0, 1.0)).roundToLong()
}

val MeasurementChart.fullWindow: ChartWindow get() = ChartWindow(startTime, endTime)

/** Keep the requested axis even in a gap; don't invent boundary samples. */
fun MeasurementChart.windowed(window: ChartWindow): MeasurementChart {
    val selected = window.clamp(fullWindow)
    val visible = samples.filter { it.timestamp in selected.start..selected.end }
    val values = visible.mapNotNull { it.value?.takeIf(Double::isFinite) }
    if (values.isEmpty()) return copy(samples = visible, startTime = selected.start, endTime = selected.end)
    val min = values.min()
    val max = values.max()
    val pad = if (min == max) (if (min == 0.0) 0.001 else maxOf(abs(min) * 0.05, 1e-12)) else (max - min) * 0.08
    return copy(samples = visible, startTime = selected.start, endTime = selected.end, lowerBound = min - pad, upperBound = max + pad)
}

data class VisibleStatistics(val count: Int, val min: Double, val max: Double, val average: Double, val stdDev: Double) {
    companion object {
        fun from(samples: List<Ut61dReading>): VisibleStatistics? {
            var count = 0
            var mean = 0.0
            var m2 = 0.0
            var min = Double.POSITIVE_INFINITY
            var max = Double.NEGATIVE_INFINITY
            for (sample in samples) {
                val value = sample.value?.takeIf(Double::isFinite) ?: continue
                count++
                val delta = value - mean
                mean += delta / count
                m2 += delta * (value - mean)
                min = minOf(min, value)
                max = maxOf(max, value)
            }
            return if (count == 0) null else VisibleStatistics(count, min, max, mean, sqrt((m2 / count).coerceAtLeast(0.0)))
        }
    }
}

/** Choose a nearby genuine frame using buttons as an alternative to touch.
 * Distinct timestamps avoid pretending two points at exactly the same timestamp are different times. */
fun MeasurementChart.cursorStep(current: Long?, direction: Int): Ut61dReading? {
    require(direction == -1 || direction == 1)
    val points = samples.filter { it.value?.isFinite() == true }.sortedBy { it.timestamp }.distinctBy { it.timestamp }
    if (points.isEmpty()) return null
    if (current == null) return if (direction > 0) points.first() else points.last()
    val exact = points.indexOfFirst { it.timestamp == current }
    if (exact < 0) return points.minByOrNull { abs(it.timestamp-current) }
    return points[(exact+direction).coerceIn(0,points.lastIndex)]
}

/** Snap to a genuine numeric frame; no interpolation between data points. */
fun MeasurementChart.nearestNumeric(time: Long): Ut61dReading? =
    samples.filter { it.value?.isFinite() == true }.minByOrNull { abs(it.timestamp - time) }

fun MeasurementChart.movingAverage(window: Int = 10): List<Double?> {
    require(window > 0)
    val recent = ArrayDeque<Double>()
    var sum = 0.0
    var previous: Long? = null
    return samples.map { sample ->
        val value = sample.value?.takeIf(Double::isFinite)
        if (value == null || previous?.let { sample.timestamp - it > 5000 } == true) {
            recent.clear()
            sum = 0.0
        }
        if (value == null) {
            previous = null
            null
        } else {
            recent.addLast(value)
            sum += value
            if (recent.size > window) sum -= recent.removeFirst()
            previous = sample.timestamp
            sum / recent.size
        }
    }
}

/** Select the nearest visible cursor line within the touch target, or keep the active cursor.
 * Equal distances (including overlapped cursors) preserve the user’s selection. */
fun pickCursorA(x: Float, a: Float?, b: Float?, activeA: Boolean, radius: Float): Boolean {
    val da = a?.let { abs(x-it) } ?: Float.POSITIVE_INFINITY
    val db = b?.let { abs(x-it) } ?: Float.POSITIVE_INFINITY
    return when {
        minOf(da,db) > radius -> activeA
        da < db -> true
        db < da -> false
        else -> activeA
    }
}
