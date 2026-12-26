package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.storage.MeasurementStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.UUID

class RecordingCheckpointTest {
    @Rule @JvmField val folder = TemporaryFolder()
    private fun sample(time: Long, number: Double) = Ut61dReading(number,number.toString(),"V",
        timestamp=time,measurementMode=2,isDc=true,rawHex="AB CD")

    @Test fun interruptedRecordingRecoversOriginalSamplesAndDoesNotDuplicate() {
        val dir = folder.newFolder()
        val id = UUID.randomUUID().toString()
        val store = MeasurementStore(dir)
        val readings = listOf(sample(1000,1.0),sample(2000,2.0))
        store.beginCheckpoint(id)
        readings.forEach { store.appendCheckpoint(id,it) }
        assertTrue(store.list().isEmpty())
        val reopened = MeasurementStore(dir)
        val result = reopened.recoverCheckpoints()
        assertEquals(1,result.recovered)
        assertEquals(2,result.samples)
        assertEquals(0,result.failed)
        assertEquals(readings,reopened.load(id).readings)
        assertTrue(reopened.load(id).summary.recovered)
        assertEquals(0,reopened.recoverCheckpoints().recovered)
        assertEquals(1,reopened.list().size)
    }

    @Test fun tornTailRecoversOnlyCompletePrefix() {
        val dir = folder.newFolder()
        val store = MeasurementStore(dir)
        val id = UUID.randomUUID().toString()
        store.beginCheckpoint(id)
        store.appendCheckpoint(id,sample(1000,5.0))
        File(dir,"$id.ut61.pending-recording").appendText("{\"value\":")
        assertEquals(1,store.recoverCheckpoints().samples)
        assertEquals(listOf(sample(1000,5.0)),store.load(id).readings)
    }

    @Test fun normalFinishAndRetryUseStableIdAndKeepFullBuffer() {
        val dir = folder.newFolder()
        val store = MeasurementStore(dir)
        val id = UUID.randomUUID().toString()
        val all = listOf(sample(1000,1.0),sample(2000,2.0))
        store.beginCheckpoint(id)
        store.appendCheckpoint(id,all[0])
        val first = store.finishCheckpoint(id,all)
        assertEquals(first,store.finishCheckpoint(id,all))
        assertFalse(first.recovered)
        assertEquals(RecordKind.AUTO_SERIES,first.kind)
        assertEquals(all,store.load(id).readings)
        assertEquals(0,store.recoverCheckpoints().recovered)
        assertEquals(1,store.list().size)
    }

    @Test fun emptyAndMalformedJournalsAreHandledSeparately() {
        val dir = folder.newFolder()
        val store = MeasurementStore(dir)
        val empty = UUID.randomUUID().toString()
        val broken = UUID.randomUUID().toString()
        store.beginCheckpoint(empty)
        val brokenFile = File(dir,"$broken.ut61.pending-recording")
        brokenFile.writeText("broken")
        val result = store.recoverCheckpoints()
        assertEquals(0,result.recovered)
        assertEquals(1,result.failed)
        assertTrue(brokenFile.exists())
        assertFalse(File(dir,"$empty.ut61.pending-recording").exists())
    }
}
