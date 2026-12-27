package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.ProfileCodec
import org.junit.Assert.*
import org.junit.Test

class ProfileAndStabilityTest {
    private fun sample(time: Long, value: Double?, unit: String = "V", mode: Int = 2, hold: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isDc = true, isHold = hold,
            timestamp = time, measurementMode = mode)
    private val key = MeasurementKey.from(sample(0, 1.0))

    @Test fun profileRoundTripPreservesAllParametersWithoutArming() {
        val recorder = RecorderConfig(600, 5)
        val alarm = AlarmRule(key, 1.0, 4.0, true, false, 0.1, 3, RecorderConfig(60, 2), stopRecordingOnReturn = true, preTriggerSeconds = 120)
        val profile = MeasurementProfile("p1", "Bateria", alarm, recorder, StabilityConfig(key, 10, 0.02))
        assertEquals(listOf(profile), ProfileCodec.decode(ProfileCodec.encode(listOf(profile))))
        val withoutAlarm = MeasurementProfile("p2", "Rejestracja", null, recorder)
        assertEquals(listOf(withoutAlarm), ProfileCodec.decode(ProfileCodec.encode(listOf(withoutAlarm))))
    }

    @Test fun profilesWithoutBufferDefaultToZero() {
        val old = MeasurementProfile("p1","Stary profil",AlarmRule(key,1.0,4.0,true,false,
            triggerRecording = RecorderConfig(60,1)),RecorderConfig(60,1))
        val oldJson = ProfileCodec.encode(listOf(old)).replace(",\"preTriggerSeconds\":0","")
        assertEquals(listOf(old),ProfileCodec.decode(oldJson))
        assertThrows(IllegalArgumentException::class.java) { old.alarm!!.copy(preTriggerSeconds = 301) }
        assertThrows(IllegalArgumentException::class.java) { old.alarm!!.copy(triggerRecording = null, preTriggerSeconds = 30) }
    }

    @Test fun corruptProfilesAreIgnored() {
        assertTrue(ProfileCodec.decode("garbage").isEmpty())
        assertTrue(ProfileCodec.decode("[{}]").isEmpty())
    }

    @Test fun stableOnlyAfterFullWindowWithActualReadings() {
        val config = StabilityConfig(key, 3, 0.02)
        val samples = listOf(sample(4000, 1.01), sample(3000, 1.00), sample(2000, 1.01), sample(1000, 1.005))
        assertEquals(StabilityStatus.WAITING, config.evaluate(samples.take(2)).status)
        val result = config.evaluate(samples)
        assertEquals(StabilityStatus.STABLE, result.status)
        assertEquals(4, result.count)
        assertEquals(0.01, result.spread!!, 1e-10)
    }

    @Test fun instabilityAndUnitConversion() {
        val config = StabilityConfig(key, 3, 0.02)
        val samples = listOf(sample(4000, 1.0), sample(3000, 1020.0, "mV", 3),
            sample(2000, 1050.0, "mV", 3), sample(1000, 1.0))
        assertEquals(StabilityStatus.UNSTABLE, config.evaluate(samples).status)
        assertEquals(0.05, config.evaluate(samples).spread!!, 1e-10)
    }

    @Test fun gapsHoldOverloadAndOtherModesCannotConfirmStability() {
        val config = StabilityConfig(key, 10, 0.1)
        assertEquals(StabilityStatus.MODE_MISMATCH, config.evaluate(listOf(sample(11000, 1.0, "Ω", 6))).status)
        assertEquals(StabilityStatus.INVALID, config.evaluate(listOf(sample(11000, null))).status)
        assertEquals(StabilityStatus.INVALID, config.evaluate(listOf(sample(11000, 1.0, hold = true))).status)
        assertEquals(StabilityStatus.INVALID, config.evaluate(listOf(sample(11000, 1.0), sample(4000, 1.0), sample(1000, 1.0))).status)
    }
}
