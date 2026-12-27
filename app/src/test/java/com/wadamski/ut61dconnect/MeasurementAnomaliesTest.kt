package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import org.junit.Assert.*
import org.junit.Test

class MeasurementAnomaliesTest {
    private fun sample(index: Int, value: Double?, unit: String = "°C", mode: Int = 0x0A) =
        Ut61dReading(value, value?.toString() ?: "OL", unit, timestamp = index * 1000L, measurementMode = mode)

    @Test fun flagsIsolatedSpikeWithoutModifyingRawSamples() {
        val samples = listOf(20.0, 20.1, 20.0, 110.0, 20.0, 20.1, 20.0)
            .mapIndexed { index, value -> sample(index, value) }
        val copy = samples.toList()
        val report = MeasurementAnomalies.from(samples.reversed())
        assertEquals(1, report.spikeCount)
        val event = report.events.single()
        assertEquals(AnomalyKind.SPIKE, event.kind)
        assertEquals(3000L, event.timestamp)
        assertEquals(110.0, event.value!!, 1e-12)
        assertEquals(20.0, event.reference!!, 1e-12)
        assertEquals(copy, samples)
    }

    @Test fun normalJitterAndSustainedChangesNotIsolatedSpikes() {
        val jitter = listOf(20.0, 20.1, 20.0, 20.1, 20.0, 20.1, 20.0)
            .mapIndexed { index, value -> sample(index, value) }
        val step = listOf(20.0, 20.0, 20.0, 110.0, 110.0, 110.0, 110.0)
            .mapIndexed { index, value -> sample(index, value) }
        assertEquals(0, MeasurementAnomalies.from(jitter).spikeCount)
        assertEquals(0, MeasurementAnomalies.from(step).spikeCount)
    }

    @Test fun normalAutorangeAndFunctionChangeDoNotCauseSpikes() {
        val readings = listOf(
            sample(0, 1.0, "V", 2), sample(1, 1.0, "V", 2), sample(2, 1.0, "V", 2),
            sample(3, 1000.0, "mV", 3), sample(4, 1.0, "V", 2), sample(5, 1.0, "V", 2),
            sample(6, 100.0, "Hz", 4), sample(7, 1.0, "V", 2), sample(8, 1.0, "V", 2)
        )
        assertEquals(0, MeasurementAnomalies.from(readings).spikeCount)
    }

    @Test fun gapsAndNonNumericStatesAreReportedWithoutClaimingErrors() {
        val samples = listOf(sample(0, 1.0), sample(1, null), sample(6, 2.0),
            sample(7, null, "NCV", 0x14))
        val report = MeasurementAnomalies.from(samples)
        assertEquals(1, report.gapCount)
        assertEquals(1, report.nonNumericCount)
        assertEquals(0, report.spikeCount)
        val gap = report.events.first { it.kind == AnomalyKind.GAP }
        assertEquals(5000L, gap.durationMillis)
    }

    @Test fun noSpikeAcrossHoldGapOrMissingSample() {
        val samples = (0..6).map { sample(it, if (it == 3) 110.0 else 20.0) }
        assertEquals(0, MeasurementAnomalies.from(samples.map {
            if (it.timestamp == 4000L) it.copy(isHold = true) else it
        }).spikeCount)
        assertEquals(0, MeasurementAnomalies.from(samples.map {
            if (it.timestamp == 4000L) it.copy(value = null) else it
        }).spikeCount)
        assertEquals(0, MeasurementAnomalies.from(samples.map {
            if (it.timestamp >= 4000L) it.copy(timestamp = it.timestamp + 5000L) else it
        }).spikeCount)
    }

    @Test fun analysisAndEventHistoryBounded() {
        val input = (0..MeasurementAnomalies.MAX_SAMPLES).map { sample(it, null) }
        val report = MeasurementAnomalies.from(input)
        assertEquals(MeasurementAnomalies.MAX_SAMPLES, report.samplesAnalyzed)
        assertEquals(1, report.samplesOmitted)
        assertEquals(report.samplesAnalyzed, report.nonNumericCount)
        assertEquals(MeasurementAnomalies.MAX_EVENTS, report.events.size)
        assertEquals(input.last().timestamp, report.events.first().timestamp)
    }
}
