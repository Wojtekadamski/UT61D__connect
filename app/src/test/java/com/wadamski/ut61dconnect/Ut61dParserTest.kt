package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.parser.Ut61dParser
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.nio.charset.StandardCharsets

class Ut61dParserTest {

    private lateinit var parser: Ut61dParser

    @Before
    fun setUp() {
        parser = Ut61dParser()
    }

    @Test
    fun testParseLine_voltageAC() {
        val line = "+12.345 V AC AUTO HOLD"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertEquals(12.345, reading!!.value!!, 0.0001)
        assertEquals("12.345", reading.formattedValue)
        assertEquals("V", reading.unit)
        assertTrue(reading.isAc)
        assertFalse(reading.isDc)
        assertTrue(reading.isAutoRange)
        assertTrue(reading.isHold)
    }

    @Test
    fun testParseLine_millivoltDC() {
        val line = "-0.500 mV DC AUTO"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertEquals(-0.500, reading!!.value!!, 0.0001)
        assertEquals("-0.500", reading.formattedValue)
        assertEquals("mV", reading.unit)
        assertFalse(reading.isAc)
        assertTrue(reading.isDc)
    }

    @Test
    fun testParseLine_resistanceKiloOhm() {
        val line = "100.25 kOhm AUTO MAX"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertEquals(100.25, reading!!.value!!, 0.0001)
        assertEquals("kΩ", reading.unit)
        assertTrue(reading.isMax)
        assertFalse(reading.isMin)
    }

    @Test
    fun testParseLine_microAmperes() {
        val line = "+150.0 uA DC"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertEquals(150.0, reading!!.value!!, 0.0001)
        assertEquals("µA", reading.unit)
        assertTrue(reading.isDc)
    }

    @Test
    fun testParseLine_frequency() {
        val line = "50.00 Hz AUTO"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertEquals(50.00, reading!!.value!!, 0.0001)
        assertEquals("Hz", reading.unit)
    }

    @Test
    fun testParseLine_overload() {
        val line = "OL. V AUTO"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertNull(reading!!.value)
        assertEquals("O.L", reading.formattedValue)
        assertEquals("V", reading.unit)
    }

    @Test
    fun testParseLine_negativeOverload() {
        val line = "-OL. V AUTO"
        val reading = parser.parseLine(line)

        assertNotNull(reading)
        assertNull(reading!!.value)
        assertEquals("-O.L", reading.formattedValue)
        assertEquals("V", reading.unit)
    }

    @Test
    fun testFeedBytes_chunkedStream() {
        val chunk1 = "+12.".toByteArray(StandardCharsets.US_ASCII)
        val chunk2 = "34 V AC AUTO\r\n-0.50".toByteArray(StandardCharsets.US_ASCII)
        val chunk3 = "0 mV DC\r\n".toByteArray(StandardCharsets.US_ASCII)

        val res1 = parser.feedBytes(chunk1, chunk1.size)
        assertEquals(0, res1.size)

        val res2 = parser.feedBytes(chunk2, chunk2.size)
        assertEquals(1, res2.size)
        assertEquals(12.34, res2[0].value!!, 0.01)

        val res3 = parser.feedBytes(chunk3, chunk3.size)
        assertEquals(1, res3.size)
        assertEquals(-0.500, res3[0].value!!, 0.001)
    }
}
