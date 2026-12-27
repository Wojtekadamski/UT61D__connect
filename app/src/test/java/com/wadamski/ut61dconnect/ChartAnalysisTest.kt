package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.sqrt

class ChartAnalysisTest {
    private fun sample(time: Long, value: Double?) =
        Ut61dReading(value, value?.toString() ?: "OL", "V", isDc = true,
            timestamp = time, measurementMode = 2)

    @Test fun windowZoomPanAndClamp() {
        val domain = ChartWindow(1000, 11000)
        assertEquals(ChartWindow(6000, 11000), domain.latest(5000))
        val zoom = domain.zoom(2.0, 0.5, domain)
        assertEquals(ChartWindow(3500, 8500), zoom)
        assertEquals(ChartWindow(6000, 11000), zoom.pan(100.0, domain))
        assertEquals(ChartWindow(1000, 6000), zoom.pan(-100.0, domain))
        assertEquals(1000L, domain.zoom(1000.0, 0.5, domain).duration)
    }

    @Test fun zoomAndPanAvailabilityMatchesBounds() {
        val domain = ChartWindow(1000,11000)
        assertTrue(domain.canZoomIn(domain))
        assertFalse(domain.canZoomOut(domain))
        assertFalse(domain.canPanLeft(domain))
        assertFalse(domain.canPanRight(domain))
        val zoom = domain.zoom(2.0,0.5,domain)
        assertTrue(zoom.canZoomOut(domain))
        assertTrue(zoom.canPanLeft(domain))
        assertTrue(zoom.canPanRight(domain))
        assertEquals(domain,zoom.zoom(0.5,0.5,domain))
        val maximum = domain.zoom(1000.0,0.5,domain)
        assertFalse(maximum.canZoomIn(domain))
        assertTrue(maximum.canZoomOut(domain))
    }

    @Test fun cursorButtonsStepAcrossRealVisibleNumericFrames() {
        val chart = MeasurementChart.from(listOf(sample(5000,3.0),sample(4000,2.0),sample(2000,null),sample(1000,1.0)))!!
        assertEquals(1000L,chart.cursorStep(null,1)!!.timestamp)
        assertEquals(4000L,chart.cursorStep(1000,1)!!.timestamp)
        assertEquals(5000L,chart.cursorStep(4000,1)!!.timestamp)
        assertEquals(5000L,chart.cursorStep(5000,1)!!.timestamp)
        assertEquals(4000L,chart.cursorStep(5000,-1)!!.timestamp)
        val window = chart.windowed(ChartWindow(1500,4500))
        assertEquals(4000L,window.cursorStep(1000,1)!!.timestamp)
        assertNull(chart.windowed(ChartWindow(1500,3000)).cursorStep(null,1))
    }

    @Test fun visibleWindowKeepsRealTimestampsAndGaps() {
        val full = MeasurementChart.from(listOf(sample(10000, 9.0), sample(4000, 4.0),
            sample(2000, null), sample(1000, 1.0)))!!
        val visible = full.windowed(ChartWindow(1500, 4500))
        assertEquals(1500L, visible.startTime)
        assertEquals(4500L, visible.endTime)
        assertEquals(listOf(null, 4.0), visible.samples.map { it.value })
        val empty = full.windowed(ChartWindow(5000, 9000))
        assertTrue(empty.samples.isEmpty())
        assertEquals(5000L, empty.startTime)
    }

    @Test fun cursorHitChoosesVisibleLineAndKeepsSelectionOnTie() {
        assertTrue(pickCursorA(104f,100f,300f,false,24f))
        assertFalse(pickCursorA(290f,100f,300f,true,24f))
        assertTrue(pickCursorA(200f,100f,300f,true,24f))
        assertFalse(pickCursorA(90f,100f,100f,false,24f))
        assertTrue(pickCursorA(90f,100f,null,false,24f))
        assertFalse(pickCursorA(90f,null,null,false,24f))
    }

    @Test fun cursorSnapsToAvailableNumericFrame() {
        val chart = MeasurementChart.from(listOf(sample(5000, 3.0), sample(2000, null), sample(1000, 1.0)))!!
        assertEquals(1000L, chart.nearestNumeric(2000)!!.timestamp)
        assertEquals(5000L, chart.nearestNumeric(4700)!!.timestamp)
    }

    @Test fun calculatesPopulationStatisticsIgnoringInvalidReadings() {
        val stats = VisibleStatistics.from(listOf(sample(1, 1.0), sample(2, 2.0), sample(3, 3.0), sample(4, null)))!!
        assertEquals(3, stats.count)
        assertEquals(1.0, stats.min, 1e-12)
        assertEquals(3.0, stats.max, 1e-12)
        assertEquals(2.0, stats.average, 1e-12)
        assertEquals(sqrt(2.0 / 3), stats.stdDev, 1e-12)
        assertNull(VisibleStatistics.from(listOf(sample(1, null))))
    }

    @Test fun movingAverageRestartsAfterGapAndOverload() {
        val chart = MeasurementChart.from(listOf(sample(19000, 5.0), sample(18000, 3.0),
            sample(10000, 8.0), sample(3000, null), sample(2000, 3.0), sample(1000, 1.0)))!!
        assertEquals(listOf(1.0, 2.0, null, 8.0, 3.0, 4.0), chart.movingAverage(2))
    }

    @Test fun largerLiveWindowIsExplicitAndBounded() {
        val input = (5000 downTo 1).map { sample(it * 1000L, it.toDouble()) }
        val chart = MeasurementChart.from(input, MeasurementChart.MAX_LIVE_SAMPLES)!!
        assertEquals(3600, chart.samples.size)
        assertEquals(1_401_000L, chart.startTime)
        assertEquals(5_000_000L, chart.endTime)
    }
}
