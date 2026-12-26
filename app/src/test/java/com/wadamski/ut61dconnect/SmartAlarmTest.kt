package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.AlarmEventCsv
import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter

class SmartAlarmTest {
    private fun reading(value: Double?, unit: String = "V", mode: Int = 2, hold: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isDc = true, isHold = hold, measurementMode = mode)
    private val key = MeasurementKey.from(reading(2.0))

    @Test fun upperAlarmReleasesOnlyPastHysteresis() {
        val tracker = AlarmTracker(AlarmRule(key, 1.0, 3.0, true, false, hysteresis = 0.2))
        assertEquals(AlarmStatus.ABOVE, tracker.observe(reading(3.1), 0))
        assertEquals(AlarmStatus.ABOVE, tracker.observe(reading(2.9), 1000))
        assertEquals(AlarmStatus.NORMAL, tracker.observe(reading(2.8), 2000))
        assertEquals(AlarmStatus.BELOW, tracker.observe(reading(0.9), 3000))
        assertEquals(AlarmStatus.BELOW, tracker.observe(reading(1.1), 4000))
        assertEquals(AlarmStatus.NORMAL, tracker.observe(reading(1.2), 5000))
    }

    @Test fun dwellRequiresContinuousActualReadings() {
        val t = AlarmTracker(AlarmRule(key, null, 3.0, true, false, dwellSeconds = 3))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(3.1), 0))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(3.2), 2000))
        assertEquals(AlarmStatus.ABOVE, t.observe(reading(3.3), 3000))
        assertFalse(shouldSignal(AlarmStatus.NORMAL, AlarmStatus.PENDING_ABOVE))
        assertTrue(shouldSignal(AlarmStatus.PENDING_ABOVE, AlarmStatus.ABOVE))
        assertFalse(shouldSignal(AlarmStatus.ABOVE, AlarmStatus.ABOVE))
    }

    @Test fun gapAndHoldResetDwell() {
        val t = AlarmTracker(AlarmRule(key, null, 3.0, true, false, dwellSeconds = 3))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(4.0), 0))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(4.0), 8000))
        assertEquals(AlarmStatus.WAITING, t.observe(reading(4.0, hold = true), 9000))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(4.0), 10000))
        assertEquals(AlarmStatus.MODE_MISMATCH, t.observe(reading(4.0, "V", 8), 11000))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(4.0), 12000))
        assertEquals(AlarmStatus.ABOVE, t.observe(reading(4000.0, "mV", 3), 15000))
    }

    @Test fun oppositeThresholdMustBeConfirmedAgain() {
        val t = AlarmTracker(AlarmRule(key, 1.0, 3.0, true, false, hysteresis = 0.2, dwellSeconds = 1))
        assertEquals(AlarmStatus.PENDING_ABOVE, t.observe(reading(4.0), 0))
        assertEquals(AlarmStatus.ABOVE, t.observe(reading(4.0), 1000))
        assertEquals(AlarmStatus.PENDING_BELOW, t.observe(reading(0.0), 2000))
        assertEquals(AlarmStatus.BELOW, t.observe(reading(0.0), 3000))
    }

    @Test fun invalidSettingsRejectedAndTriggerStored() {
        assertThrows(IllegalArgumentException::class.java) {
            AlarmRule(key, 1.0, 2.0, true, true, hysteresis = 0.9)
        }
        assertThrows(IllegalArgumentException::class.java) {
            AlarmRule(key, null, 2.0, true, true, dwellSeconds = 301)
        }
        val config = RecorderConfig(60, 2)
        assertEquals(config, AlarmRule(key, null, 2.0, true, true, triggerRecording = config).triggerRecording)
    }

    @Test fun journalCsvContainsTriggerAndChronologicalEvents() {
        val result = StringWriter()
        AlarmEventCsv.write(listOf(AlarmEvent(2000, AlarmStatus.NORMAL, 2.0, "V DC"),
            AlarmEvent(1000, AlarmStatus.ABOVE, 4.0, "V DC", true)), result)
        val rows = result.toString().lines()
        assertTrue(rows[1].contains("1000,ABOVE,4.0,\"V DC\",true"))
        assertTrue(rows[2].contains("2000,NORMAL,2.0,\"V DC\",false"))
    }
}
