package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class MeasurementReportTest {
    private fun sample(time: Long, value: Double?, unit: String = "V", mode: Int = 2,
        hold: Boolean = false) = Ut61dReading(value,value?.toString() ?: "O.L",unit,
            timestamp=time,measurementMode=mode,isDc=mode==2 || mode==3,isHold=hold)

    private fun record(data: List<Ut61dReading>,details: SessionDetails = SessionDetails()) =
        SavedMeasurement(SavedMeasurementSummary("test",RecordKind.SERIES,9999,data.size,
            data.map { it.unit }.distinct(),data.first().timestamp,data.last().timestamp,
            data.last().formattedValue,details),data)

    @Test fun segmentUsesCompatibleUnitsAndExcludesHoldAndOl() {
        val data = listOf(sample(1000,1.0),sample(2000,1500.0,"mV",3),sample(3000,9000.0,"mV",3,true),
            sample(4000,null,"mV",3),sample(5000,2000.0,"mV",3),sample(6000,100.0,"Hz",4))
        val r = record(data,SessionDetails(markers=listOf(SessionMarker(2000,"A"),SessionMarker(6000,"B"))))
        val report = MeasurementReport.from(r,0)
        assertEquals(2,report.segmentCount)
        assertEquals("mV",report.key.unit)
        assertEquals(3,report.statistics!!.count)
        assertEquals(1500.0,report.statistics!!.average,1e-9)
        assertEquals(1,report.holdCount)
        assertEquals(1,report.nonNumericCount)
        assertEquals(listOf(SessionMarker(2000,"A")),report.markers)
        assertEquals(1000.0,report.delta!!,1e-9)
        assertEquals(250.0,report.endpointRate!!,1e-9)
        assertEquals(5,report.chart!!.samples.size)
        assertEquals(1.0,r.readings.first().value!!,0.0)
        assertEquals("Hz",MeasurementReport.from(r,1).key.unit)
    }

    @Test fun invalidOnlyReportStillRetainsOriginalReading() {
        val original = sample(1000,null)
        val report = MeasurementReport.from(record(listOf(original)),0)
        assertEquals(listOf(original),report.original)
        assertNull(report.statistics)
        assertNull(report.chart)
        assertNull(report.delta)
        assertNull(report.endpointRate)
        assertEquals(1,report.nonNumericCount)
    }

    @Test fun rejectsUnknownSegment() {
        assertTrue(runCatching { MeasurementReport.from(record(listOf(sample(1000,1.0))),1) }.isFailure)
    }
}
