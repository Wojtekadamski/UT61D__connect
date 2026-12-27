package com.wadamski.ut61dconnect.model

data class ParserMetrics(
    val validMeasurement: Long = 0,
    val rejectedMeasurement: Long = 0,
    val checksumErrors: Long = 0,
    val invalidLengthHeaders: Long = 0,
    val otherFrames: Long = 0,
    val discardedBytes: Long = 0
)

data class UsbReception(
    val durationMs: Long = 0,
    val requestsOk: Long = 0,
    val requestsFailed: Long = 0,
    val payloadBytes: Long = 0,
    val delivered: Long = 0,
    val parser: ParserMetrics = ParserMetrics(),
    val lastAgeMs: Long? = null,
    val gapCount: Long = 0,
    val longestGapMs: Long = 0,
    val paused: Boolean = false,
    val lastError: String? = null,
    val requestedIntervalMs: Long = 1000,
    val observedFramesPerSecond: Double? = null,
    val effectiveIntervalMs: Long = 1000,
    val observedRequestsPerSecond: Double? = null,
    val fastGateEnabled: Boolean = false,
    val waitingForFrame: Boolean = false,
    val frameWaitTimeouts: Long = 0
)

/** Observations only: no sequence numbers exist in this protocol, so gap count
 * is not a lost-frame estimate. All time arithmetic uses monotonic time. */
class ReceptionTracker(private val startedMs: Long, private val gapThresholdMs: Long = 5000) {
    private var ok = 0L
    private var failed = 0L
    private var bytes = 0L
    private var delivered = 0L
    private var last: Long? = null
    private var gapOpen = false
    private var gapCount = 0L
    private var longest = 0L
    private var paused = false
    private val recent = ArrayDeque<Long>()
    private val recentRequests = ArrayDeque<Long>()
    private var observationStart = startedMs
    private var frameWaitTimeouts = 0L

    fun frameWaitExpired() { frameWaitTimeouts++ }

    fun poll(sent: Boolean, nowMs: Long? = null) {
        if (sent) {
            ok++
            if (!paused && nowMs != null) {
                recentRequests.addLast(nowMs)
                prune(nowMs)
            }
        } else failed++
    }
    fun payload(count: Int) { require(count >= 0); bytes += count }

    fun setPaused(value: Boolean, nowMs: Long = startedMs) {
        if (paused != value) {
            paused = value
            last = null
            gapOpen = false
            recent.clear()
            recentRequests.clear()
            observationStart = nowMs
        }
    }

    private fun observeGap(nowMs: Long) {
        val age = last?.let { (nowMs-it).coerceAtLeast(0L) } ?: return
        if (!paused && age >= gapThresholdMs) {
            if (!gapOpen) { gapOpen = true; gapCount++ }
            longest = maxOf(longest,age)
        }
    }

    fun delivered(nowMs: Long) {
        if (paused) return
        observeGap(nowMs)
        delivered++
        recent.addLast(nowMs)
        prune(nowMs)
        last = nowMs
        gapOpen = false
    }

    private fun prune(nowMs: Long) {
        while (recent.firstOrNull()?.let { nowMs-it >= 5000L } == true) recent.removeFirst()
        while (recentRequests.firstOrNull()?.let { nowMs-it >= 5000L } == true) recentRequests.removeFirst()
    }

    fun snapshot(nowMs: Long, parser: ParserMetrics): UsbReception {
        observeGap(nowMs)
        prune(nowMs)
        val ready = !paused && nowMs-observationStart >= 5000L
        val observed = if (ready) recent.size/5.0 else null
        val requests = if (ready) recentRequests.size/5.0 else null
        return UsbReception((nowMs-startedMs).coerceAtLeast(0L),ok,failed,bytes,delivered,parser,
            last?.let { (nowMs-it).coerceAtLeast(0L) },gapCount,longest,paused, observedFramesPerSecond = observed, observedRequestsPerSecond = requests, frameWaitTimeouts = frameWaitTimeouts)
    }
}

data class UsbReconnectTarget(val name: String, val vendorId: Int, val productId: Int, val serial: String?, val baud: Int, val profileId: String = "ut61d-plus") {
    /** Do not silently select a different address or a different identifiable cable. */
    fun matches(name: String, vendorId: Int, productId: Int, serial: String?): Boolean =
        this.name == name && this.vendorId == vendorId && this.productId == productId &&
            (this.serial == null || this.serial == serial)
}
