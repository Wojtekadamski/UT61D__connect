package com.wadamski.ut61dconnect.model

/** A report covers one explicitly chosen compatible segment and identifies
 * the complete record. This bounds PDF size and never mixes quantities. */
data class MeasurementReport(
    val summary: SavedMeasurementSummary,
    val segmentIndex: Int,
    val segmentCount: Int,
    val original: List<Ut61dReading>,
    val key: MeasurementKey,
    val chart: MeasurementChart?,
    val statistics: VisibleStatistics?,
    val markers: List<SessionMarker>,
    val holdCount: Int,
    val nonNumericCount: Int,
    val delta: Double?,
    val endpointRate: Double?
) {
    companion object {
        fun from(record: SavedMeasurement, segmentIndex: Int): MeasurementReport {
            val segments = record.segments()
            val segment = segments.getOrNull(segmentIndex) ?: error("Nie znaleziono segmentu.")
            val key = MeasurementKey.from(segment.last())
            val normalized = segment.map { row ->
                val r = row.normalizedTo(key.unit)
                if (r.isHold) r.copy(value = null) else r
            }
            val chart = MeasurementChart.from(normalized.asReversed(),maxSamples = normalized.size)
            val actual = normalized.filter { it.value?.isFinite() == true }.sortedBy { it.timestamp }
            val first = actual.firstOrNull()
            val last = actual.lastOrNull()
            val delta = if (actual.size >= 2 && first?.value != null && last?.value != null)
                (last.value-first.value).takeIf { it.isFinite() } else null
            val elapsed = if (first != null && last != null) last.timestamp-first.timestamp else 0L
            val rate = if (delta != null && elapsed > 0) (delta/(elapsed/1000.0)).takeIf { it.isFinite() } else null
            val times = segment.map { it.timestamp }.toHashSet()
            return MeasurementReport(record.summary,segmentIndex,segments.size,segment,key,chart,
                VisibleStatistics.from(normalized),record.summary.details.markers.filter { it.timestamp in times },
                segment.count { it.isHold },segment.count { !it.isHold && it.value?.isFinite() != true },
                delta,rate)
        }
    }
}
