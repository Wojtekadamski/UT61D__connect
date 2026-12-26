package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.usb.Ch9329Report
import com.wadamski.ut61dconnect.usb.HidWriteFallback
import com.wadamski.ut61dconnect.usb.HidWriteFallback.Path
import org.junit.Assert.*
import org.junit.Test

class HidWriteFallbackTest {
    private val report = Ch9329Report.encode(byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 3, 0x5E, 1, 0xD9.toByte()))

    @Test fun normalInterruptRemainsPrimary() {
        val router = HidWriteFallback(true)
        val result = router.write(report) { path, bytes ->
            assertEquals(Path.INTERRUPT, path)
            assertArrayEquals(report, bytes)
            bytes.size
        }
        assertTrue(result.successful)
        assertEquals(Path.INTERRUPT, result.path)
        assertEquals(1, result.attempts.size)
    }

    @Test fun zeroByteInterruptFallsBackAndRemembersControl() {
        val router = HidWriteFallback(true)
        val result = router.write(report) { path, bytes ->
            assertArrayEquals(report, bytes)
            if (path == Path.INTERRUPT) 0 else bytes.size
        }
        assertEquals(listOf(0, 64), result.attempts.map { it.count })
        assertTrue(result.successful)
        assertEquals(Path.SET_REPORT, result.path)
        val next = router.write(report) { path, bytes ->
            assertEquals(Path.SET_REPORT, path)
            bytes.size
        }
        assertEquals(1, next.attempts.size)
    }

    @Test fun failedControlRetriesInterrupt() {
        val router = HidWriteFallback(true)
        router.write(report) { path, bytes -> if (path == Path.INTERRUPT) 0 else bytes.size }
        val result = router.write(report) { path, bytes -> if (path == Path.SET_REPORT) -1 else bytes.size }
        assertEquals(listOf(Path.SET_REPORT, Path.INTERRUPT), result.attempts.map { it.path })
        assertEquals(Path.INTERRUPT, result.path)
    }

    @Test fun partialAndNegativeAreNotSuccess() {
        val router = HidWriteFallback(true)
        val result = router.write(report) { path, _ -> if (path == Path.INTERRUPT) 32 else -1 }
        assertFalse(result.successful)
        assertNull(result.path)
        assertEquals(2, result.attempts.size)
        val next = router.write(report) { _, bytes -> bytes.size }
        assertTrue(next.successful)
        assertEquals(Path.INTERRUPT, next.path)
    }

    @Test fun controlOnlyDoesNotTryUnavailableEndpoint() {
        val result = HidWriteFallback(false).write(report) { path, _ ->
            assertEquals(Path.SET_REPORT, path)
            0
        }
        assertFalse(result.successful)
        assertEquals(1, result.attempts.size)
    }
}
