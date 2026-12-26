package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.parser.Ut61PlusParser
import org.junit.Assert.*
import org.junit.Test

class UsbReceptionTest {
    private fun measurement(mode: Int = 2): ByteArray {
        val frame = ByteArray(19)
        frame[0] = 0xab.toByte(); frame[1] = 0xcd.toByte(); frame[2] = 0x10
        frame[3] = mode.toByte(); frame[4] = 0x30
        " 1.234 ".toByteArray(Charsets.US_ASCII).copyInto(frame,5)
        val sum = frame.take(17).sumOf { it.toInt() and 0xff }
        frame[17] = (sum shr 8).toByte(); frame[18] = sum.toByte()
        return frame
    }

    @Test fun parserMetricsSeparateCorrectFramesAndErrors() {
        val parser = Ut61PlusParser()
        val good = measurement()
        val bad = good.copyOf().apply { this[18] = (this[18].toInt() xor 1).toByte() }
        val invalid = measurement(0x7f)
        assertEquals(1,parser.feedBytes(good).size)
        assertTrue(parser.feedBytes(bad).isEmpty())
        assertTrue(parser.feedBytes(invalid).isEmpty())
        assertTrue(parser.feedBytes(Ut61PlusParser.measurementRequest()).isEmpty())
        assertEquals(1L,parser.metrics.validMeasurement)
        assertEquals(1L,parser.metrics.rejectedMeasurement)
        assertEquals(1L,parser.metrics.checksumErrors)
        assertEquals(1L,parser.metrics.otherFrames)
        assertTrue(parser.metrics.discardedBytes > 0)
        parser.reset()
        assertEquals(1L,parser.metrics.validMeasurement)
    }

    @Test fun gapIsCountedOnceAndPauseDoesNotInventGap() {
        val tracker = ReceptionTracker(0)
        tracker.poll(true); tracker.poll(false); tracker.payload(19)
        tracker.delivered(1000)
        assertEquals(0L,tracker.snapshot(5999,ParserMetrics()).gapCount)
        assertEquals(1L,tracker.snapshot(6000,ParserMetrics()).gapCount)
        val snapshot = tracker.snapshot(8000,ParserMetrics())
        assertEquals(1L,snapshot.gapCount)
        assertEquals(7000L,snapshot.longestGapMs)
        assertEquals(7000L,snapshot.lastAgeMs)
        tracker.delivered(9000)
        tracker.setPaused(true)
        assertNull(tracker.snapshot(20000,ParserMetrics()).lastAgeMs)
        tracker.setPaused(false)
        assertEquals(1L,tracker.snapshot(40000,ParserMetrics()).gapCount)
        tracker.delivered(40001)
        val later = tracker.snapshot(45001,ParserMetrics())
        assertEquals(2L,later.gapCount)
        assertEquals(3L,later.delivered)
        assertEquals(1L,later.requestsOk)
        assertEquals(1L,later.requestsFailed)
        assertEquals(19L,later.payloadBytes)
    }

    @Test fun reconnectNeverChoosesAnotherAddressOrKnownSerial() {
        val target = UsbReconnectTarget("/dev/bus/001/004",0x1a86,0xe429,"A",9600)
        assertTrue(target.matches(target.name,target.vendorId,target.productId,"A"))
        assertFalse(target.matches(target.name,target.vendorId,target.productId,"B"))
        assertFalse(target.matches(target.name,target.vendorId,target.productId,null))
        assertFalse(target.matches("/dev/bus/001/005",target.vendorId,target.productId,"A"))
        assertFalse(target.matches(target.name,target.vendorId,0x7523,"A"))
    }
}
