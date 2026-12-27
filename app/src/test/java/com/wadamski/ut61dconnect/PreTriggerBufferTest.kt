package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.MeasurementStore
import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.util.UUID

class PreTriggerBufferTest {
    @Rule @JvmField val folder = TemporaryFolder()

    private fun sample(time: Long, value: Double? = 1.0, unit: String = "V", mode: Int = 2,
                       ac: Boolean = false, hold: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isDc = !ac, isAc = ac,
            isHold = hold, timestamp = time, measurementMode = mode, rawHex = "RAW-$time")

    private val key = MeasurementKey.from(sample(0))

    @Test fun rollingWindowUsesMonotonicArrivalsAndKeepsRawFrames() {
        val buffer = PreTriggerBuffer(key, 3, 0)
        val old = sample(100_000, 1.0)
        val milliVolts = sample(110_000, 1002.0, "mV", 3)
        val invalid = sample(90_000, null) // wall clock correction; not the scheduling clock
        buffer.observe(old, 0)
        buffer.observe(milliVolts, 1500)
        buffer.observe(invalid, 2000)
        val event = sample(95_000, 5.0)
        assertEquals(listOf(milliVolts, invalid), buffer.snapshotBefore(event, 4000))
        assertEquals("RAW-110000", buffer.snapshotBefore(event,4000)[0].rawHex)
        assertEquals("mV", buffer.snapshotBefore(event,4000)[0].unit)
    }

    @Test fun intervalAndCapUseActualFramesWithoutInterpolation() {
        val buffer = PreTriggerBuffer(key, 60, 2, maxSamples = 2)
        buffer.observe(sample(100), 0)
        buffer.observe(sample(200), 1900)
        buffer.observe(sample(300), 2000)
        buffer.observe(sample(400), 4900)
        assertEquals(listOf(300L,400L), buffer.snapshotBefore(sample(500), 5000).map { it.timestamp })
    }

    @Test fun incompatibleReadingDisconnectResetAndGapClearOldData() {
        val buffer = PreTriggerBuffer(key, 20, 0)
        buffer.observe(sample(1),1000)
        buffer.observe(sample(2,unit="Hz",mode=8),2000)
        assertTrue(buffer.snapshotBefore(sample(3),3000).isEmpty())
        buffer.observe(sample(3),3000)
        assertTrue(buffer.snapshotBefore(sample(4),9001).isEmpty())
        buffer.observe(sample(4),9001)
        buffer.clear()
        assertTrue(buffer.snapshotBefore(sample(5),9100).isEmpty())
        buffer.observe(sample(5),9100)
        assertTrue(buffer.snapshotBefore(sample(6,ac=true),9200).isEmpty())
        buffer.observe(sample(7),9500)
        assertTrue(buffer.snapshotBefore(sample(8),9000).isEmpty())
    }

    @Test fun postTriggerDurationIsIndependentAndTriggerFrameAcceptedOnce() {
        val history = listOf(sample(100), sample(200))
        val session = TimedRecording(RecorderConfig(10,0), 300, maxSamples=4, precedingSamples=history)
        assertEquals(10,session.remainingSeconds(300))
        assertEquals(2, session.count)
        val event = sample(300,3.0)
        val after = sample(400,4.0)
        assertTrue(session.accept(event,300))
        assertTrue(session.accept(after,400))
        assertEquals(listOf(history[0],history[1],event,after), session.snapshot())
        assertTrue(session.full)
        assertFalse(session.accept(sample(500),500))
        assertFalse(session.expired(10_299))
        assertTrue(session.expired(10_300))
        assertThrows(IllegalArgumentException::class.java) {
            TimedRecording(RecorderConfig(10,0),300,maxSamples=2,precedingSamples=history)
        }
    }

    @Test fun checkpointAndArchivePreserveOrderAndActualAlarmMarker() {
        val storage = MeasurementStore(folder.newFolder())
        val id = UUID.randomUUID().toString()
        val rows = listOf(sample(100),sample(200),sample(300,4.0),sample(400))
        val trigger = RecorderTrigger(300L,2)
        storage.beginCheckpoint(id,trigger,rows.take(2))
        rows.drop(2).forEach { storage.appendCheckpoint(id,it) }
        val record = storage.finishCheckpoint(id,rows,trigger)
        assertEquals(100L,record.firstTime)
        assertEquals(400L,record.lastTime)
        val loaded = storage.load(id)
        assertEquals(rows,loaded.readings)
        assertEquals(listOf(300L),loaded.summary.details.markers.map { it.timestamp })
        assertEquals(loaded.summary.details.markers,storage.list().single().details.markers)
        assertEquals(0,storage.recoverCheckpoints().recovered)
    }

    @Test fun recoveryPreservesRealTriggerAndDoesNotInventOneInPartialJournal() {
        val storage = MeasurementStore(folder.newFolder())
        val rows = listOf(sample(100), sample(200), sample(300,4.0), sample(400))
        val trigger = RecorderTrigger(300L,2)
        val id = UUID.randomUUID().toString()
        storage.beginCheckpoint(id,trigger)
        rows.forEach { storage.appendCheckpoint(id,it) }
        val incomplete = UUID.randomUUID().toString()
        storage.beginCheckpoint(incomplete,trigger,rows.take(2))
        assertEquals(2,storage.recoverCheckpoints().recovered)
        assertEquals(rows,storage.load(id).readings)
        assertEquals(300L,storage.load(id).summary.details.markers.single().timestamp)
        assertTrue(storage.load(incomplete).summary.details.markers.isEmpty())
        assertEquals(rows.take(2),storage.load(incomplete).readings)
    }
}
