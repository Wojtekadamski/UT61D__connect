package com.wadamski.ut61dconnect.model

import kotlin.math.abs

/** Two independent runs, aligned by elapsed time from each selected segment's start.
 * Actual samples only, no interpolation or claim of simultaneous measurements.
 */
data class ComparisonSeries(val samples: List<Ut61dReading>, val stats: VisibleStatistics, val durationMs: Long)

data class SessionComparison(
    val a: ComparisonSeries,
    val b: ComparisonSeries,
    val key: MeasurementKey,
    val durationMs: Long,
    val lowerBound: Double,
    val upperBound: Double
) {
    companion object {
        fun create(a: List<Ut61dReading>, b: List<Ut61dReading>): SessionComparison {
            require(a.size >= 2 && b.size >= 2) { "Każdy segment musi zawierać co najmniej dwie ramki." }
            val key = MeasurementKey.from(a.last())
            require((a + b).all { key.compatibleWith(MeasurementKey.from(it)) }) {
                "Różne funkcje, AC/DC lub REL: porównanie niemożliwe."
            }
            fun series(raw: List<Ut61dReading>): ComparisonSeries {
                val ordered = raw.sortedBy { it.timestamp }
                val start = ordered.first().timestamp
                val samples = ordered.map { sample ->
                    val normalized = sample.normalizedTo(key.unit)
                    normalized.copy(timestamp = sample.timestamp - start, value = if (sample.isHold) null else normalized.value)
                }
                val stats = VisibleStatistics.from(samples) ?: throw IllegalArgumentException("Segment nie zawiera ważnych odczytów liczbowych (bez HOLD).")
                return ComparisonSeries(samples,stats,samples.last().timestamp)
            }
            val first = series(a)
            val second = series(b)
            val min = minOf(first.stats.min,second.stats.min)
            val max = maxOf(first.stats.max,second.stats.max)
            val pad = if (min == max) maxOf(abs(min) * 0.05, 0.001) else (max-min)*0.08
            require((min-pad).isFinite() && (max+pad).isFinite() && max+pad > min-pad) { "Nieprawidłowy zakres wartości." }
            return SessionComparison(first, second, key, maxOf(1000L, first.durationMs, second.durationMs),min-pad,max+pad)
        }
    }
}
