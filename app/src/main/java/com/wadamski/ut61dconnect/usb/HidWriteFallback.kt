package com.wadamski.ut61dconnect.usb

/** Choose a direct USB interrupt output when available, retaining the control
 * pipe as a standard HID SET_REPORT fallback. A 0/short result is not success.
 * The last successful method is preferred for the rest of the session.
 */
internal class HidWriteFallback(interruptAvailable: Boolean) {
    enum class Path { INTERRUPT, SET_REPORT }
    data class Attempt(val path: Path, val count: Int)
    data class Result(val attempts: List<Attempt>, val expectedSize: Int) {
        val successful: Boolean get() = attempts.lastOrNull()?.count == expectedSize
        val path: Path? get() = attempts.lastOrNull()?.path?.takeIf { successful }
    }

    private val paths = if (interruptAvailable) listOf(Path.INTERRUPT, Path.SET_REPORT) else listOf(Path.SET_REPORT)
    private var preferred = paths.first()

    fun write(report: ByteArray, transfer: (Path, ByteArray) -> Int): Result {
        val attempts = mutableListOf<Attempt>()
        val order = listOf(preferred) + paths.filter { it != preferred }
        for (path in order) {
            val count = transfer(path, report)
            attempts.add(Attempt(path, count))
            if (count == report.size) {
                preferred = path
                break
            }
        }
        return Result(attempts, report.size)
    }
}
