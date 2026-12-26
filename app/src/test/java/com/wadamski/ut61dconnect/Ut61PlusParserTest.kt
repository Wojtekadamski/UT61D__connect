package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.parser.Ut61PlusParser
import com.wadamski.ut61dconnect.usb.Ch9329Report
import org.junit.Assert.*
import org.junit.Test

class Ut61PlusParserTest {
    private fun frame(mode: Int, range: Int, display: String, f1: Int = 0, f2: Int = 0, f3: Int = 0): ByteArray {
        require(display.length <= 7)
        val data = byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 0x10, mode.toByte(), (0x30 + range).toByte()) +
            display.padStart(7).toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0, 0, (0x30 or f1).toByte(), (0x30 or f2).toByte(), (0x30 or f3).toByte())
        val sum = data.sumOf { it.toInt() and 0xFF }
        return data + byteArrayOf((sum shr 8).toByte(), sum.toByte())
    }

    @Test fun pollCommand() {
        assertArrayEquals(byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 3, 0x5E, 1, 0xD9.toByte()),
            Ut61PlusParser.measurementRequest())
    }

    @Test fun realWireStyleDcAndFlags() {
        val r = Ut61PlusParser().feedBytes(frame(2, 0, "-1.234", 3, 2)).single()
        assertEquals(-1.234, r.value!!, 0.00001)
        assertEquals("V", r.unit)
        assertTrue(r.isDc)
        assertFalse(r.isAc)
        assertTrue(r.isAutoRange)
        assertTrue(r.isHold)
        assertTrue(r.isRel)
        assertTrue(r.isLowBattery)
    }

    @Test fun rangeUnitsMatch6000CountModel() {
        val parser = Ut61PlusParser()
        val cases = listOf(Triple(0x03, 1, "mV"), Triple(0x06, 3, "kΩ"),
            Triple(0x06, 5, "MΩ"), Triple(0x09, 1, "nF"), Triple(0x09, 3, "µF"),
            Triple(0x09, 6, "mF"), Triple(0x04, 5, "MHz"), Triple(0x0C, 1, "µA"),
            Triple(0x0A, 0, "°C"), Triple(0x0B, 1, "°F"))
        for ((mode, range, unit) in cases) {
            assertEquals(unit, parser.feedBytes(frame(mode, range, "1.25")).single().unit)
        }
    }

    @Test fun overloadAndManualRange() {
        val r = Ut61PlusParser().feedBytes(frame(6, 0, "- OL.", f2 = 4)).single()
        assertNull(r.value)
        assertEquals("-O.L", r.formattedValue)
        assertFalse(r.isAutoRange)
    }

    @Test fun fragmentedAndCoalescedFrames() {
        val p = Ut61PlusParser()
        val a = frame(2, 0, "1.000")
        val b = frame(0, 1, "10.00")
        assertTrue(p.feedBytes(byteArrayOf(0, 42, 0xAB.toByte())).isEmpty())
        assertTrue(p.feedBytes(a.copyOfRange(1, 9)).isEmpty())
        val readings = p.feedBytes(a.copyOfRange(9, a.size) + b)
        assertEquals(2, readings.size)
        assertEquals(1.0, readings[0].value!!, 0.0001)
        assertTrue(readings[1].isAc)
    }

    @Test fun corruptFrameRejectedAndResync() {
        val p = Ut61PlusParser()
        val invalid = frame(2, 0, "3.000").also { it[18] = (it[18].toInt() xor 1).toByte() }
        val valid = frame(2, 0, "2.000")
        assertEquals(2.0, p.feedBytes(invalid + valid).single().value!!, 0.0001)
    }

    @Test fun unknownModeAndRangeNotMisreported() {
        val parser = Ut61PlusParser()
        assertTrue(parser.feedBytes(frame(0x7F, 0, "1.000")).isEmpty())
        assertTrue(parser.feedBytes(frame(2, 9, "1.000")).isEmpty())
    }

    @Test fun ackIgnored() {
        val ack = byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 4, 0xFF.toByte(), 0, 2, 0x7B)
        assertTrue(Ut61PlusParser().feedBytes(ack).isEmpty())
    }

    @Test fun hidReportUsesLengthWithoutReportId() {
        val payload = Ut61PlusParser.measurementRequest()
        val report = Ch9329Report.encode(payload)
        assertEquals(64, report.size)
        assertEquals(6, report[0].toInt())
        assertEquals(0xAB.toByte(), report[1])
        assertArrayEquals(payload, Ch9329Report.decode(report))
        assertTrue(Ch9329Report.decode(ByteArray(64))!!.isEmpty())
        assertNull(Ch9329Report.decode(ByteArray(64).also { it[0] = 64 }))
        assertNull(Ch9329Report.decode(ByteArray(65)))
    }

    @Test fun reportsCanSplitFrames() {
        val parser = Ut61PlusParser()
        val measurement = frame(2, 0, "1.500")
        val first = Ch9329Report.encode(measurement.copyOfRange(0, 8))
        val second = Ch9329Report.encode(measurement.copyOfRange(8, measurement.size))
        assertTrue(parser.feedBytes(Ch9329Report.decode(first)!!).isEmpty())
        assertEquals(1.5, parser.feedBytes(Ch9329Report.decode(second)!!).single().value!!, 0.00001)
    }
}
