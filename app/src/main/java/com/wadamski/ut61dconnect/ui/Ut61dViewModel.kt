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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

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
            while (isActive) {
                delay(500)
                _uiState.update { state ->
                    if (state.latestReading != null &&
                        System.currentTimeMillis() - state.latestReading.timestamp > 5000
                    ) state.copy(latestReading = null) else state
                }
            }
        }

        viewModelScope.launch {
            usbSerialManager.isConnected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected, latestReading = if (connected) it.latestReading else null) }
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
            val hid = devices.firstOrNull { it.deviceName == selected }?.let {
                UsbSerialManager.isCh9329(it.vendorId, it.productId)
            } == true
            state.copy(deviceList = devices, selectedDeviceName = selected, baudRate = if (hid) 9600 else state.baudRate)
        }
    }

    fun selectDevice(deviceName: String) {
        if (_uiState.value.selectedDeviceName != deviceName && _uiState.value.isConnected) disconnect()
        _uiState.update { state ->
            val hid = state.deviceList.firstOrNull { it.deviceName == deviceName }?.let {
                UsbSerialManager.isCh9329(it.vendorId, it.productId)
            } == true
            state.copy(selectedDeviceName = deviceName, baudRate = if (hid) 9600 else state.baudRate)
        }
    }

    fun setBaudRate(baudRate: Int) {
        _uiState.update { it.copy(baudRate = baudRate) }
        if (_uiState.value.isConnected) {
            connectSelectedDevice()
        }
    }

    fun connectSelectedDevice(requestedName: String? = null) {
        val deviceName = _uiState.value.selectedDeviceName ?: return
        if (requestedName != null && requestedName != deviceName) return
        val device = usbSerialManager.getUsbDevice(deviceName) ?: return
        val baudRate = _uiState.value.baudRate

        clearStats()
        _uiState.update { it.copy(latestReading = null) }
        usbSerialManager.connect(device, baudRate)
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
            val previous = state.readingHistory.firstOrNull()
            val sameMode = previous == null ||
                (previous.measurementMode == reading.measurementMode && previous.unit == reading.unit &&
                    previous.isAc == reading.isAc && previous.isDc == reading.isDc)
            val history = if (sameMode) state.readingHistory else emptyList()
            val newHistory = (listOf(reading) + history).take(100)
            val newTotal = state.totalPackets + 1

            var newMin = if (sameMode) state.minReading else null
            var newMax = if (sameMode) state.maxReading else null

            val numVal = reading.value
            if (numVal != null) {
                newMin = if (newMin == null) numVal else minOf(newMin, numVal)
                newMax = if (newMax == null) numVal else maxOf(newMax, numVal)

            }
            // Average is over the bounded 100-reading history.
            val newAvg = newHistory.mapNotNull { it.value }.takeIf { it.isNotEmpty() }?.average()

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
        usbSerialManager.close()
        super.onCleared()
    }
}
