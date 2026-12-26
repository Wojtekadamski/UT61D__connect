package com.wadamski.ut61dconnect

import android.app.Application
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.wadamski.ut61dconnect.model.RecorderPhase
import com.wadamski.ut61dconnect.recording.RecordingOwners
import com.wadamski.ut61dconnect.ui.Ut61dViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

/** Main-thread owner of the single USB/measurement engine. Both UI and recording
 * service use this store; an Activity recreation cannot close a running session. */
class Ut61dApplication : Application() {
    private val store = ViewModelStore()
    private var model: Ut61dViewModel? = null
    private val owners = RecordingOwners()
    private var cleanup: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val session: Ut61dViewModel
        get() = model ?: ViewModelProvider(store,ViewModelProvider.AndroidViewModelFactory.getInstance(this)).get(Ut61dViewModel::class.java).also { model = it }

    fun attachUi() {
        owners.attachUi()
        cleanup?.cancel()
    }

    fun detachUi(changingConfiguration: Boolean) {
        if (owners.detachUi(changingConfiguration)) cleanupIfUnused()
    }

    fun reserveRecordingService(): Boolean {
        if (owners.serviceReserved || !session.prepareBackgroundRecording()) return false
        owners.reserveService()
        cleanup?.cancel()
        return true
    }

    fun hasRecordingReservation() = owners.serviceReserved

    fun releaseRecordingService() {
        val unused = owners.releaseService()
        model?.backgroundStopped()
        if (unused) cleanupIfUnused()
    }

    private fun cleanupIfUnused() {
        if (!owners.canCleanup) return
        val current = model ?: return
        cleanup?.cancel()
        // Stop acquisition but give the existing save pipeline time to finish.
        current.disconnect()
        cleanup = scope.launch {
            val state = current.uiState.first { !it.saving && !it.recorder.active &&
                (!it.recorder.pending || it.recorder.phase == RecorderPhase.ERROR) && !it.autoCapture.pending }
            // Keep a failed in-memory recording for retry if the user reopens the app.
            if (owners.canCleanup && state.recorder.phase != RecorderPhase.ERROR) {
                store.clear()
                model = null
            }
        }
    }
}
