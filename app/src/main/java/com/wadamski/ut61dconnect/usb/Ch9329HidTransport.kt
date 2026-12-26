package com.wadamski.ut61dconnect.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import java.nio.ByteBuffer
import java.util.ArrayDeque
import java.util.concurrent.TimeoutException

/** Android USB Host transport for WCH 1A86:E429. All operations run on the
 * same IO coroutine; the only outstanding read is retained across timeouts.
 */
class Ch9329HidTransport(
    private val connection: UsbDeviceConnection,
    device: UsbDevice,
    private val log: (String) -> Unit
) : Closeable {
    private val intf: UsbInterface
    private val input: UsbEndpoint
    private val output: UsbEndpoint?
    private val readRequest = UsbRequest()
    private var writeRequest: UsbRequest? = null
    private val readBuffer = ByteBuffer.allocateDirect(Ch9329Report.SIZE)
    private var pendingRead = false
    private var pendingWrite = false
    private val writeFallback: HidWriteFallback
    private var lastWriteStatus: String? = null
    private val received = ArrayDeque<ByteArray>()
    private var claimed = false

    init {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) { "CH9329 HID wymaga Androida 8.0 lub nowszego." }
        val candidates = (0 until device.interfaceCount).map { device.getInterface(it) }
        val pair = candidates.firstNotNullOfOrNull { iface ->
            if (iface.interfaceClass != UsbConstants.USB_CLASS_HID) return@firstNotNullOfOrNull null
            val endpoints = (0 until iface.endpointCount).map { iface.getEndpoint(it) }
            val epIn = endpoints.firstOrNull {
                it.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                    it.direction == UsbConstants.USB_DIR_IN && it.maxPacketSize == Ch9329Report.SIZE
            } ?: return@firstNotNullOfOrNull null
            iface to epIn
        } ?: throw IOException("Brak interfejsu HID z wejściem interrupt 64 B.")
        intf = pair.first
        input = pair.second
        output = (0 until intf.endpointCount).map { intf.getEndpoint(it) }.firstOrNull {
            it.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                it.direction == UsbConstants.USB_DIR_OUT && it.maxPacketSize == Ch9329Report.SIZE
        }
        try {
            if (!connection.claimInterface(intf, true)) throw IOException("Nie można przejąć interfejsu HID.")
            claimed = true
            if (!readRequest.initialize(connection, input)) throw IOException("Nie można otworzyć wejścia HID.")
            output?.let { endpoint ->
                val request = UsbRequest()
                if (request.initialize(connection, endpoint)) {
                    writeRequest = request
                } else {
                    request.close()
                    log("Nie można otworzyć wyjścia interrupt. Spróbuję SET_REPORT.")
                }
            }
            log("CH9329 HID: interfejs ${intf.id}, IN=0x${input.address.toString(16)}, OUT=${output?.let { "0x" + it.address.toString(16) } ?: "SET_REPORT"}.")
        } catch (e: Exception) {
            close()
            throw e
        }
        writeFallback = HidWriteFallback(writeRequest != null)
    }

    @Suppress("NewApi")
    private fun queueRead() {
        if (pendingRead) return
        readBuffer.clear()
        if (!readRequest.queue(readBuffer)) throw IOException("Nie można rozpocząć odczytu HID.")
        pendingRead = true
    }

    private fun collectRead() {
        pendingRead = false
        readBuffer.flip()
        if (readBuffer.hasRemaining()) {
            val packet = ByteArray(readBuffer.remaining())
            readBuffer.get(packet)
            received.add(packet)
        }
    }

    /** Returns true only if a full output report was transferred.
     * Failure of one report must not close a working input interface.
     */
    fun write(payload: ByteArray): Boolean {
        val report = Ch9329Report.encode(payload)
        val result = writeFallback.write(report) { path, data ->
            when (path) {
                HidWriteFallback.Path.SET_REPORT -> {
                    // HID class, interface recipient; Output report, report ID 0.
                    connection.controlTransfer(0x21, 0x09, 0x0200, intf.id, data, data.size, 500)
                }
                HidWriteFallback.Path.INTERRUPT -> writeInterrupt(data)
            }
        }
        val status = result.attempts.joinToString(" → ") { "${it.path}: ${it.count}/${result.expectedSize} B" }
        if (status != lastWriteStatus) {
            log("HID TX: $status" + if (result.successful) " (OK)" else " (nie wysłano; nadal nasłuchuję)")
            lastWriteStatus = status
        }
        return result.successful
    }

    @Suppress("NewApi")
    private fun writeInterrupt(report: ByteArray): Int {
        val request = writeRequest ?: return -1
        // A cancelled async request can complete later. Do not reuse it until
        // its completion has been consumed by requestWait().
        if (pendingWrite) return -1
        val buffer = ByteBuffer.allocateDirect(report.size)
        buffer.put(report).flip()
        if (!request.queue(buffer)) return -1
        pendingWrite = true
        val deadline = SystemClock.elapsedRealtime() + 700
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) {
                request.cancel()
                return -1
            }
            val completed = try { connection.requestWait(remaining) }
            catch (_: TimeoutException) {
                request.cancel()
                return -1
            }
            when (completed) {
                request -> {
                    pendingWrite = false
                    return buffer.position()
                }
                readRequest -> collectRead()
                else -> {
                    request.cancel()
                    return -1
                }
            }
        }
    }

    @Suppress("NewApi")
    fun read(timeoutMs: Long = 200): ByteArray? {
        if (received.isNotEmpty()) return received.removeFirst()
        queueRead()
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) return null
            val completed = try { connection.requestWait(remaining) }
            catch (_: TimeoutException) { return null }
            when {
                completed == readRequest -> {
                    collectRead()
                    return received.pollFirst()
                }
                completed != null && completed == writeRequest -> {
                    // Completion of a timed-out/cancelled interrupt output.
                    pendingWrite = false
                }
                else -> throw IOException("Błąd USB podczas odczytu HID.")
            }
        }
    }

    override fun close() {
        runCatching { readRequest.cancel() }
        runCatching { writeRequest?.cancel() }
        runCatching { readRequest.close() }
        runCatching { writeRequest?.close() }
        if (claimed) runCatching { connection.releaseInterface(intf) }
        runCatching { connection.close() }
    }
}
