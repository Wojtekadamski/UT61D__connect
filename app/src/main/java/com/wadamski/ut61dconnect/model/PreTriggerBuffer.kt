package com.wadamski.ut61dconnect.model

/**
 * A bounded rolling history of actual frames received while a compatible alarm is armed.
 * Monotonic arrival time is used only for window and interval scheduling; original readings
 * (including raw flags and wall timestamps) are never rewritten. Snapshot precedes insertion
 * of the triggering frame, which is independently captured by the post-trigger recorder.
 */
class PreTriggerBuffer(
    private val key: MeasurementKey,
    private val seconds: Int,
    private val intervalSeconds: Int,
    private val maxSamples: Int = MAX_SAMPLES,
    private val maxGapMs: Long = 5000L
) {
    companion object {
        const val MAX_SECONDS = 300
        const val MAX_SAMPLES = 5000
    }

    init {
        require(seconds in 1..MAX_SECONDS)
        require(intervalSeconds in 0..60)
        require(maxSamples in 1..MAX_SAMPLES)
        require(maxGapMs > 0)
    }

    private data class Frame(val reading: Ut61dReading, val arrivalMs: Long)
    private val frames = ArrayDeque<Frame>()
    private var lastArrivalMs: Long? = null
    private var nextDueMs: Long? = null

    fun clear() {
        frames.clear()
        lastArrivalMs = null
        nextDueMs = null
    }

    private fun prune(nowMs: Long) {
        if (lastArrivalMs?.let { nowMs < it || nowMs - it > maxGapMs } == true) clear()
        while (frames.firstOrNull()?.let { nowMs - it.arrivalMs > seconds * 1000L } == true) frames.removeFirst()
    }

    fun observe(reading: Ut61dReading, nowMs: Long) {
        if (!key.compatibleWith(MeasurementKey.from(reading))) { clear(); return }
        prune(nowMs)
        lastArrivalMs = nowMs
        val due = nextDueMs ?: nowMs
        if (intervalSeconds > 0 && nowMs < due) return
        if (frames.size == maxSamples) frames.removeFirst()
        frames.addLast(Frame(reading, nowMs))
        if (intervalSeconds > 0) {
            val intervalMs = intervalSeconds * 1000L
            nextDueMs = due + ((nowMs - due) / intervalMs + 1L) * intervalMs
        }
    }

    fun snapshotBefore(trigger: Ut61dReading, nowMs: Long): List<Ut61dReading> {
        if (!key.compatibleWith(MeasurementKey.from(trigger))) { clear(); return emptyList() }
        prune(nowMs)
        return frames.map { it.reading }
    }
}
