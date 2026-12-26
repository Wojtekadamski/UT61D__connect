package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class SessionComparisonTest {
    private fun sample(time: Long, value: Double?, unit: String = "V", mode: Int = 2,
        ac: Boolean = false, dc: Boolean = true, rel: Boolean = false, hold: Boolean = false) =
        Ut61dReading(value,value?.toString() ?: "O.L",unit,isAc = ac,isDc = dc,isRel = rel,
            isHold = hold,timestamp = time,measurementMode = mode)

    @Test fun normalizesUnitsAndAlignsIndependentTimes() {
        val a = listOf(sample(1000,1.0),sample(2000,2.0))
        val b = listOf(sample(10000,1000.0,"mV",3),sample(14000,3000.0,"mV",3))
        val c = SessionComparison.create(a,b)
        assertEquals("V",c.key.unit)
        assertEquals(listOf(0L,1000L),c.a.samples.map { it.timestamp })
        assertEquals(listOf(0L,4000L),c.b.samples.map { it.timestamp })
        assertEquals(4000L,c.durationMs)
        assertEquals(2.0,c.b.stats.average,1e-12)
        assertEquals(1.5,c.a.stats.average,1e-12)
        assertEquals(1000.0,b.first().value!!,0.0)
    }

    @Test fun refusesDifferentModesAndRelativeMeasurements() {
        val a = listOf(sample(1000,1.0),sample(2000,2.0))
        val ac = listOf(sample(1000,1.0,mode=0,ac=true,dc=false),sample(2000,2.0,mode=0,ac=true,dc=false))
        val rel = a.map { it.copy(isRel=true) }
        val mixed = listOf(a.first(),a.last().copy(unit="Hz",measurementMode=4))
        for (incompatible in listOf(ac,rel,mixed)) assertTrue(runCatching { SessionComparison.create(a,incompatible) }.isFailure)
    }

    @Test fun preservesGapsAndExcludesHeldOrInvalidSamples() {
        val a = listOf(sample(1000,1.0),sample(2000,null),sample(3000,99.0,hold=true),sample(10000,3.0))
        val b = listOf(sample(5000,2.0),sample(6000,2.0))
        val c = SessionComparison.create(a,b)
        assertEquals(listOf(0L,1000L,2000L,9000L),c.a.samples.map { it.timestamp })
        assertEquals(listOf(1.0,null,null,3.0),c.a.samples.map { it.value })
        assertEquals(2,c.a.stats.count)
        assertEquals(2.0,c.a.stats.average,0.0)
        assertTrue(runCatching { SessionComparison.create(a.map { it.copy(isHold=true) },b) }.isFailure)
    }

    @Test fun temperatureOffsetIsApplied() {
        val a = listOf(sample(1000,0.0,"°C",0x0A,dc=false),sample(2000,100.0,"°C",0x0A,dc=false))
        val b = listOf(sample(3000,32.0,"°F",0x0B,dc=false),sample(4000,212.0,"°F",0x0B,dc=false))
        val comparison = SessionComparison.create(a,b)
        assertEquals(50.0,comparison.b.stats.average,1e-9)
        assertEquals(100.0,comparison.b.stats.max,1e-9)
    }
}
