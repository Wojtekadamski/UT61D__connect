package com.wadamski.ut61dconnect.protocol

import com.wadamski.ut61dconnect.model.ParserMetrics
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.parser.Ut61PlusParser

/** USB bridge choice is a transport property, not evidence of meter model. */
enum class MeterTransportKind { CH9329_HID, USB_UART }

/** Byte-level transport boundary: bridge-specific framing belongs on this side. */
interface MeterByteTransport {
    val kind: MeterTransportKind
    fun send(bytes: ByteArray): Boolean
    suspend fun receive(timeoutMs: Int): ByteArray?
}

/** One stateful decoder per connection. It consumes stream bytes, not USB reports. */
interface MeterProtocolSession {
    val metrics: ParserMetrics
    /** Clear incomplete stream data at a pause; accumulated metrics remain. */
    fun reset()
    fun feed(bytes: ByteArray): List<Ut61dReading>
}

/** Only documented, tested protocols may be registered. A null poll request
 * permits a future passive-streaming protocol without sending arbitrary bytes. */
interface MeterProtocol {
    val id: String
    val displayName: String
    val defaultBaud: Int
    val supportedTransports: Set<MeterTransportKind>
    val pollIntervalMs: Long
    fun pollRequest(): ByteArray?
    fun newSession(): MeterProtocolSession
}

object Ut61DPlusProtocol : MeterProtocol {
    override val id = "ut61d-plus"
    override val displayName = "UNI-T UT61D+ (6000 zliczeń)"
    override val defaultBaud = 9600
    override val supportedTransports = setOf(MeterTransportKind.CH9329_HID,MeterTransportKind.USB_UART)
    override val pollIntervalMs = 1000L
    override fun pollRequest() = Ut61PlusParser.measurementRequest()
    override fun newSession(): MeterProtocolSession = object : MeterProtocolSession {
        private val parser = Ut61PlusParser()
        override val metrics: ParserMetrics get() = parser.metrics
        override fun reset() = parser.reset()
        override fun feed(bytes: ByteArray) = parser.feedBytes(bytes)
    }
}

object MeterProtocols {
    const val DEFAULT_ID = "ut61d-plus"
    val supported: List<MeterProtocol> = listOf(Ut61DPlusProtocol)
    /** Unknown profiles are rejected; never silently treat them as UT61D+. */
    fun find(id: String): MeterProtocol? = supported.firstOrNull { it.id == id }
}

/** Adapt existing transport resource ownership to the shared byte-stream contract. */
internal class CallbackMeterTransport(
    override val kind: MeterTransportKind,
    private val writer: (ByteArray) -> Boolean,
    private val reader: suspend (Int) -> ByteArray?
) : MeterByteTransport {
    override fun send(bytes: ByteArray) = writer(bytes)
    override suspend fun receive(timeoutMs: Int) = reader(timeoutMs)
}
