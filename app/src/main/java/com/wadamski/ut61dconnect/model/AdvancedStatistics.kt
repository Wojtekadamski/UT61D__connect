package com.wadamski.ut61dconnect.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sqrt

/** Descriptive statistics of received frames, not a reconstruction of the meter's ADC samples. */
data class HistogramBin(val lower: Double, val upper: Double, val count: Int)

data class MeasurementTrend(
    val slopePerSecond: Double,
    val count: Int,
    val durationMs: Long
)

data class AdvancedStatistics(
    val totalCount: Int,
    val heldCount: Int,
    val invalidCount: Int,
    val incompatibleCount: Int,
    val gapCount: Int,
    val durationMs: Long,
    val basic: VisibleStatistics?,
    val p05: Double?,
    val p25: Double?,
    val median: Double?,
    val p75: Double?,
    val p95: Double?,
    val histogram: List<HistogramBin>,
    val trend: MeasurementTrend?
) {
    companion object {
        const val GAP_MS = 5000L
        private const val MAX_BINS = 12

        /**
         * Input may be unsorted; normalize to the chart's unit and never mutate readings.
         * Statistics use all valid compatible numeric frames except HOLD. For a meaningful
         * slope, use only the last uninterrupted valid run (no gap interpolation).
         */
        fun analyze(samples: List<Ut61dReading>, unit: String): AdvancedStatistics {
            val ordered = samples.sortedBy { it.timestamp }
            val key = ordered.lastOrNull()?.let { MeasurementKey.from(it).copy(unit = unit) }
            val valid = ArrayList<Ut61dReading>()
            var held = 0
            var invalid = 0
            var incompatible = 0
            var gaps = 0
            var previous: Long? = null
            var run = ArrayList<Ut61dReading>()
            var lastValidRun: List<Ut61dReading> = emptyList()
            for (sample in ordered) {
                val gap = previous?.let { sample.timestamp - it >= GAP_MS } == true
                if (gap) {
                    gaps++
                    if (run.isNotEmpty()) lastValidRun = run
                    run = ArrayList()
                }
                previous = sample.timestamp
                val number = when {
                    key == null || !key.compatibleWith(MeasurementKey.from(sample)) -> { incompatible++; null }
                    sample.isHold -> { held++; null }
                    else -> sample.valueIn(unit).also { if (it == null) invalid++ }
                }
                if (number == null) {
                    if (run.isNotEmpty()) lastValidRun = run
                    run = ArrayList()
                } else {
                    val normalized = sample.normalizedTo(unit)
                    valid.add(normalized)
                    run.add(normalized)
                }
            }
            if (run.isNotEmpty()) lastValidRun = run
            val values = valid.map { it.value!! }.sorted()
            val duration = if (ordered.size < 2) 0L else ordered.last().timestamp - ordered.first().timestamp
            return AdvancedStatistics(
                samples.size, held, invalid, incompatible, gaps, duration,
                VisibleStatistics.from(valid),
                percentile(values, 0.05), percentile(values, 0.25), percentile(values, 0.5),
                percentile(values, 0.75), percentile(values, 0.95),
                histogram(values), trend(lastValidRun)
            )
        }

        /** Linear interpolation at rank (n−1)*p (type 7), not invented frames for the trend. */
        private fun percentile(sorted: List<Double>, p: Double): Double? {
            if (sorted.isEmpty()) return null
            val rank = (sorted.size - 1) * p
            val left = floor(rank).toInt()
            val right = ceil(rank).toInt()
            val fraction = rank - left
            return interpolate(sorted[left], sorted[right], fraction)
        }

        private fun interpolate(a: Double, b: Double, f: Double): Double =
            if (a == b) a else a * (1.0 - f) + b * f

        /** At most 12 equal-width bins. All bins are [lower, upper), except the final one
         * whose upper bound is included. Identical readings make one constant-value bin. */
        private fun histogram(sorted: List<Double>): List<HistogramBin> {
            if (sorted.isEmpty()) return emptyList()
            val min = sorted.first()
            val max = sorted.last()
            if (min == max) return listOf(HistogramBin(min, max, sorted.size))
            val n = ceil(sqrt(sorted.size.toDouble())).toInt().coerceIn(2, MAX_BINS)
            val bounds = ((0..n).map { interpolate(min, max, it.toDouble() / n) } + listOf(min, max)).distinct().sorted()
            val counts = IntArray(bounds.size - 1)
            // Walk once along the sorted values. Exact bin boundaries start the next bin.
            var index = 0
            for (v in sorted) {
                while (index < counts.lastIndex && v >= bounds[index + 1]) index++
                counts[index]++
            }
            return counts.indices.map { HistogramBin(bounds[it], bounds[it + 1], counts[it]) }
        }

        private fun trend(run: List<Ut61dReading>): MeasurementTrend? {
            if (run.size < 2) return null
            val start = run.first().timestamp
            val duration = run.last().timestamp - start
            if (duration <= 0L) return null
            // Online centered covariance avoids epoch-time cancellation and handles unequal
            // intervals/duplicate timestamps without assuming a fixed sampling frequency.
            var count = 0
            var meanTime = 0.0
            var meanValue = 0.0
            var timeSquares = 0.0
            var covariance = 0.0
            for (sample in run) {
                val t = (sample.timestamp - start) / 1000.0
                val y = sample.value!!
                count++
                val dt = t - meanTime
                meanTime += dt / count
                val dy = y - meanValue
                meanValue += dy / count
                timeSquares += dt * (t - meanTime)
                covariance += dt * (y - meanValue)
            }
            if (timeSquares <= 0.0) return null
            val slope = (covariance / timeSquares).takeIf(Double::isFinite) ?: return null
            return MeasurementTrend(slope, count, duration)
        }
    }
}
