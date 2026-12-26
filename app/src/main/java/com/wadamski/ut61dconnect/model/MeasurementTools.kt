package com.wadamski.ut61dconnect.model

data class MeasurementKey(val mode: Int?, val unit: String, val ac: Boolean, val dc: Boolean, val relative: Boolean = false) {
    val label: String get() = listOf(unit, if (ac) "AC" else if (dc) "DC" else "", if (relative) "REL" else "").filter { it.isNotBlank() }.joinToString(" ")
    fun compatibleWith(other: MeasurementKey): Boolean =
        ac == other.ac && dc == other.dc && relative == other.relative &&
            MeasurementUnits.family(mode) == MeasurementUnits.family(other.mode) &&
            (if (mode == null || other.mode == null) unit == other.unit else MeasurementUnits.compatible(unit, other.unit))
    companion object {
        fun from(reading: Ut61dReading) = MeasurementKey(reading.measurementMode, reading.unit, reading.isAc, reading.isDc, reading.isRel)
    }
}

data class AlarmRule(
    val key: MeasurementKey,
    val lower: Double?,
    val upper: Double?,
    val sound: Boolean,
    val vibration: Boolean
) {
    init {
        require(lower != null || upper != null) { "Podaj co najmniej jeden próg." }
        require(lower?.isFinite() != false && upper?.isFinite() != false)
        require(lower == null || upper == null || lower < upper) { "Dolny próg musi być mniejszy od górnego." }
    }

    fun evaluate(reading: Ut61dReading?): AlarmStatus {
        if (reading == null || reading.isHold) return AlarmStatus.WAITING
        if (!key.compatibleWith(MeasurementKey.from(reading))) return AlarmStatus.MODE_MISMATCH
        val value = reading.valueIn(key.unit) ?: return AlarmStatus.WAITING
        return when {
            lower != null && MeasurementUnits.strictlyBelow(value, lower) -> AlarmStatus.BELOW
            upper != null && MeasurementUnits.strictlyAbove(value, upper) -> AlarmStatus.ABOVE
            else -> AlarmStatus.NORMAL
        }
    }
}

enum class AlarmStatus(val label: String, val outside: Boolean = false) {
    OFF("Wyłączony"), WAITING("Brak aktualnego pomiaru"), MODE_MISMATCH("Inny rodzaj pomiaru"),
    NORMAL("W zakresie"), BELOW("Poniżej progu", true), ABOVE("Powyżej progu", true)
}

/** Notification fires on entering a different out-of-band state, not every frame. */
fun shouldSignal(previous: AlarmStatus, next: AlarmStatus): Boolean = next.outside && previous != next

data class RecorderConfig(val durationSeconds: Int, val intervalSeconds: Int) {
    init {
        require(durationSeconds in 10..14_400) { "Czas od 10 s do 4 h." }
        require(intervalSeconds in 1..60 && intervalSeconds <= durationSeconds) { "Nieprawidłowy interwał." }
    }
}

/** All timestamps used for scheduling are monotonic. The saved readings retain their real timestamps. */
class TimedRecording(
    val config: RecorderConfig,
    val startedAtMs: Long,
    private val maxSamples: Int = 20_000
) {
    private val samples = ArrayList<Ut61dReading>()
    private var nextDueMs: Long? = null
    val count: Int get() = samples.size
    val full: Boolean get() = count >= maxSamples
    fun remainingSeconds(nowMs: Long): Int =
        ((startedAtMs + config.durationSeconds * 1000L - nowMs).coerceAtLeast(0L) + 999L).div(1000L).toInt()
    fun expired(nowMs: Long): Boolean = nowMs >= startedAtMs + config.durationSeconds * 1000L
    fun accept(reading: Ut61dReading, nowMs: Long): Boolean {
        if (expired(nowMs) || full || nowMs < startedAtMs) return false
        val due = nextDueMs ?: nowMs
        if (nowMs < due) return false
        samples.add(reading)
        val interval = config.intervalSeconds * 1000L
        // Advance the scheduled slot without backfilling missed readings or drifting on jitter.
        nextDueMs = due + ((nowMs - due) / interval + 1L) * interval
        return true
    }
    fun snapshot(): List<Ut61dReading> = samples.toList()
}

enum class RecorderPhase { IDLE, ACTIVE, WAITING_SAVE, SAVING, SAVED, ERROR, EMPTY }

data class RecorderStatus(
    val phase: RecorderPhase = RecorderPhase.IDLE,
    val config: RecorderConfig = RecorderConfig(600, 1),
    val remainingSeconds: Int = 0,
    val count: Int = 0,
    val reason: String = ""
) {
    val active: Boolean get() = phase == RecorderPhase.ACTIVE
    val pending: Boolean get() = phase in setOf(RecorderPhase.WAITING_SAVE, RecorderPhase.SAVING, RecorderPhase.ERROR)
}
