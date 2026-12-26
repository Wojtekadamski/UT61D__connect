package com.wadamski.ut61dconnect.model

enum class RecordKind { SNAPSHOT, SERIES, AUTO_SERIES }

data class SavedMeasurementSummary(
    val id: String,
    val kind: RecordKind,
    val savedAt: Long,
    val count: Int,
    val units: List<String>,
    val firstTime: Long,
    val lastTime: Long,
    val lastValue: String,
    val details: SessionDetails = SessionDetails(),
    val photoRevision: Long? = null,
    val recovered: Boolean = false
) {
    val title: String get() = when (kind) {
        RecordKind.SNAPSHOT -> "Snapshot"
        RecordKind.SERIES -> "Seria pomiarów"
        RecordKind.AUTO_SERIES -> if (recovered) "Odzyskana rejestracja" else "Rejestracja automatyczna"
    }
}

data class SessionMarker(val timestamp: Long, val label: String)

data class SessionDetails(
    val project: String = "",
    val name: String = "",
    val notes: String = "",
    val markers: List<SessionMarker> = emptyList()
) {
    fun validated(firstTime: Long, lastTime: Long): SessionDetails {
        require(project.length <= 100 && name.length <= 100 && notes.length <= 4000)
        require(markers.size <= 100)
        require(markers.all { it.timestamp in firstTime..lastTime && it.label.isNotBlank() && it.label.length <= 100 })
        return copy(project = project.trim(), name = name.trim(), notes = notes.trim(),
            markers = markers.map { it.copy(label = it.label.trim()) }.sortedBy { it.timestamp })
    }
}

data class SavedMeasurement(val summary: SavedMeasurementSummary, val readings: List<Ut61dReading>) {
    /** Consecutive runs of compatible values; do not combine unlike dimensions. */
    fun segments(): List<List<Ut61dReading>> {
        val segments = mutableListOf<MutableList<Ut61dReading>>()
        for (reading in readings) {
            val previous = segments.lastOrNull()?.lastOrNull()
            if (previous == null || !previous.compatibleWith(reading)) segments.add(mutableListOf())
            segments.last().add(reading)
        }
        return segments
    }
}

fun Ut61dReading.compatibleWith(other: Ut61dReading) =
    MeasurementKey.from(this).compatibleWith(MeasurementKey.from(other))

/** UT61+ manual: <50 Ω good, >=70 Ω open; intermediate zone is uncertain. */
enum class ContinuityStatus { CLOSED, OPEN, UNCERTAIN }
fun Ut61dReading.continuityStatus(): ContinuityStatus? {
    if (measurementMode != 0x07 || unit != "Ω") return null
    val r = value
    return when {
        r == null && formattedValue.contains("O", true) && formattedValue.contains("L", true) -> ContinuityStatus.OPEN
        r == null || !r.isFinite() || r < 0 -> ContinuityStatus.UNCERTAIN
        r < 50.0 -> ContinuityStatus.CLOSED
        r >= 70.0 -> ContinuityStatus.OPEN
        else -> ContinuityStatus.UNCERTAIN
    }
}
