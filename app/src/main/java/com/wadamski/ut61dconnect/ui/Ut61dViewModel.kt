package com.wadamski.ut61dconnect.ui

import android.app.Application
import android.content.Context
import android.hardware.usb.UsbDevice
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.SavedMeasurement
import com.wadamski.ut61dconnect.model.SavedMeasurementSummary
import com.wadamski.ut61dconnect.storage.MeasurementCsv
import com.wadamski.ut61dconnect.storage.MeasurementStore
import com.wadamski.ut61dconnect.storage.MeasurementPng
import com.wadamski.ut61dconnect.model.MeasurementChart
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException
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
    val rawHexLogs: List<String> = emptyList(),
    val measurementPaused: Boolean = false,
    val captureCount: Int = 0,
    val savedRecords: List<SavedMeasurementSummary> = emptyList(),
    val openedRecord: SavedMeasurement? = null,
    val saving: Boolean = false,
    val notice: String? = null
)

class Ut61dViewModel(application: Application) : AndroidViewModel(application) {

    private val usbSerialManager = UsbSerialManager(application.applicationContext)
    private val measurementStore = MeasurementStore(File(application.filesDir, "measurements"))
    // Access only from the ViewModel's main coroutine. A save takes an immutable copy.
    private val capture = ArrayList<Ut61dReading>()
    private var openJob: Job? = null

    private val _uiState = MutableStateFlow(Ut61dUiState())
    val uiState: StateFlow<Ut61dUiState> = _uiState.asStateFlow()

    init {
        scanDevices()
        refreshArchive()
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                _uiState.update { state ->
                    if (!state.measurementPaused && state.latestReading != null &&
                        System.currentTimeMillis() - state.latestReading.timestamp > 5000
                    ) state.copy(latestReading = null) else state
                }
            }
        }

        viewModelScope.launch {
            usbSerialManager.isConnected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected,
                    latestReading = if (connected) it.latestReading else null,
                    measurementPaused = if (connected) it.measurementPaused else false) }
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

        clearStats(resetCapture = false)
        _uiState.update { it.copy(latestReading = null, measurementPaused = false) }
        usbSerialManager.connect(device, baudRate)
    }

    fun disconnect() {
        usbSerialManager.disconnect()
    }

    fun clearStats(resetCapture: Boolean = true) {
        if (resetCapture) capture.clear()
        _uiState.update {
            it.copy(
                captureCount = capture.size,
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
        if (_uiState.value.measurementPaused || !_uiState.value.isConnected) return
        if (capture.size < MeasurementStore.MAX_CAPTURE) capture.add(reading)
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
                captureCount = capture.size,
                readingHistory = newHistory,
                totalPackets = newTotal,
                minReading = newMin,
                maxReading = newMax,
                avgReading = newAvg
            )
        }
    }

    fun toggleMeasurementPause() {
        val state = _uiState.value
        if (!state.isConnected) return
        val paused = !state.measurementPaused
        _uiState.update { it.copy(measurementPaused = paused, latestReading = if (paused) it.latestReading else null) }
        usbSerialManager.setMeasurementsPaused(paused)
    }

    private fun refreshArchive() {
        viewModelScope.launch {
            val records = withContext(Dispatchers.IO) { measurementStore.list() }
            _uiState.update { it.copy(savedRecords = records) }
        }
    }

    fun saveSnapshot() {
        val reading = _uiState.value.latestReading ?: capture.lastOrNull() ?: return
        save(RecordKind.SNAPSHOT, listOf(reading))
    }

    fun saveSeries() {
        if (capture.isEmpty()) return
        save(RecordKind.SERIES, capture.toList())
    }

    private fun save(kind: RecordKind, readings: List<Ut61dReading>) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val records = withContext(Dispatchers.IO) {
                    measurementStore.save(kind, readings)
                    measurementStore.list()
                }
                _uiState.update { it.copy(savedRecords = records, notice = "Zapisano ${readings.size} pomiar(y/ów) w archiwum.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Nie udało się zapisać danych: ${e.message}") }
            } finally {
                _uiState.update { it.copy(saving = false) }
            }
        }
    }

    fun openRecord(id: String) {
        openJob?.cancel()
        openJob = viewModelScope.launch {
            try {
                val record = withContext(Dispatchers.IO) { measurementStore.load(id) }
                _uiState.update { it.copy(openedRecord = record) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd odczytu archiwum: ${e.message}") }
            }
        }
    }

    fun closeRecord() {
        openJob?.cancel()
        _uiState.update { it.copy(openedRecord = null) }
    }

    fun deleteRecord(id: String) {
        viewModelScope.launch {
            try {
                val records = withContext(Dispatchers.IO) {
                    if (!measurementStore.delete(id)) throw IOException("Nie usunięto zapisu.")
                    measurementStore.list()
                }
                _uiState.update { it.copy(savedRecords = records,
                    openedRecord = if (it.openedRecord?.summary?.id == id) null else it.openedRecord,
                    notice = "Usunięto zapis.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd usuwania: ${e.message}") }
            }
        }
    }

    fun exportCsv(id: String, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val record = measurementStore.load(id)
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.bufferedWriter(Charsets.UTF_8).use { writer -> MeasurementCsv.write(record, writer) }
                }
                _uiState.update { it.copy(notice = "Eksport CSV zakończony.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu CSV: ${e.message}") }
            }
        }
    }

    fun exportPng(id: String, segmentIndex: Int, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val record = measurementStore.load(id)
                    val segment = record.segments().getOrNull(segmentIndex) ?: error("Nie znaleziono serii.")
                    val chart = MeasurementChart.from(segment.asReversed(), maxSamples = segment.size)
                        ?: error("Brak wartości liczbowych do wykresu.")
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.use { MeasurementPng.write(chart, "UT61D+ • Seria ${segmentIndex + 1}", it) }
                }
                _uiState.update { it.copy(notice = "Zapisano wykres PNG.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu PNG: ${e.message}") }
            }
        }
    }

    fun consumeNotice() = _uiState.update { it.copy(notice = null) }

    override fun onCleared() {
        usbSerialManager.close()
        super.onCleared()
    }
}
