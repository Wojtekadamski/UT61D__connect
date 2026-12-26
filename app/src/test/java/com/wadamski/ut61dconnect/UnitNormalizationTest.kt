package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class UnitNormalizationTest {
    private fun sample(time: Long, value: Double?, unit: String, mode: Int?, ac: Boolean = false, dc: Boolean = false, rel: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isAc = ac, isDc = dc, isRel = rel,
            timestamp = time, measurementMode = mode, rawHex = "AB CD")

    @Test fun scalesAndTemperature() {
        assertEquals(1.25, MeasurementUnits.convert(1250.0, "mV", "V")!!, 1e-12)
        assertEquals(2500.0, MeasurementUnits.convert(2.5, "MΩ", "kΩ")!!, 1e-9)
        assertEquals(2.5, MeasurementUnits.convert(2500.0, "µA", "mA")!!, 1e-12)
        assertEquals(1.0, MeasurementUnits.convert(1000.0, "nF", "µF")!!, 1e-12)
        assertEquals(1.0, MeasurementUnits.convert(1000.0, "kHz", "MHz")!!, 1e-12)
        assertEquals(0.0, MeasurementUnits.convert(32.0, "°F", "°C")!!, 1e-12)
        assertEquals(212.0, MeasurementUnits.convert(100.0, "°C", "°F")!!, 1e-10)
        assertEquals(10.0, MeasurementUnits.convert(18.0, "°F", "°C", relative = true)!!, 1e-10)
        assertNull(MeasurementUnits.convert(1.0, "V", "A"))
        assertNull(MeasurementUnits.convert(Double.NaN, "V", "mV"))
        assertNull(MeasurementUnits.convert(null, "Ω", "kΩ"))
    }

    @Test fun chartKeepsRangeChangesAndOverloadGaps() {
        val history = listOf(sample(4000, 1.0, "MΩ", 6), sample(3000, null, "kΩ", 6),
            sample(2000, 500.0, "kΩ", 6), sample(1000, 250.0, "Ω", 6))
        val chart = MeasurementChart.from(history)!!
        assertEquals("MΩ", chart.unit)
        assertEquals(4, chart.samples.size)
        assertEquals(0.00025, chart.samples[0].value!!, 1e-12)
        assertEquals(0.5, chart.samples[1].value!!, 1e-12)
        assertNull(chart.samples[2].value)
        assertEquals(1.0, chart.samples[3].value!!, 1e-12)
        assertEquals("Ω", history.last().unit)
        assertEquals(250.0, history.last().value!!, 1e-12)
    }

    @Test fun equivalentVoltageAndCurrentModesButNotSpecialFunctions() {
        val dcV = sample(1000, 2.0, "V", 2, dc = true)
        val dcmV = sample(2000, 2000.0, "mV", 3, dc = true)
        assertTrue(dcV.compatibleWith(dcmV))
        assertTrue(sample(1, 1.0, "mA", 0x0E, dc = true).compatibleWith(sample(2, 0.001, "A", 0x10, dc = true)))
        assertFalse(dcV.compatibleWith(sample(2000, 2.0, "V", 0, ac = true)))
        assertFalse(dcV.compatibleWith(sample(2000, 0.7, "V", 8, dc = true)))
        assertFalse(sample(1, 10.0, "Ω", 6).compatibleWith(sample(2, 10.0, "Ω", 7)))
        assertFalse(dcV.compatibleWith(dcV.copy(isRel = true)))
        assertFalse(sample(1, 1.0, "V", null).compatibleWith(sample(2, 1000.0, "mV", null)))
    }

    @Test fun extremaPreserveHistoryAndResetOnTrueFunctionChange() {
        val first = sample(1, 250.0, "Ω", 6)
        var extrema = SeriesExtrema(MeasurementKey.from(first)).append(first)
        extrema = extrema.append(sample(2, 1.0, "kΩ", 6))
        extrema = extrema.append(sample(3, 0.0008, "MΩ", 6))
        assertEquals(0.25, extrema.minIn("kΩ")!!, 1e-12)
        assertEquals(1.0, extrema.maxIn("kΩ")!!, 1e-12)
        extrema = extrema.append(sample(4, 200.0, "Hz", 4))
        assertEquals(200.0, extrema.minIn("Hz")!!, 1e-12)
        assertEquals(200.0, extrema.maxIn("Hz")!!, 1e-12)
    }

    @Test fun alarmMaintainsThresholdUnitAcrossAutoRange() {
        val key = MeasurementKey.from(sample(1, 500.0, "Ω", 6))
        val alarm = AlarmRule(key, 500.0, 1500.0, true, true)
        assertEquals(AlarmStatus.NORMAL, alarm.evaluate(sample(2, 0.5, "kΩ", 6)))
        assertEquals(AlarmStatus.NORMAL, alarm.evaluate(sample(3, 1.5, "kΩ", 6)))
        assertEquals(AlarmStatus.ABOVE, alarm.evaluate(sample(4, 0.002, "MΩ", 6)))
        assertEquals(AlarmStatus.BELOW, alarm.evaluate(sample(5, 400.0, "Ω", 6)))
        assertEquals(AlarmStatus.MODE_MISMATCH, alarm.evaluate(sample(6, 20.0, "Ω", 7)))
    }

    @Test fun savedSegmentsKeepRawUnitsAndSeparateDifferentFunctions() {
        val values = listOf(sample(1, 500.0, "Ω", 6), sample(2, 1.0, "kΩ", 6),
            sample(3, 2.0, "V", 2, dc = true))
        val summary = SavedMeasurementSummary("test", RecordKind.SERIES, 5, values.size,
            values.map { it.unit }, 1, 3, "2 V")
        val record = SavedMeasurement(summary, values)
        assertEquals(listOf(2, 1), record.segments().map { it.size })
        assertEquals(listOf("Ω", "kΩ", "V"), record.readings.map { it.unit })
    }
}
