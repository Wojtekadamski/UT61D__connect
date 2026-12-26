package com.wadamski.ut61dconnect.ui

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbDevice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.usb.UsbSerialManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class Ut61dUiState(
    val deviceList: List<UsbDeviceItem> = emptyList(),
    val selectedDeviceName: String? = null,
    val isConnected: Boolean = false,
    val baudRate: Int = 9600,
    val latestReading: Ut61dReading? = null,
    val readingHistory: List<Ut61dReading> = emptyList(),
    val minReading: Double? = null,
    val maxReading: Double? = null,
    val avgReading: Double? = null,
    val totalPackets: Long = 0,
    val logs: List<String> = emptyList(),
    val rawHexLogs: List<String> = emptyList()
)

class Ut61dViewModel(application: Application) : AndroidViewModel(application) {

    private val usbSerialManager = UsbSerialManager(application.applicationContext)

    private val _uiState = MutableStateFlow(Ut61dUiState())
    val uiState: StateFlow<Ut61dUiState> = _uiState.asStateFlow()

    init {
        scanDevices()

        viewModelScope.launch {
            usbSerialManager.isConnected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected) }
            }
        }

        viewModelScope.launch {
            usbSerialManager.readingsFlow.collect { reading ->
                onNewReading(reading)
            }
        }

        viewModelScope.launch {
            usbSerialManager.logsFlow.collect { logLine ->
                _uiState.update { state ->
                    val updated = (state.logs + logLine).takeLast(200)
                    state.copy(logs = updated)
                }
            }
        }

        viewModelScope.launch {
            usbSerialManager.rawHexFlow.collect { hexLine ->
                _uiState.update { state ->
                    val updated = (state.rawHexLogs + hexLine).takeLast(100)
                    state.copy(rawHexLogs = updated)
                }
            }
        }
    }

    fun scanDevices() {
        val devices = usbSerialManager.scanDevices()
        _uiState.update { state ->
            val selected = if (state.selectedDeviceName != null && devices.any { it.deviceName == state.selectedDeviceName }) {
                state.selectedDeviceName
            } else {
                devices.firstOrNull { it.isKnownWchOrUnitDevice }?.deviceName ?: devices.firstOrNull()?.deviceName
            }
            state.copy(deviceList = devices, selectedDeviceName = selected)
        }
    }

    fun selectDevice(deviceName: String) {
        _uiState.update { it.copy(selectedDeviceName = deviceName) }
    }

    fun setBaudRate(baudRate: Int) {
        _uiState.update { it.copy(baudRate = baudRate) }
        if (_uiState.value.isConnected) {
            connectSelectedDevice()
        }
    }

    fun connectSelectedDevice() {
        val deviceName = _uiState.value.selectedDeviceName ?: return
        val device = usbSerialManager.getUsbDevice(deviceName) ?: return
        val baudRate = _uiState.value.baudRate

        viewModelScope.launch {
            usbSerialManager.connect(device, baudRate)
        }
    }

    fun disconnect() {
        usbSerialManager.disconnect()
    }

    fun clearStats() {
        _uiState.update {
            it.copy(
                readingHistory = emptyList(),
                minReading = null,
                maxReading = null,
                avgReading = null,
                totalPackets = 0
            )
        }
    }

    fun clearLogs() {
        _uiState.update { it.copy(logs = emptyList(), rawHexLogs = emptyList()) }
    }

    private fun onNewReading(reading: Ut61dReading) {
        _uiState.update { state ->
            val newHistory = (listOf(reading) + state.readingHistory).take(100)
            val newTotal = state.totalPackets + 1

            var newMin = state.minReading
            var newMax = state.maxReading
            var newAvg = state.avgReading

            val numVal = reading.value
            if (numVal != null) {
                newMin = if (newMin == null) numVal else minOf(newMin, numVal)
                newMax = if (newMax == null) numVal else maxOf(newMax, numVal)

                val validValues = newHistory.mapNotNull { it.value }
                if (validValues.isNotEmpty()) {
                    newAvg = validValues.average()
                }
            }

            state.copy(
                latestReading = reading,
                readingHistory = newHistory,
                totalPackets = newTotal,
                minReading = newMin,
                maxReading = newMax,
                avgReading = newAvg
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        usbSerialManager.disconnect()
    }
}
