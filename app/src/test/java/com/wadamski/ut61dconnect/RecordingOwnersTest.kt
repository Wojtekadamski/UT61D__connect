package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.recording.RecordingOwners
import org.junit.Assert.*
import org.junit.Test

class RecordingOwnersTest {
    @Test fun activeReservationKeepsEngineAcrossUiDestruction() {
        val owners = RecordingOwners()
        owners.attachUi()
        assertTrue(owners.reserveService())
        assertFalse(owners.reserveService())
        assertFalse(owners.detachUi(false))
        assertFalse(owners.canCleanup)
        owners.attachUi()
        assertFalse(owners.releaseService())
        assertTrue(owners.detachUi(false))
    }

    @Test fun rotationDoesNotReleaseEngine() {
        val owners = RecordingOwners()
        owners.attachUi()
        assertFalse(owners.detachUi(true))
        owners.attachUi()
        assertTrue(owners.detachUi(false))
    }

    @Test fun serviceCompletionWithoutUiReleasesEngine() {
        val owners = RecordingOwners()
        owners.attachUi()
        assertTrue(owners.reserveService())
        assertFalse(owners.detachUi(false))
        assertTrue(owners.releaseService())
        assertTrue(owners.canCleanup)
    }
}
