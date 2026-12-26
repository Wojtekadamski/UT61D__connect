package com.wadamski.ut61dconnect.model

/** Experimental request cadence, not a guarantee of new ADC samples. */
enum class PollRate(val label: String, val intervalMs: Long) {
    NORMAL("1 Hz (1000 ms)",1000), FAST("2 Hz (500 ms)",500), EXPERIMENTAL("3 Hz (333 ms)",333);

    companion object {
        fun fromStored(name: String?) = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}

/** At most one poll per elapsed interval; never catches up with a burst. */
class PollClock {
    private var lastAttempt: Long? = null
    fun reset() { lastAttempt = null }
    fun due(now: Long, intervalMs: Long): Boolean = remaining(now,intervalMs) == 0L
    fun remaining(now: Long, intervalMs: Long): Long {
        require(intervalMs > 0)
        return lastAttempt?.let { (intervalMs - (now-it).coerceAtLeast(0L)).coerceAtLeast(0L) } ?: 0L
    }
    fun attempted(now: Long) { lastAttempt = now }
    fun failed(now: Long) { lastAttempt = now }
}
