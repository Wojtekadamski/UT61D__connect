package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.AdvancedStatistics
import com.wadamski.ut61dconnect.model.Ut61dReading
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class AdvancedStatisticsTest {
    private fun sample(time: Long, value: Double?, unit: String = "V", hold: Boolean = false, ac: Boolean = false) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, isDc = !ac, isAc = ac,
            isHold = hold, timestamp = time, measurementMode = if (ac) 0 else 2)

    @Test fun quantilesAndPopulationDeviation() {
        val samples = (1..5).map { sample(it*1000L, it.toDouble()) }.reversed()
        val stats = AdvancedStatistics.analyze(samples, "V")
        val basic = stats.basic!!
        assertEquals(5, basic.count)
        assertEquals(1.0, basic.min, 1e-12)
        assertEquals(5.0, basic.max, 1e-12)
        assertEquals(3.0, basic.average, 1e-12)
        assertEquals(sqrt(2.0), basic.stdDev, 1e-12)
        assertEquals(1.2, stats.p05!!, 1e-12)
        assertEquals(2.0, stats.p25!!, 1e-12)
        assertEquals(3.0, stats.median!!, 1e-12)
        assertEquals(4.0, stats.p75!!, 1e-12)
        assertEquals(4.8, stats.p95!!, 1e-12)
        assertEquals(1.0, stats.trend!!.slopePerSecond, 1e-12)
        assertEquals(4000L, stats.durationMs)
    }

    @Test fun histogramBoundariesAndConstantValues() {
        val values = listOf(0.0, 1.0, 1.0, 2.0).mapIndexed { i, v -> sample(i*1000L,v) }
        val stats = AdvancedStatistics.analyze(values,"V")
        assertEquals(listOf(1,3),stats.histogram.map { it.count })
        assertEquals(0.0,stats.histogram.first().lower,0.0)
        assertEquals(2.0,stats.histogram.last().upper,0.0)
        assertEquals(4,stats.histogram.sumOf { it.count })
        val constant = AdvancedStatistics.analyze(List(8) { sample(it*1000L,3.0) },"V")
        assertEquals(1,constant.histogram.size)
        assertEquals(8,constant.histogram.single().count)
        assertEquals(3.0,constant.histogram.single().lower,0.0)
        assertEquals(3.0,constant.histogram.single().upper,0.0)
        assertEquals(0.0,constant.basic!!.stdDev,0.0)
    }

    @Test fun normalizesWithoutMutatingAndDoesNotInventValues() {
        val samples = listOf(
            sample(0,1000.0,"mV"), sample(1000,3.0,"V",hold=true),
            sample(2000,Double.NaN), sample(3000,null),
            sample(4000,5.0,ac=true), sample(5000,2.0))
        val stats = AdvancedStatistics.analyze(samples,"V")
        assertEquals(6,stats.totalCount)
        assertEquals(2,stats.basic!!.count)
        assertEquals(1,stats.heldCount)
        assertEquals(2,stats.invalidCount)
        assertEquals(1,stats.incompatibleCount)
        assertEquals(1.5,stats.median!!,1e-12)
        assertEquals(1000.0,samples.first().value!!,0.0)
        assertEquals("mV",samples.first().unit)
        assertNull(stats.trend)
    }

    @Test fun trendUsesRealTimeAndLatestContinuousRun() {
        val samples = listOf(
            sample(100,50.0), sample(200,-20.0), sample(6000,100.0),
            sample(7000,null), sample(8000,10.0), sample(8500,11.0), sample(10000,14.0))
        val stats = AdvancedStatistics.analyze(samples,"V")
        assertEquals(1,stats.gapCount)
        val trend = stats.trend!!
        assertEquals(3,trend.count)
        assertEquals(2000L,trend.durationMs)
        assertEquals(2.0,trend.slopePerSecond,1e-12)
    }

    @Test fun noNumericValuesOrInsufficientTimeSpan() {
        val empty = AdvancedStatistics.analyze(emptyList(),"V")
        assertNull(empty.basic)
        assertNull(empty.trend)
        assertTrue(empty.histogram.isEmpty())
        val invalid = AdvancedStatistics.analyze(listOf(sample(0,null),sample(1000,4.0,hold=true)), "V")
        assertEquals(2,invalid.totalCount)
        assertEquals(1,invalid.invalidCount)
        assertEquals(1,invalid.heldCount)
        assertNull(invalid.basic)
        assertNull(invalid.median)
        val duplicateTimes = AdvancedStatistics.analyze(listOf(sample(5000,1.0),sample(5000,2.0)),"V")
        assertEquals(1.5,duplicateTimes.median!!,0.0)
        assertNull(duplicateTimes.trend)
    }
}
