package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.MeasurementCsv
import com.wadamski.ut61dconnect.storage.MeasurementStore
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.StringWriter

class MeasurementArchiveTest {
    @Rule @JvmField val folder = TemporaryFolder()

    private fun sample(time: Long, value: Double?, unit: String = "V", mode: Int = 2,
                       formatted: String = value?.toString() ?: "O.L") =
        Ut61dReading(value, formatted, unit, isDc = mode == 2, timestamp = time, measurementMode = mode,
            rawHex = "AB CD 10")

    @Test fun snapshotRoundTrip() {
        val dir = folder.newFolder()
        val r = sample(1234, 1.567).copy(isAutoRange = true, isLowBattery = true, isHold = true)
        val summary = MeasurementStore(dir).save(RecordKind.SNAPSHOT, listOf(r))
        val reopened = MeasurementStore(dir)
        assertEquals(listOf(summary), reopened.list())
        assertEquals(listOf(r), reopened.load(summary.id).readings)
    }

    @Test fun seriesPersistsAllRowsAndUnits() {
        val dir = folder.newFolder()
        val data = listOf(sample(1000,1.0), sample(2000,2.0), sample(3000,100.0,"Hz",4),
            sample(4000,null,"Ω",7), sample(5000,0.2,"Ω",7))
        val saved = MeasurementStore(dir).save(RecordKind.SERIES,data)
        val record = MeasurementStore(dir).load(saved.id)
        assertEquals(5, record.summary.count)
        assertEquals(listOf("V","Hz","Ω"), record.summary.units)
        assertEquals(data, record.readings)
        assertEquals(listOf(2,1,2), record.segments().map { it.size })
    }

    @Test fun savedGraphCanShowMoreThanLive100() {
        val data = (1..150).map { sample(it.toLong()*1000,it.toDouble()) }
        val s = MeasurementStore(folder.newFolder())
        val record = s.load(s.save(RecordKind.SERIES,data).id)
        val chart = MeasurementChart.from(record.readings.asReversed(), maxSamples = record.readings.size)!!
        assertEquals(150, chart.validCount)
        assertEquals(1000L, chart.startTime)
        assertEquals(150000L, chart.endTime)
    }

    @Test fun csvRetainsTimestampValueUnitAndOl() {
        val s = MeasurementStore(folder.newFolder())
        val data = listOf(sample(1000,1.25), sample(2000,null,"Ω",7))
        val record = s.load(s.save(RecordKind.SERIES,data).id)
        val out = StringWriter()
        MeasurementCsv.write(record,out)
        val lines = out.toString().lines()
        assertTrue(lines[0].startsWith("timestamp_utc,timestamp_ms,value,display,unit"))
        assertTrue(lines[1].startsWith("1970-01-01T00:00:01.000Z,1000,1.25,1.25,V,2"))
        assertTrue(lines[2].startsWith("1970-01-01T00:00:02.000Z,2000,,O.L,Ω,7"))
    }

    @Test fun csvEscapesQuotesAndDelimiters() {
        val s = MeasurementStore(folder.newFolder())
        val record = s.load(s.save(RecordKind.SNAPSHOT,listOf(sample(1000,1.0,formatted = "1,\"x\""))).id)
        val out = StringWriter()
        MeasurementCsv.write(record,out)
        assertTrue(out.toString().contains("\"1,\"\"x\"\"\""))
    }

    @Test fun independentRecordsAndDelete() {
        val s = MeasurementStore(folder.newFolder())
        val a = s.save(RecordKind.SNAPSHOT,listOf(sample(1000,1.0)))
        val b = s.save(RecordKind.SERIES,listOf(sample(2000,2.0)))
        assertNotEquals(a.id,b.id)
        assertTrue(s.delete(a.id))
        assertEquals(listOf(b.id),s.list().map { it.id })
    }

