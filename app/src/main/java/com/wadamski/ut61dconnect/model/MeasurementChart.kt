package com.wadamski.ut61dconnect.model

import kotlin.math.abs

/** Time-ordered snapshot of the current measurement series. Null samples
 * represent OL/invalid readings, and intentionally break the plotted line.
 */
data class MeasurementChart(
    val samples: List<Ut61dReading>,
    val unit: String,
    val startTime: Long,
    val endTime: Long,
    val lowerBound: Double,
    val upperBound: Double
) {
    val validCount: Int get() = samples.count { it.value?.isFinite() == true }

    fun xFraction(timestamp: Long): Float =
        ((timestamp - startTime).toDouble() / (endTime - startTime)).coerceIn(0.0, 1.0).toFloat()

    fun yFraction(value: Double): Float =
        ((value - lowerBound) / (upperBound - lowerBound)).coerceIn(0.0, 1.0).toFloat()

    companion object {
        const val MAX_SAMPLES = 100
        const val MAX_LIVE_SAMPLES = 3600

        fun from(history: List<Ut61dReading>, maxSamples: Int = MAX_SAMPLES): MeasurementChart? {
            require(maxSamples > 0)
            // Most recent first. Normalize compatible ranges to the latest unit,
            // without modifying the original history or crossing a real function change.
            val latest = history.firstOrNull() ?: return null
            val samples = history.take(maxSamples).takeWhile {
                it.compatibleWith(latest)
            }.map { it.normalizedTo(latest.unit) }.sortedBy { it.timestamp }
            val values = samples.mapNotNull { it.value?.takeIf(Double::isFinite) }
            if (values.isEmpty()) return null

            val minimum = values.min()
            val maximum = values.max()
            val padding = if (minimum == maximum) (if (minimum == 0.0) 0.001 else maxOf(abs(minimum) * 0.05, 1e-12))
                else (maximum - minimum) * 0.08
            val first = samples.first().timestamp
            val last = samples.last().timestamp
            // A single sample (or several samples at the same instant) still
            // receives a one-second axis with its point in the center.
            val start = if (first == last) first - 500L else first
            val end = if (first == last) last + 500L else last

            return MeasurementChart(samples, latest.unit, start, end, minimum - padding, maximum + padding)
        }
    }
}
