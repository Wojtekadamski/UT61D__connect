package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.parser.Ut61PlusParser
import com.wadamski.ut61dconnect.protocol.*
import org.junit.Assert.*
import org.junit.Test

class MeterProtocolTest {
    private fun frame(): ByteArray {
        val frame = ByteArray(19)
        frame[0] = 0xab.toByte(); frame[1] = 0xcd.toByte(); frame[2] = 0x10
        frame[3] = 2; frame[4] = 0x30
        " 1.234 ".toByteArray(Charsets.US_ASCII).copyInto(frame,5)
        val sum = frame.take(17).sumOf { it.toInt() and 0xff }
        frame[17] = (sum shr 8).toByte(); frame[18] = sum.toByte()
        return frame
    }

    @Test fun onlyExplicitlySupportedModelCanBeSelected() {
        assertEquals(1,MeterProtocols.supported.size)
        assertSame(Ut61DPlusProtocol,MeterProtocols.find(MeterProtocols.DEFAULT_ID))
        assertNull(MeterProtocols.find("unknown"))
        assertNull(MeterProtocols.find("ut61e-plus"))
        assertEquals(setOf(MeterTransportKind.CH9329_HID,MeterTransportKind.USB_UART),Ut61DPlusProtocol.supportedTransports)
        assertEquals(9600,Ut61DPlusProtocol.defaultBaud)
        assertEquals(1000L,Ut61DPlusProtocol.pollIntervalMs)
        assertArrayEquals(byteArrayOf(0xab.toByte(),0xcd.toByte(),3,0x5e,1,0xd9.toByte()),Ut61DPlusProtocol.pollRequest())
        assertArrayEquals(Ut61PlusParser.measurementRequest(),Ut61DPlusProtocol.pollRequest())
    }

    @Test fun adapterUsesSameDecoderAndFreshStateForEachConnection() {
        val payload = frame()
        val direct = Ut61PlusParser().feedBytes(payload).single()
        val a = Ut61DPlusProtocol.newSession()
        val b = Ut61DPlusProtocol.newSession()
        assertTrue(a.feed(payload.copyOfRange(0,7)).isEmpty())
        assertEquals(0L,b.metrics.validMeasurement)
        val decoded = a.feed(payload.copyOfRange(7,payload.size)).single()
        assertEquals(direct.copy(timestamp=0L),decoded.copy(timestamp=0L))
        assertEquals(1L,a.metrics.validMeasurement)
        assertEquals(0L,b.metrics.validMeasurement)
        b.feed(payload)
        b.reset()
        assertEquals(1L,b.metrics.validMeasurement)
    }
}