    @Test fun sessionDetailsPersistWithoutChangingRawArchive() {
        val dir = folder.newFolder()
        val store = MeasurementStore(dir)
        val data = listOf(sample(1000,1.0), sample(2000,2.0))
        val s = store.save(RecordKind.SERIES,data)
        val raw = java.io.File(dir, s.id + ".ut61")
        val before = raw.readText()
        val details = SessionDetails("Zasilacze", "Test A", "notatka", listOf(SessionMarker(2000,"zmiana")))
        store.updateDetails(s.id, details)
        val reopened = MeasurementStore(dir)
        assertEquals(details, reopened.list().single().details)
        assertEquals(details, reopened.load(s.id).summary.details)
        assertEquals(data, reopened.load(s.id).readings)
        assertEquals(before, raw.readText())
        val exported = StringWriter()
        reopened.writeJson(s.id, exported)
        val json = org.json.JSONObject(exported.toString())
        assertEquals("Zasilacze",json.getJSONObject("details").getString("project"))
        assertEquals(2,json.getJSONArray("readings").length())
        assertEquals("AB CD 10",json.getJSONArray("readings").getJSONObject(0).getString("hex"))
        assertTrue(reopened.delete(s.id))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun photoSidecarDoesNotChangeReadingsOrDetails() {
        val dir = folder.newFolder()
        val store = MeasurementStore(dir)
        val data = listOf(sample(1000,1.0))
        val s = store.save(RecordKind.SNAPSHOT,data)
        val details = SessionDetails("Projekt","Test","Opis")
        store.updateDetails(s.id,details)
        // The JVM store only accepts the bounded JPEG container; Android normalizes the pixels.
        val bytes = byteArrayOf(0xff.toByte(),0xd8.toByte(),1,2,0xff.toByte(),0xd9.toByte())
        assertNotNull(store.writePhoto(s.id,bytes).photoRevision)
        assertArrayEquals(bytes,MeasurementStore(dir).readPhoto(s.id))
        assertEquals(details,store.load(s.id).summary.details)
        assertEquals(data,store.load(s.id).readings)
        assertTrue(runCatching { store.writePhoto(s.id, byteArrayOf(1,2,3)) }.isFailure)
        assertArrayEquals(bytes,store.readPhoto(s.id))
        assertNull(store.deletePhoto(s.id).photoRevision)
        assertNull(store.readPhoto(s.id))
        assertEquals(data,store.load(s.id).readings)
        store.writePhoto(s.id,bytes)
        assertTrue(store.delete(s.id))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test fun markersMustReferToActualSamples() {
        val store = MeasurementStore(folder.newFolder())
        val s = store.save(RecordKind.SERIES, listOf(sample(1000,1.0), sample(3000,3.0)))
        val invalid = runCatching { store.updateDetails(s.id, SessionDetails(markers = listOf(SessionMarker(2000,"x")))) }
        assertTrue(invalid.isFailure)
        assertEquals(SessionDetails(),store.load(s.id).summary.details)
        val good = SessionDetails(markers = listOf(SessionMarker(3000," c "),SessionMarker(1000,"a")))
        assertEquals(listOf(SessionMarker(1000,"a"),SessionMarker(3000,"c")),store.updateDetails(s.id, good).details.markers)
        store.updateDetails(s.id, SessionDetails())
        assertTrue(store.load(s.id).summary.details.markers.isEmpty())
    }

    @Test fun continuityThresholdsAndMode() {
        assertNull(sample(1,1.0,"Ω",6).continuityStatus())
        assertEquals(ContinuityStatus.CLOSED,sample(1,0.0,"Ω",7).continuityStatus())
        assertEquals(ContinuityStatus.CLOSED,sample(1,49.9,"Ω",7).continuityStatus())
        assertEquals(ContinuityStatus.UNCERTAIN,sample(1,50.0,"Ω",7).continuityStatus())
        assertEquals(ContinuityStatus.UNCERTAIN,sample(1,69.9,"Ω",7).continuityStatus())
        assertEquals(ContinuityStatus.OPEN,sample(1,70.0,"Ω",7).continuityStatus())
        assertEquals(ContinuityStatus.OPEN,sample(1,null,"Ω",7).continuityStatus())
    }
}
