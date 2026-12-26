package com.wadamski.ut61dconnect.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object Current : UpdateState
    data class Available(val release: UpdateRelease, val compatible: Boolean) : UpdateState
    data class Downloading(val release: UpdateRelease, val percent: Int) : UpdateState
    data class Ready(val release: UpdateRelease, val file: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val client = UpdateClient(application)
    private val mutableState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state = mutableState.asStateFlow()
    val installedVersionName = client.installedVersionName
    private var lastCheckedChannel: Boolean? = null

    fun check(manual: Boolean = false, betaChannel: Boolean = false) {
        if (!manual && lastCheckedChannel == betaChannel) return
        if (mutableState.value is UpdateState.Checking || mutableState.value is UpdateState.Downloading) return
        lastCheckedChannel = betaChannel
        mutableState.value = UpdateState.Checking
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val release = client.fetchLatest(betaChannel)
                    if (!release.isNewerThan(client.installedVersionCode)) UpdateState.Current
                    else UpdateState.Available(release, client.canUpdate(release))
                }
                mutableState.value = result
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.value = UpdateState.Error(e.message ?: "Nie udało się sprawdzić aktualizacji.")
            }
        }
    }

    fun download() {
        val available = mutableState.value as? UpdateState.Available ?: return
        if (!available.compatible) return
        mutableState.value = UpdateState.Downloading(available.release, 0)
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    client.download(available.release) { percent ->
                        mutableState.value = UpdateState.Downloading(available.release, percent)
                    }
                }
                mutableState.value = UpdateState.Ready(available.release, file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                mutableState.value = UpdateState.Error(e.message ?: "Nie udało się pobrać aktualizacji.")
            }
        }
    }
}
