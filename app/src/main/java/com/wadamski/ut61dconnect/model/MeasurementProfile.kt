package com.wadamski.ut61dconnect.model

data class MeasurementProfile(
    val id: String,
    val name: String,
    val alarm: AlarmRule?,
    val recorder: RecorderConfig,
    val stability: StabilityConfig? = null
) {
    init { require(name.trim().length in 1..60) { "Nazwa profilu: 1–60 znaków." } }
}

data class StabilityConfig(val key: MeasurementKey, val seconds: Int, val tolerance: Double) {
    init {
        require(seconds in 3..60) { "Okno: 3–60 s." }
        require(tolerance.isFinite() && tolerance >= 0.0) { "Podaj nieujemną tolerancję." }
    }
}

enum class StabilityStatus(val label: String) {
    WAITING("Oczekiwanie na pełne okno"), MODE_MISMATCH("Inny rodzaj pomiaru"),
    INVALID("Brak ciągłych ważnych próbek"), STABLE("Stabilny"), UNSTABLE("Niestabilny")
}

data class StabilityResult(val status: StabilityStatus, val count: Int = 0, val spread: Double? = null)

/** Test the last full time window, using only real, compatible, valid readings. */
fun StabilityConfig.evaluate(history: List<Ut61dReading>): StabilityResult {
    val latest = history.firstOrNull() ?: return StabilityResult(StabilityStatus.WAITING)
    if (!key.compatibleWith(MeasurementKey.from(latest))) return StabilityResult(StabilityStatus.MODE_MISMATCH)
    if (latest.isHold || latest.valueIn(key.unit) == null) return StabilityResult(StabilityStatus.INVALID)
    val cutoff = latest.timestamp - seconds * 1000L
    val values = ArrayList<Double>()
    var previous = latest.timestamp
    var reachedBoundary = false
    for (sample in history) {
        if (!key.compatibleWith(MeasurementKey.from(sample))) break
        if (sample.timestamp > previous || previous - sample.timestamp > 5000) return StabilityResult(StabilityStatus.INVALID, values.size)
        val value = sample.valueIn(key.unit)
        if (sample.isHold || value == null) return StabilityResult(StabilityStatus.INVALID, values.size)
        values.add(value)
        previous = sample.timestamp
        if (sample.timestamp <= cutoff) {
            reachedBoundary = true
            break
        }
    }
    if (!reachedBoundary || values.size < 3) return StabilityResult(StabilityStatus.WAITING, values.size)
    val spread = values.max() - values.min()
    return StabilityResult(
        if (MeasurementUnits.strictlyAbove(spread, tolerance)) StabilityStatus.UNSTABLE else StabilityStatus.STABLE,
        values.size, spread
    )
}
