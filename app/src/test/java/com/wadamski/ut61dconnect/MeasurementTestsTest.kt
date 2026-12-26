package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class MeasurementTestsTest {
    private fun sample(time: Long, value: Double?, unit: String = "Ω", mode: Int = 6, hold: Boolean = false, rel: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isHold = hold, isRel = rel,
            timestamp = time, measurementMode = mode)
    private val key = MeasurementKey.from(sample(0, 100.0))

    @Test fun passFailPercentHandlesBoundariesAndAutoRange() {
        val test = PassFailConfig(key, 100.0, 5.0, true)
        assertEquals(95.0, test.lower, 1e-12)
        assertEquals(105.0, test.upper, 1e-12)
        assertEquals(PassFailStatus.PASS, test.evaluate(sample(1, 0.095, "kΩ")).status)
        assertEquals(PassFailStatus.PASS, test.evaluate(sample(1, 105.0)).status)
        assertEquals(PassFailStatus.FAIL_HIGH, test.evaluate(sample(1, 106.0)).status)
        assertEquals(PassFailStatus.FAIL_LOW, test.evaluate(sample(1, 94.0)).status)
        assertEquals(PassFailStatus.WAITING, test.evaluate(sample(1, null)).status)
        assertEquals(PassFailStatus.WAITING, test.evaluate(sample(1, 100.0, hold = true)).status)
        assertEquals(PassFailStatus.MODE_MISMATCH, test.evaluate(sample(1, 100.0, mode = 7)).status)
    }

    @Test fun absoluteToleranceAndNegativeNominal() {
        val negative = PassFailConfig(key, -100.0, 10.0, true)
        assertEquals(-110.0, negative.lower, 1e-12)
        assertEquals(-90.0, negative.upper, 1e-12)
        assertEquals(PassFailStatus.PASS, negative.evaluate(sample(1, -95.0)).status)
        assertThrows(IllegalArgumentException::class.java) { PassFailConfig(key, 0.0, 10.0, true) }
        assertEquals(PassFailStatus.PASS, PassFailConfig(key, 0.0, 1.0, false).evaluate(sample(1, 0.5)).status)
    }

    @Test fun autoCaptureNeedsNewFullWindowAndFiresOnlyOnce() {
        val session = AutoCaptureSession(AutoCaptureConfig(StabilityConfig(key, 3, 0.2), true, true))
        assertNull(session.offer(sample(1000, 100.0))!!.captured)
        assertNull(session.offer(sample(2000, 100.1))!!.captured)
        assertNull(session.offer(sample(3000, 100.0))!!.captured)
        val actual = sample(4000, 100.0)
        assertEquals(actual, session.offer(actual)!!.captured)
        assertNull(session.offer(sample(5000, 100.0)))
    }

    @Test fun autoCaptureDoesNotUseOverloadOrShortWindow() {
        val session = AutoCaptureSession(AutoCaptureConfig(StabilityConfig(key, 3, 1.0), false, true))
        session.offer(sample(0, 10.0))
        session.offer(sample(1000, null))
        assertNull(session.offer(sample(2000, 10.0))!!.captured)
        assertNull(session.offer(sample(3000, 10.0))!!.captured)
        assertNull(session.offer(sample(4000, 10.0))!!.captured)
        assertNotNull(session.offer(sample(5000, 10.0))!!.captured)
    }

    @Test fun referenceSubtractsAndReportsPercentWithoutChangingRawFrame() {
        val reference = ReferenceMeasurement(key, 100.0)
        val original = sample(1000, 0.11, "kΩ")
        val diff = reference.difference(original)!!
        assertEquals(110.0, diff.current, 1e-10)
        assertEquals(10.0, diff.delta, 1e-10)
        assertEquals(10.0, diff.percent!!, 1e-10)
        assertEquals(0.11, original.value!!, 1e-12)
        assertEquals("kΩ", original.unit)
        assertNull(reference.difference(sample(1, 100.0, rel = true)))
        assertNull(ReferenceMeasurement(key, 0.0).difference(sample(1, 1.0))!!.percent)
        assertThrows(IllegalArgumentException::class.java) { ReferenceMeasurement(key.copy(relative = true), 1.0) }
    }
}
