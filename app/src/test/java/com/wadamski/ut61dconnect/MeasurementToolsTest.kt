package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.MeasurementStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class MeasurementToolsTest {
    @Rule @JvmField val folder = TemporaryFolder()

    private fun reading(value: Double?, unit: String = "V", ac: Boolean = false, hold: Boolean = false, timestamp: Long = 100L) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isAc = ac, isDc = !ac, isHold = hold,
            timestamp = timestamp, measurementMode = 1)

    @Test fun thresholdBoundariesAndModeChanges() {
        val key = MeasurementKey.from(reading(2.0))
        val rule = AlarmRule(key, 1.0, 3.0, true, true)
        assertEquals(AlarmStatus.NORMAL, rule.evaluate(reading(1.0)))
        assertEquals(AlarmStatus.NORMAL, rule.evaluate(reading(3.0)))
        assertEquals(AlarmStatus.BELOW, rule.evaluate(reading(0.9)))
        assertEquals(AlarmStatus.ABOVE, rule.evaluate(reading(3.1)))
        assertEquals(AlarmStatus.BELOW, rule.evaluate(reading(3.1, "mV")))
        assertEquals(AlarmStatus.ABOVE, rule.evaluate(reading(3100.0, "mV")))
        assertEquals(AlarmStatus.NORMAL, rule.evaluate(reading(1000.0, "mV")))
        assertEquals(AlarmStatus.MODE_MISMATCH, rule.evaluate(reading(3.1, "Hz")))
        assertEquals(AlarmStatus.MODE_MISMATCH, rule.evaluate(reading(3.1, ac = true)))
        assertEquals(AlarmStatus.WAITING, rule.evaluate(reading(null)))
        assertEquals(AlarmStatus.WAITING, rule.evaluate(reading(4.0, hold = true)))
        assertEquals(AlarmStatus.WAITING, rule.evaluate(null))
    }

    @Test fun alarmOnlySignalsOnEntry() {
        assertTrue(shouldSignal(AlarmStatus.NORMAL, AlarmStatus.ABOVE))
        assertFalse(shouldSignal(AlarmStatus.ABOVE, AlarmStatus.ABOVE))
        assertFalse(shouldSignal(AlarmStatus.ABOVE, AlarmStatus.NORMAL))
        assertFalse(shouldSignal(AlarmStatus.NORMAL, AlarmStatus.WAITING))
        assertTrue(shouldSignal(AlarmStatus.ABOVE, AlarmStatus.BELOW))
    }

    @Test fun alarmAllowsSingleThresholdButRejectsInvalid() {
        val key = MeasurementKey.from(reading(2.0))
        assertEquals(AlarmStatus.ABOVE, AlarmRule(key, null, 2.0, false, false).evaluate(reading(3.0)))
        assertThrows(IllegalArgumentException::class.java) { AlarmRule(key, 3.0, 2.0, true, false) }
        assertThrows(IllegalArgumentException::class.java) { AlarmRule(key, null, null, true, false) }
        assertThrows(IllegalArgumentException::class.java) { AlarmRule(key, Double.NaN, 2.0, true, false) }
    }

    @Test fun recorderSamplesOnlyReceivedFramesAndEndsOnTime() {
        val session = TimedRecording(RecorderConfig(10, 2), 1000)
        assertTrue(session.accept(reading(1.0, timestamp = 200), 1100))
        assertFalse(session.accept(reading(2.0), 3000))
        assertTrue(session.accept(reading(3.0, timestamp = 300), 3200))
        // No fabricated frames for the six-second gap.
        assertTrue(session.accept(reading(4.0, timestamp = 400), 9100))
        assertFalse(session.accept(reading(5.0), 11000))
        assertTrue(session.expired(11000))
        assertEquals(0, session.remainingSeconds(11000))
        assertEquals(listOf(1.0, 3.0, 4.0), session.snapshot().map { it.value })
        assertEquals(listOf(200L, 300L, 400L), session.snapshot().map { it.timestamp })
    }

    @Test fun recorderUsesBoundedBuffer() {
        val session = TimedRecording(RecorderConfig(60, 1), 0, maxSamples = 2)
        assertTrue(session.accept(reading(1.0), 0))
        assertTrue(session.accept(reading(2.0), 1000))
        assertTrue(session.full)
        assertFalse(session.accept(reading(3.0), 2000))
    }

    @Test fun automaticRecordingPreservedAsDistinctArchiveType() {
        val store = MeasurementStore(folder.newFolder())
        val summary = store.save(RecordKind.AUTO_SERIES, listOf(reading(1.0), reading(2.0)))
        assertEquals("Rejestracja automatyczna", summary.title)
        val loaded = store.load(summary.id)
        assertEquals(RecordKind.AUTO_SERIES, loaded.summary.kind)
        assertEquals(listOf(1.0, 2.0), loaded.readings.map { it.value })
    }
}
