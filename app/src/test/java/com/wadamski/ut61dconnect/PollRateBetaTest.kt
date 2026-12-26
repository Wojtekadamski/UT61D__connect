package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class PollRateBetaTest {
    @Test fun defaultCadenceAndInvalidStoredValueRemainOneHz() {
        assertEquals(1000L,AppPreferences().pollRate.intervalMs)
        assertEquals(PollRate.NORMAL,PollRate.fromStored("invalid"))
        assertEquals(PollRate.FAST,PollRate.fromStored("FAST"))
    }

    @Test fun changingCadenceDoesNotCatchUpInBursts() {
        val clock = PollClock()
        assertTrue(clock.due(0,333))
        clock.attempted(0)
        assertFalse(clock.due(332,333))
        assertEquals(1L,clock.remaining(332,333))
        assertTrue(clock.due(333,333))
        clock.attempted(900)
        assertFalse(clock.due(901,333))
        assertFalse(clock.due(1399,500))
        assertTrue(clock.due(1400,500))
        clock.failed(2000)
        assertFalse(clock.due(2200,333))
        clock.reset()
        assertTrue(clock.due(2200,333))
    }

    @Test fun recordEveryFrameKeepsActualTimestampsAndRespectsLimit() {
        val session = TimedRecording(RecorderConfig(10,0),0,maxSamples=3)
        val times = listOf(100L,433L,766L)
        times.forEach { time ->
            assertTrue(session.accept(Ut61dReading(1.0,"1.0","V",timestamp=time,measurementMode=2),time))
        }
        assertTrue(session.full)
        assertFalse(session.accept(Ut61dReading(2.0,"2.0","V",timestamp=900,measurementMode=2),900))
        assertEquals(times,session.snapshot().map { it.timestamp })
    }

    @Test fun everyFrameStillStopsOnTime() {
        val session = TimedRecording(RecorderConfig(10,0),1000)
        val sample = Ut61dReading(1.0,"1.0","V",timestamp=1000,measurementMode=2)
        assertFalse(session.accept(sample,999))
        assertTrue(session.accept(sample,1000))
        assertFalse(session.accept(sample,11000))
        assertTrue(session.expired(11000))
        assertTrue(runCatching { RecorderConfig(10,-1) }.isFailure)
    }

    @Test fun rollingObservedRateCountsReceivedFramesAndResetsAfterPause() {
        val tracker = ReceptionTracker(0)
        for (i in 0..14) tracker.delivered(333L*i)
        assertEquals(2.8,tracker.snapshot(5000,ParserMetrics()).observedFramesPerSecond!!,1e-9)
        assertEquals(0.0,tracker.snapshot(10000,ParserMetrics()).observedFramesPerSecond!!,0.0)
        tracker.setPaused(true,10000)
        assertNull(tracker.snapshot(11000,ParserMetrics()).observedFramesPerSecond)
        tracker.setPaused(false,12000)
        assertNull(tracker.snapshot(12500,ParserMetrics()).observedFramesPerSecond)
    }
}
