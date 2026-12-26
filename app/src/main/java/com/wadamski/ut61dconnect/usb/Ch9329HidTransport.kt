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
                writeRequest = request
                if (!request.initialize(connection, endpoint)) throw IOException("Nie można otworzyć wyjścia HID.")
            }
            log("CH9329 HID: interfejs ${intf.id}, IN=0x${input.address.toString(16)}, OUT=${output?.let { "0x" + it.address.toString(16) } ?: "SET_REPORT"}.")
        } catch (e: Exception) {
            close()
            throw e
        }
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

    @Suppress("NewApi")
    fun write(payload: ByteArray) {
        val report = Ch9329Report.encode(payload)
        val request = writeRequest
        if (request == null) {
            // Standard HID Output SET_REPORT, report ID 0, on endpoint zero.
            val written = connection.controlTransfer(0x21, 0x09, 0x0200, intf.id, report, report.size, 500)
            if (written != report.size) throw IOException("SET_REPORT: wysłano $written z ${report.size} B.")
            return
        }

        val buffer = ByteBuffer.allocateDirect(report.size)
        buffer.put(report).flip()
        if (!request.queue(buffer)) throw IOException("Nie można wysłać raportu HID.")
        val deadline = SystemClock.elapsedRealtime() + 700
        while (true) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0) throw IOException("Timeout wysyłania HID.")
            val completed = try { connection.requestWait(remaining) }
            catch (_: TimeoutException) { throw IOException("Timeout wysyłania HID.") }
            when (completed) {
                request -> {
                    if (buffer.position() != report.size) throw IOException("Niepełny zapis HID: ${buffer.position()} B.")
                    return
                }
                readRequest -> collectRead()
                else -> throw IOException("Błąd USB podczas wysyłania HID.")
            }
        }
    }

    @Suppress("NewApi")
    fun read(timeoutMs: Long = 200): ByteArray? {
        if (received.isNotEmpty()) return received.removeFirst()
        queueRead()
        val completed = try { connection.requestWait(timeoutMs) }
        catch (_: TimeoutException) { return null }
        if (completed != readRequest) throw IOException("Błąd USB podczas odczytu HID.")
        collectRead()
        return received.pollFirst()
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
