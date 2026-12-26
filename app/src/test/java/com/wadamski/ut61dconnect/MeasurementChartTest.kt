package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.MeasurementChart
import com.wadamski.ut61dconnect.model.Ut61dReading
import org.junit.Assert.*
import org.junit.Test

class MeasurementChartTest {
    private fun sample(time: Long, value: Double?, unit: String = "V", mode: Int = 2) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, timestamp = time, measurementMode = mode)

    @Test fun chronologicalAndActualTime() {
        val chart = MeasurementChart.from(listOf(sample(4000, 3.0), sample(2000, 2.0), sample(1000, 1.0)))!!
        assertEquals(listOf(1000L, 2000L, 4000L), chart.samples.map { it.timestamp })
        assertEquals(0f, chart.xFraction(1000), 0.00001f)
        assertEquals(1f / 3, chart.xFraction(2000), 0.00001f)
        assertEquals(1f, chart.xFraction(4000), 0.00001f)
        assertTrue(chart.lowerBound < 1.0)
        assertTrue(chart.upperBound > 3.0)
    }

    @Test fun negativeAndFlatValues() {
        val chart = MeasurementChart.from(listOf(sample(2000, -2.0), sample(1000, -2.0)))!!
        assertTrue(chart.lowerBound < -2.0)
        assertTrue(chart.upperBound > -2.0)
        assertEquals(0.5f, chart.yFraction(-2.0), 0.00001f)
    }

    @Test fun onePointIsCentered() {
        val chart = MeasurementChart.from(listOf(sample(1000, 0.0)))!!
        assertEquals(0.5f, chart.xFraction(1000), 0.00001f)
        assertEquals(0.5f, chart.yFraction(0.0), 0.00001f)
        assertEquals(1000L, chart.endTime - chart.startTime)
    }

    @Test fun overloadCreatesGap() {
        val chart = MeasurementChart.from(listOf(sample(3000, 3.0), sample(2000, null), sample(1000, 1.0)))!!
        assertNull(chart.samples[1].value)
        assertEquals(2, chart.validCount)
    }

    @Test fun noNumericValues() {
        assertNull(MeasurementChart.from(emptyList()))
        assertNull(MeasurementChart.from(listOf(sample(1000, null))))
        assertNull(MeasurementChart.from(listOf(sample(1000, Double.NaN))))
    }

    @Test fun neverMixDifferentMeasurementFunctions() {
        val chart = MeasurementChart.from(listOf(sample(4000, 3.0, "mV", 3),
            sample(3000, 2.0, "mV", 3), sample(2000, 0.002, "V", 8),
            sample(1000, 1.0, "mV", 3)))!!
        assertEquals("mV", chart.unit)
        assertEquals(2, chart.samples.size)
    }

    @Test fun boundedLatestWindow() {
        val history = (150 downTo 1).map { sample(it.toLong() * 1000, it.toDouble()) }
        val chart = MeasurementChart.from(history)!!
        assertEquals(100, chart.samples.size)
        assertEquals(51_000L, chart.startTime)
        assertEquals(150_000L, chart.endTime)
    }

    @Test fun duplicateTimestampsAreSafe() {
        val chart = MeasurementChart.from(listOf(sample(5000, 1.0), sample(5000, 2.0)))!!
        assertEquals(0.5f, chart.xFraction(5000), 0.00001f)
        assertTrue(chart.yFraction(1.0) < chart.yFraction(2.0))
    }
}
