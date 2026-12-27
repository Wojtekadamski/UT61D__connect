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

    @Test fun highRateOptionsAndClockAreBounded() {
        assertEquals(200L,PollRate.TEST_5HZ.intervalMs)
        assertEquals(100L,PollRate.TEST_10HZ.intervalMs)
        assertEquals(PollRate.TEST_10HZ,PollRate.fromStored("TEST_10HZ"))
        val clock = PollClock()
        clock.attempted(1000)
        assertFalse(clock.due(1099,100))
        assertTrue(clock.due(1100,100))
        clock.attempted(1250)
        assertFalse(clock.due(1251,100))
    }

    @Test fun highRateBackoffOnlySlowsAndRecovers() {
        val guard = PollBackoff()
        assertEquals(100L,guard.interval(100,0))
        guard.sent(false)
        assertEquals(500L,guard.interval(100,100))
        guard.sent(false); guard.sent(false)
        assertEquals(1000L,guard.interval(200,100))
        assertEquals(333L,guard.interval(333,100))
        guard.sent(true)
        assertEquals(200L,guard.interval(200,0))
        assertEquals(500L,guard.interval(100,5000))
        assertEquals(1000L,guard.interval(200,10000))
        guard.reset()
        assertEquals(100L,guard.interval(100,0))
    }

    @Test fun rollingRequestRateUsesSuccessfulSendsOnly() {
        val tracker = ReceptionTracker(0)
        for (i in 0..49) tracker.poll(true,100L*i)
        tracker.poll(false,4999)
        val snapshot = tracker.snapshot(5000,ParserMetrics())
        assertEquals(9.8,snapshot.observedRequestsPerSecond!!,1e-9)
        assertEquals(50L,snapshot.requestsOk)
        assertEquals(1L,snapshot.requestsFailed)
        tracker.setPaused(true,5000)
        assertNull(tracker.snapshot(6000,ParserMetrics()).observedRequestsPerSecond)
    }

    @Test fun veryFastModesWaitForValidFrameOrBoundedTimeout() {
        assertEquals(67L,PollRate.TEST_15HZ.intervalMs)
        assertEquals(50L,PollRate.TEST_20HZ.intervalMs)
        val gate = FastPollGate()
        assertFalse(gate.waiting)
        gate.sent(1000)
        assertTrue(gate.waiting)
        assertEquals(150L,gate.remaining(1100))
        assertFalse(gate.expire(1249))
        assertTrue(runCatching { gate.sent(1100) }.isFailure)
        gate.validFrame()
        assertFalse(gate.waiting)
        gate.sent(1200)
        assertTrue(gate.expire(1450))
        assertFalse(gate.expire(1451))
        assertFalse(gate.waiting)
    }

    @Test fun frameWaitTimeoutsBackOffIndependentlyOfSuccessfulWrites() {
        val backoff = PollBackoff()
        backoff.sent(true)
        assertEquals(50L,backoff.interval(50,0))
        backoff.frameWaitExpired()
        backoff.sent(true)
        assertEquals(500L,backoff.interval(50,0))
        backoff.frameWaitExpired()
        backoff.frameWaitExpired()
        assertEquals(1000L,backoff.interval(67,100))
        backoff.validFrameSeen()
        assertEquals(67L,backoff.interval(67,0))
        backoff.frameWaitExpired()
        backoff.resetFrameWait()
        assertEquals(100L,backoff.interval(100,0))
        val tracker = ReceptionTracker(0)
        tracker.frameWaitExpired()
        assertEquals(1L,tracker.snapshot(999,ParserMetrics()).frameWaitTimeouts)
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
