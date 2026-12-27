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
    val vibration: Boolean,
    val hysteresis: Double = 0.0,
    val dwellSeconds: Int = 0,
    val triggerRecording: RecorderConfig? = null,
    val stopRecordingOnReturn: Boolean = false,
    val preTriggerSeconds: Int = 0
) {
    init {
        require(lower != null || upper != null) { "Podaj co najmniej jeden próg." }
        require(lower?.isFinite() != false && upper?.isFinite() != false)
        require(lower == null || upper == null || lower < upper) { "Dolny próg musi być mniejszy od górnego." }
        require(hysteresis.isFinite() && hysteresis >= 0.0) { "Histereza musi być nieujemna." }
        require(lower == null || upper == null || hysteresis <= (upper - lower) / 2.0) { "Histereza nie może przekraczać połowy zakresu." }
        require(dwellSeconds in 0..300) { "Opóźnienie od 0 do 300 s." }
        require(!stopRecordingOnReturn || triggerRecording != null) { "Włącz wyzwalaną rejestrację." }
        require(preTriggerSeconds in 0..PreTriggerBuffer.MAX_SECONDS && (preTriggerSeconds == 0 || triggerRecording != null)) { "Bufor przed alarmem: 0–300 s, wymaga wyzwalanej rejestracji." }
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
    PENDING_BELOW("Potwierdzanie dolnego progu"), PENDING_ABOVE("Potwierdzanie górnego progu"),
    NORMAL("W zakresie"), BELOW("Poniżej progu", true), ABOVE("Powyżej progu", true)
}

/** Notification fires on entering a different out-of-band state, not every frame. */
fun shouldSignal(previous: AlarmStatus, next: AlarmStatus): Boolean = next.outside && previous != next

/** Requires actual consecutive valid frames and a monotonic dwell period. Missing
 * data and mode changes cannot satisfy the dwell timer or indicate safe readings.
 */
class AlarmTracker(private val rule: AlarmRule, private val maxGapMs: Long = 5000) {
    private var confirmed = AlarmStatus.WAITING
    private var pending: AlarmStatus? = null
    private var pendingSince = 0L
    private var lastObservedMs: Long? = null

    fun reset() {
        confirmed = AlarmStatus.WAITING
        pending = null
        lastObservedMs = null
    }

    fun observe(reading: Ut61dReading?, nowMs: Long): AlarmStatus {
        val raw = rule.evaluate(reading)
        if (raw == AlarmStatus.WAITING || raw == AlarmStatus.MODE_MISMATCH) {
            reset()
            return raw
        }
        if (lastObservedMs?.let { nowMs - it > maxGapMs || nowMs < it } == true) reset()
        lastObservedMs = nowMs
        val value = reading?.valueIn(rule.key.unit) ?: return AlarmStatus.WAITING

        // Once confirmed, keep the same alarm until the value crosses its
        // hysteresis release boundary. Opposite excursions must be confirmed anew.
        if (confirmed == AlarmStatus.ABOVE && raw != AlarmStatus.BELOW &&
            rule.upper?.let { MeasurementUnits.strictlyAbove(value, it - rule.hysteresis) } == true
        ) return confirmed
        if (confirmed == AlarmStatus.BELOW && raw != AlarmStatus.ABOVE &&
            rule.lower?.let { MeasurementUnits.strictlyBelow(value, it + rule.hysteresis) } == true
        ) return confirmed

        if (!raw.outside) {
            pending = null
            confirmed = AlarmStatus.NORMAL
            return confirmed
        }
        if (confirmed == raw) return confirmed
        if (pending != raw) {
            pending = raw
            pendingSince = nowMs
        }
        if (nowMs - pendingSince >= 1000L * rule.dwellSeconds) {
            confirmed = raw
            pending = null
            return confirmed
        }
        confirmed = AlarmStatus.WAITING
        return if (raw == AlarmStatus.BELOW) AlarmStatus.PENDING_BELOW else AlarmStatus.PENDING_ABOVE
    }
}

data class AlarmEvent(
    val timestamp: Long,
    val status: AlarmStatus,
    val value: Double,
    val unit: String,
    val startedRecording: Boolean = false
)

data class RecorderConfig(val durationSeconds: Int, val intervalSeconds: Int) {
    val everyFrame: Boolean get() = intervalSeconds == 0
    val intervalLabel: String get() = if (everyFrame) "każda ramka" else "co $intervalSeconds s"
    init {
        require(durationSeconds in 10..14_400) { "Czas od 10 s do 4 h." }
        require(intervalSeconds in 0..60 && intervalSeconds <= durationSeconds) { "Nieprawidłowy interwał." }
    }
}

/** All timestamps used for scheduling are monotonic. The saved readings retain their real timestamps. */
class TimedRecording(
    val config: RecorderConfig,
    val startedAtMs: Long,
    private val maxSamples: Int = 20_000,
    precedingSamples: List<Ut61dReading> = emptyList()
) {
    init { require(maxSamples > 0 && precedingSamples.size < maxSamples) }
    private val samples = ArrayList(precedingSamples)
    private var nextDueMs: Long? = null
    val count: Int get() = samples.size
    val full: Boolean get() = count >= maxSamples
    fun remainingSeconds(nowMs: Long): Int =
        ((startedAtMs + config.durationSeconds * 1000L - nowMs).coerceAtLeast(0L) + 999L).div(1000L).toInt()
    fun expired(nowMs: Long): Boolean = nowMs >= startedAtMs + config.durationSeconds * 1000L
    fun accept(reading: Ut61dReading, nowMs: Long): Boolean {
        if (expired(nowMs) || full || nowMs < startedAtMs) return false
        if (config.everyFrame) { samples.add(reading); return true }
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

data class RecorderTrigger(val timestamp: Long, val precedingCount: Int) {
    init { require(precedingCount >= 0) }
}

enum class RecorderPhase { IDLE, ACTIVE, WAITING_SAVE, SAVING, SAVED, ERROR, EMPTY }

data class RecorderStatus(
    val phase: RecorderPhase = RecorderPhase.IDLE,
    val config: RecorderConfig = RecorderConfig(600, 1),
    val remainingSeconds: Int = 0,
    val count: Int = 0,
    val reason: String = "",
    val checkpointed: Int = 0,
    val checkpointError: Boolean = false,
    val preTriggerCount: Int = 0
) {
    val active: Boolean get() = phase == RecorderPhase.ACTIVE
    val pending: Boolean get() = phase in setOf(RecorderPhase.WAITING_SAVE, RecorderPhase.SAVING, RecorderPhase.ERROR)
}
