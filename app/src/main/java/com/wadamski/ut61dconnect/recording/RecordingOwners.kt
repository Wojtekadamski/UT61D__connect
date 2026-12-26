package com.wadamski.ut61dconnect.recording

/** Lifecycle policy for the single process-local engine, called on the main thread. */
internal class RecordingOwners {
    var uiCount: Int = 0
        private set
    var serviceReserved: Boolean = false
        private set
    val canCleanup: Boolean get() = uiCount == 0 && !serviceReserved

    fun attachUi() { uiCount++ }
    fun detachUi(changingConfiguration: Boolean): Boolean {
        uiCount = (uiCount - 1).coerceAtLeast(0)
        return !changingConfiguration && canCleanup
    }
    fun reserveService(): Boolean {
        if (serviceReserved) return false
        serviceReserved = true
        return true
    }
    fun releaseService(): Boolean {
        serviceReserved = false
        return canCleanup
    }
}
