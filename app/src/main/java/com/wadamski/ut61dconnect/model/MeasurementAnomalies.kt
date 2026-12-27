package com.wadamski.ut61dconnect.model

import kotlin.math.abs

enum class AnomalyKind { SPIKE, GAP, NON_NUMERIC }

data class AnomalyEvent(
    val kind: AnomalyKind,
    val timestamp: Long,
    val endTimestamp: Long = timestamp,
    val value: Double? = null,
    val unit: String = "",
    val reference: Double? = null,
    val displayed: String = ""
) {
    val durationMillis: Long get() = (endTimestamp - timestamp).coerceAtLeast(0L)
}

data class AnomalyReport(
    val events: List<AnomalyEvent>,
    val samplesAnalyzed: Int,
    val samplesOmitted: Int,
    val spikeCount: Int,
    val gapCount: Int,
    val nonNumericCount: Int,
    val gapMillis: Long
) {
    val totalCount: Int get() = spikeCount + gapCount + nonNumericCount
}

/**
 * Read-only analysis of a finite snapshot. A candidate spike must depart from
 * a robust local baseline AND return on the next compatible numeric sample.
 * The local baseline must have at least four neighboring measurements, two on
 * each side; abrupt sustained changes and function/range changes are not
 * classified as isolated spikes. No data are filtered from the archive.
 */
object MeasurementAnomalies {
    const val MAX_SAMPLES = 20_000
    const val MAX_EVENTS = 200
    private const val NEIGHBORS = 4

    fun from(samples: List<Ut61dReading>, gapMillis: Long = 5000L): AnomalyReport {
        require(gapMillis > 0L)
        val sorted = samples.sortedBy { it.timestamp }.takeLast(MAX_SAMPLES)
        val events = ArrayDeque<AnomalyEvent>()
        var spikes = 0
        var gaps = 0
        var nonNumeric = 0
        fun record(event: AnomalyEvent) {
            when (event.kind) {
                AnomalyKind.SPIKE -> spikes++
                AnomalyKind.GAP -> gaps++
                AnomalyKind.NON_NUMERIC -> nonNumeric++
            }
            if (events.size >= MAX_EVENTS) events.removeFirst()
            events.addLast(event)
        }
        fun isNcv(reading: Ut61dReading): Boolean =
            reading.measurementMode == 0x14 || reading.unit.equals("NCV", ignoreCase = true)
        fun isComparable(reading: Ut61dReading): Boolean =
            !isNcv(reading) && !reading.isHold && !reading.isMin && !reading.isMax
        fun numericFor(reading: Ut61dReading, reference: Ut61dReading): Double? =
            if (isComparable(reading) &&
                MeasurementKey.from(reading).compatibleWith(MeasurementKey.from(reference)))
                reading.valueIn(reference.unit) else null
        fun median(values: List<Double>): Double {
            val ordered = values.sorted()
            val middle = ordered.size / 2
            return if (ordered.size % 2 == 0) ordered[middle - 1] / 2.0 + ordered[middle] / 2.0
                else ordered[middle]
        }
        for (index in sorted.indices) {
            val sample = sorted[index]
            val previous = sorted.getOrNull(index - 1)
            if (previous != null && sample.timestamp - previous.timestamp >= gapMillis) {
                record(AnomalyEvent(AnomalyKind.GAP, previous.timestamp, sample.timestamp))
            }
            val value = sample.value?.takeIf(Double::isFinite)
            if (value == null) {
                // NCV legitimately reports qualitative states, not numbers.
                if (!isNcv(sample)) record(AnomalyEvent(AnomalyKind.NON_NUMERIC, sample.timestamp,
                    unit = sample.unit, displayed = sample.formattedValue))
                continue
            }
            if (!isComparable(sample)) continue

            // Examine contiguous compatible samples only, without looking
            // across a communication gap, OL, hardware HOLD or MAX/MIN state.
            fun neighbors(direction: Int): List<Double> {
                val values = ArrayList<Double>(NEIGHBORS)
                var lastTime = sample.timestamp
                for (offset in 1..NEIGHBORS) {
                    val candidate = sorted.getOrNull(index + offset * direction) ?: break
                    val distance = abs(candidate.timestamp - lastTime)
                    if (distance == 0L || distance >= gapMillis) break
                    val converted = numericFor(candidate, sample) ?: break
                    values.add(converted)
                    lastTime = candidate.timestamp
                }
                return values
            }
            val before = neighbors(-1)
            val after = neighbors(1)
            if (before.size < 2 || after.size < 2) continue
            val surroundings = before + after
            val baseline = median(surroundings)
            val mad = median(surroundings.map { abs(it - baseline) })
            // Six robust standard deviations, with a 1% relative and floating
            // point floor to avoid flagging tiny jitter in a stable signal.
            val threshold = maxOf(6.0 * 1.4826 * mad, abs(baseline) * 0.01,
                16.0 * Math.ulp(baseline))
            if (!threshold.isFinite()) continue
            val delta = value - baseline
            val left = value - before.first()
            val right = value - after.first()
            if (delta.isFinite() && left.isFinite() && right.isFinite() &&
                abs(delta) > threshold && abs(left) > threshold && abs(right) > threshold &&
                (left > 0.0) == (right > 0.0) &&
                abs(before.first() - after.first()) <= threshold) {
                record(AnomalyEvent(AnomalyKind.SPIKE, sample.timestamp,
                    value = value, unit = sample.unit, reference = baseline, displayed = sample.formattedValue))
            }
        }
        return AnomalyReport(events.toList().asReversed(), sorted.size,
            samples.size - sorted.size, spikes, gaps, nonNumeric, gapMillis)
    }
}
