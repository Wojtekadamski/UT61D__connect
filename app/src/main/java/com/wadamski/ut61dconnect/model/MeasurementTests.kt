package com.wadamski.ut61dconnect.model

data class PassFailConfig(
    val key: MeasurementKey,
    val nominal: Double,
    val tolerance: Double,
    val percent: Boolean
) {
    val allowedDeviation: Double get() = if (percent) kotlin.math.abs(nominal) * (tolerance / 100.0) else tolerance
    val lower: Double get() = nominal - allowedDeviation
    val upper: Double get() = nominal + allowedDeviation
    init {
        require(nominal.isFinite() && tolerance.isFinite() && tolerance >= 0.0)
        require(!percent || nominal != 0.0) { "Przy wartości nominalnej 0 użyj tolerancji bezwzględnej." }
        require(lower.isFinite() && upper.isFinite())
    }

    fun evaluate(reading: Ut61dReading?): PassFailResult {
        if (reading == null || reading.isHold) return PassFailResult(PassFailStatus.WAITING)
        if (!key.compatibleWith(MeasurementKey.from(reading))) return PassFailResult(PassFailStatus.MODE_MISMATCH)
        val v = reading.valueIn(key.unit) ?: return PassFailResult(PassFailStatus.WAITING)
        val status = when {
            MeasurementUnits.strictlyBelow(v, lower) -> PassFailStatus.FAIL_LOW
            MeasurementUnits.strictlyAbove(v, upper) -> PassFailStatus.FAIL_HIGH
            else -> PassFailStatus.PASS
        }
        return PassFailResult(status, v)
    }
}

enum class PassFailStatus(val label: String) {
    WAITING("Brak aktualnego odczytu"), MODE_MISMATCH("Inny rodzaj pomiaru"),
    PASS("PASS – w tolerancji"), FAIL_LOW("FAIL – poniżej"), FAIL_HIGH("FAIL – powyżej")
}
data class PassFailResult(val status: PassFailStatus, val value: Double? = null)

data class ReferenceMeasurement(val key: MeasurementKey, val reference: Double) {
    init { require(reference.isFinite() && !key.relative) { "Wyłącz REL miernika przed zapisaniem odniesienia." } }

    fun difference(reading: Ut61dReading?): RelativeMeasurement? {
        if (reading == null || reading.isHold || !key.compatibleWith(MeasurementKey.from(reading))) return null
        val current = reading.valueIn(key.unit) ?: return null
        val delta = (current - reference).takeIf(Double::isFinite) ?: return null
        val percent = if (reference == 0.0) null else (delta / kotlin.math.abs(reference) * 100.0).takeIf(Double::isFinite)
        return RelativeMeasurement(current, delta, percent, key.unit)
    }
}

data class RelativeMeasurement(val current: Double, val delta: Double, val percent: Double?, val unit: String)

data class AutoCaptureConfig(val stability: StabilityConfig, val hold: Boolean, val snapshot: Boolean) {
    init { require(hold || snapshot) { "Wybierz przynajmniej jedną akcję." } }
}

data class AutoCaptureObservation(val stability: StabilityResult, val captured: Ut61dReading? = null)

/** One shot per explicit arm. Only samples received after arming can satisfy the test. */
class AutoCaptureSession(val config: AutoCaptureConfig) {
    private val frames = ArrayDeque<Ut61dReading>()
    private var completed = false

    fun offer(reading: Ut61dReading): AutoCaptureObservation? {
        if (completed) return null
        frames.addFirst(reading)
        if (frames.size > MeasurementChart.MAX_LIVE_SAMPLES) frames.removeLast()
        val result = config.stability.evaluate(frames.toList())
        if (result.status != StabilityStatus.STABLE) return AutoCaptureObservation(result)
        completed = true
        return AutoCaptureObservation(result, reading)
    }
}

enum class AutoCapturePhase { IDLE, ARMED, WAITING_SAVE, SAVING, COMPLETE, ERROR }

data class AutoCaptureStatus(
    val phase: AutoCapturePhase = AutoCapturePhase.IDLE,
    val config: AutoCaptureConfig? = null,
    val observation: StabilityResult? = null
) {
    val active: Boolean get() = phase == AutoCapturePhase.ARMED
    val pending: Boolean get() = phase in setOf(AutoCapturePhase.WAITING_SAVE, AutoCapturePhase.SAVING, AutoCapturePhase.ERROR)
}
