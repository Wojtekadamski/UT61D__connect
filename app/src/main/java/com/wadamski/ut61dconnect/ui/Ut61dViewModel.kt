package com.wadamski.ut61dconnect.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Context
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.os.SystemClock
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.media.AudioManager
import android.media.ToneGenerator
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.UsbReception
import com.wadamski.ut61dconnect.model.PollRate
import com.wadamski.ut61dconnect.model.UsbReconnectTarget
import com.wadamski.ut61dconnect.protocol.MeterProtocols
import com.wadamski.ut61dconnect.model.AlarmRule
import com.wadamski.ut61dconnect.model.AlarmTracker
import com.wadamski.ut61dconnect.model.AlarmEvent
import com.wadamski.ut61dconnect.model.MeasurementProfile
import com.wadamski.ut61dconnect.model.StabilityConfig
import com.wadamski.ut61dconnect.model.StabilityStatus
import com.wadamski.ut61dconnect.model.StabilityResult
import com.wadamski.ut61dconnect.model.PassFailConfig
import com.wadamski.ut61dconnect.model.PassFailResult
import com.wadamski.ut61dconnect.model.ReferenceMeasurement
import com.wadamski.ut61dconnect.model.RelativeMeasurement
import com.wadamski.ut61dconnect.model.AutoCaptureConfig
import com.wadamski.ut61dconnect.model.AutoCaptureSession
import com.wadamski.ut61dconnect.model.AutoCaptureStatus
import com.wadamski.ut61dconnect.model.AutoCapturePhase
import com.wadamski.ut61dconnect.model.evaluate
import com.wadamski.ut61dconnect.model.AlarmStatus
import com.wadamski.ut61dconnect.model.MeasurementKey
import com.wadamski.ut61dconnect.model.shouldSignal
import com.wadamski.ut61dconnect.model.RecorderConfig
import com.wadamski.ut61dconnect.model.RecorderPhase
import com.wadamski.ut61dconnect.model.RecorderStatus
import com.wadamski.ut61dconnect.model.TimedRecording
import com.wadamski.ut61dconnect.model.PreTriggerBuffer
import com.wadamski.ut61dconnect.model.RecorderTrigger
import com.wadamski.ut61dconnect.model.SeriesExtrema
import com.wadamski.ut61dconnect.model.compatibleWith
import com.wadamski.ut61dconnect.model.valueIn
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.SavedMeasurement
import com.wadamski.ut61dconnect.model.SessionDetails
import com.wadamski.ut61dconnect.model.SavedMeasurementSummary
import com.wadamski.ut61dconnect.storage.MeasurementCsv
import com.wadamski.ut61dconnect.storage.AlarmJournal
import com.wadamski.ut61dconnect.storage.AlarmEventCsv
import com.wadamski.ut61dconnect.storage.MeasurementProfileStore
import java.util.UUID
import com.wadamski.ut61dconnect.storage.MeasurementStore
import com.wadamski.ut61dconnect.storage.UsbDiagnosticExport
import com.wadamski.ut61dconnect.storage.SessionPhoto
import com.wadamski.ut61dconnect.storage.MeasurementPng
import com.wadamski.ut61dconnect.storage.MeasurementPdf
import com.wadamski.ut61dconnect.model.MeasurementReport
import com.wadamski.ut61dconnect.model.MeasurementChart
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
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
    val reception: UsbReception = UsbReception(),
    val lastUsbTarget: UsbReconnectTarget? = null,
    val meterProfileId: String = MeterProtocols.DEFAULT_ID,
    val selectedDeviceName: String? = null,
    val isConnected: Boolean = false,
    val baudRate: Int = 9600,
    val latestReading: Ut61dReading? = null,
    val readingHistory: List<Ut61dReading> = emptyList(),
    val chartHistory: List<Ut61dReading> = emptyList(),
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
    val photoBusy: Boolean = false,
    val backgroundStarting: Boolean = false,
    val backgroundRecording: Boolean = false,
    val notice: String? = null,
    val alarmRule: AlarmRule? = null,
    val alarmDraft: AlarmRule? = null,
    val profiles: List<MeasurementProfile> = emptyList(),
    val stabilityConfig: StabilityConfig? = null,
    val stabilityResult: StabilityResult? = null,
    val passFailConfig: PassFailConfig? = null,
    val passFailResult: PassFailResult? = null,
    val reference: ReferenceMeasurement? = null,
    val relativeResult: RelativeMeasurement? = null,
    val autoCapture: AutoCaptureStatus = AutoCaptureStatus(),
    val heldReading: Ut61dReading? = null,
    val alarmStatus: AlarmStatus = AlarmStatus.OFF,
    val alarmEvents: List<AlarmEvent> = emptyList(),
    val recorder: RecorderStatus = RecorderStatus()
)

private sealed interface CheckpointCommand {
    data class Start(val id: String, val trigger: RecorderTrigger?, val preceding: List<Ut61dReading>): CheckpointCommand
    data class Append(val id: String, val reading: Ut61dReading): CheckpointCommand
    data class Discard(val id: String): CheckpointCommand
    data class Barrier(val id: String, val done: CompletableDeferred<Unit>): CheckpointCommand
}

class Ut61dViewModel(application: Application) : AndroidViewModel(application) {

    private val usbSerialManager = UsbSerialManager(application.applicationContext)
    private val measurementStore = MeasurementStore(File(application.filesDir, "measurements"))
    // Access only from the ViewModel's main coroutine. A save takes an immutable copy.
    private val capture = ArrayList<Ut61dReading>()
    private var openJob: Job? = null
    private val checkpointQueue = Channel<CheckpointCommand>(Channel.UNLIMITED)
    private var recoveryChecking = true
    private var recordingId: String? = null
    private var pendingRecordingId: String? = null
    private var recording: TimedRecording? = null
    private var pendingRecording: List<Ut61dReading>? = null
    private var tone: ToneGenerator? = null
    private var alarmTracker: AlarmTracker? = null
    private var preTriggerBuffer: PreTriggerBuffer? = null
    private var recordingTrigger: RecorderTrigger? = null
    private var pendingRecordingTrigger: RecorderTrigger? = null
    private var triggeredRule: AlarmRule? = null
    private var autoCaptureSession: AutoCaptureSession? = null
    private var pendingAutoSnapshot: Ut61dReading? = null
    private val alarmJournal = AlarmJournal(application.applicationContext)
    private val profileStore = MeasurementProfileStore(application.applicationContext)
    private var extrema: SeriesExtrema? = null

    private val _uiState = MutableStateFlow(Ut61dUiState(alarmEvents = alarmJournal.load(), profiles = profileStore.load()))
    val uiState: StateFlow<Ut61dUiState> = _uiState.asStateFlow()

    init {
        scanDevices()
        viewModelScope.launch {
            val result = try { withContext(Dispatchers.IO) { measurementStore.recoverCheckpoints() } }
                catch (e: CancellationException) { throw e }
                catch (_: Exception) { MeasurementStore.RecoveryResult(0,0,1) }
            recoveryChecking = false
            if (result.recovered > 0 || result.failed > 0) _uiState.update { state ->
                state.copy(notice = buildString {
                    if (result.recovered > 0) append("Odzyskano ${result.recovered} przerwanych rejestracji (${result.samples} próbek). ")
                    if (result.failed > 0) append("Nie wszystkie dzienniki udało się odczytać; pozostawiono je w pamięci.")
                }.trim())
            }
            refreshArchive()
        }
        viewModelScope.launch { processCheckpoints() }
        viewModelScope.launch {
            while (isActive) {
                delay(500)
                val state = _uiState.value
                if (!state.measurementPaused && state.latestReading?.let { System.currentTimeMillis() - it.timestamp > 5000 } == true) {
                    alarmTracker?.reset()
                    preTriggerBuffer?.clear()
                }
                _uiState.update { state ->
                    if (!state.measurementPaused && state.latestReading != null &&
                        System.currentTimeMillis() - state.latestReading.timestamp > 5000
                    ) state.copy(latestReading = null,
                        alarmStatus = if (state.alarmRule != null) AlarmStatus.WAITING else AlarmStatus.OFF,
                        stabilityResult = state.stabilityConfig?.let { StabilityResult(StabilityStatus.WAITING) },
                        passFailResult = state.passFailConfig?.evaluate(null), relativeResult = null,
                        autoCapture = if (state.autoCapture.active) state.autoCapture.copy(observation = StabilityResult(StabilityStatus.WAITING)) else state.autoCapture) else state
                }
                updateRecorderClock()
            }
        }

        viewModelScope.launch {
            usbSerialManager.isConnected.collect { connected ->
                _uiState.update { it.copy(isConnected = connected,
                    latestReading = if (connected) it.latestReading else null,
                    measurementPaused = if (connected) it.measurementPaused else false,
                    alarmStatus = if (!connected && it.alarmRule != null) AlarmStatus.WAITING else it.alarmStatus,
                    stabilityResult = if (!connected) it.stabilityConfig?.let { StabilityResult(StabilityStatus.WAITING) } else it.stabilityResult,
                    passFailResult = if (!connected) it.passFailConfig?.evaluate(null) else it.passFailResult,
                    relativeResult = if (!connected) null else it.relativeResult,
                    heldReading = if (!connected) null else it.heldReading) }
                if (!connected) { alarmTracker?.reset(); preTriggerBuffer?.clear(); cancelAutoCapture() }
                if (!connected && recording != null) finishRecording("Rozłączono USB")
            }
        }

        viewModelScope.launch {
            usbSerialManager.reception.collect { reception ->
                _uiState.update { it.copy(reception = reception) }
            }
        }
        viewModelScope.launch {
            usbSerialManager.lastConnectedTarget.collect { target ->
                if (target != null) _uiState.update { it.copy(lastUsbTarget = target) }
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

    fun setPollRate(rate: PollRate) { usbSerialManager.setPollRate(rate) }

    fun setBaudRate(baudRate: Int) {
        _uiState.update { it.copy(baudRate = baudRate) }
        if (_uiState.value.isConnected) {
            connectSelectedDevice()
        }
    }

    fun selectMeterProfile(id: String) {
        val profile = MeterProtocols.find(id) ?: return
        val state = _uiState.value
        if (state.meterProfileId == id || state.isConnected || state.backgroundStarting ||
            state.backgroundRecording || state.recorder.active || state.recorder.pending) return
        usbSerialManager.disconnect() // Cancel any unfinished connection attempt.
        disableAlarm()
        cancelAutoCapture()
        _uiState.update { it.copy(meterProfileId = id, baudRate = profile.defaultBaud, latestReading = null) }
    }

    fun reconnectLastUsb() {
        val state = _uiState.value
        val target = state.lastUsbTarget ?: return
        if (state.isConnected || state.backgroundStarting || state.backgroundRecording || state.recorder.active || state.recorder.pending) return
        if (MeterProtocols.find(target.profileId) == null) {
            _uiState.update { it.copy(notice = "Poprzedni profil nie jest obsługiwany.") }
            return
        }
        val device = usbSerialManager.reconnectCandidate(target)
        if (device == null) {
            scanDevices()
            _uiState.update { it.copy(notice = "Nie odnaleziono poprzedniego adresu i uprawnień USB. Wybierz kabel ręcznie.") }
            return
        }
        // Explicit retry never re-arms automation or resumes a completed recording.
        disableAlarm()
        cancelAutoCapture()
        _uiState.update { it.copy(selectedDeviceName = device.deviceName, baudRate = target.baud, meterProfileId = target.profileId) }
        connectSelectedDevice(device.deviceName)
    }

    fun connectSelectedDevice(requestedName: String? = null) {
        val deviceName = _uiState.value.selectedDeviceName ?: return
        if (requestedName != null && requestedName != deviceName) return
        val device = usbSerialManager.getUsbDevice(deviceName) ?: return
        val baudRate = _uiState.value.baudRate

        cancelAutoCapture()
        clearStats(resetCapture = false)
        alarmTracker?.reset()
        _uiState.update { it.copy(latestReading = null, measurementPaused = false,
            alarmStatus = if (it.alarmRule != null) AlarmStatus.WAITING else AlarmStatus.OFF) }
        usbSerialManager.connect(device, baudRate, _uiState.value.meterProfileId)
    }

    fun disconnect() {
        if (recording != null) finishRecording("Rozłączono USB")
        usbSerialManager.disconnect()
    }

    fun clearStats(resetCapture: Boolean = true) {
        preTriggerBuffer?.clear()
        if (resetCapture) { capture.clear(); cancelAutoCapture() }
        extrema = null
        _uiState.update {
            it.copy(
                captureCount = capture.size,
                heldReading = null,
                readingHistory = emptyList(),
                chartHistory = emptyList(),
                stabilityResult = it.stabilityConfig?.let { StabilityResult(StabilityStatus.WAITING) },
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
        val nowMs = SystemClock.elapsedRealtime()
        if (!evaluateAlarm(reading, nowMs)) captureTimedReading(reading, nowMs)
        // Insert only after checking the event: the alarm frame must never appear in the pre-buffer twice.
        preTriggerBuffer?.observe(reading, nowMs)
        evaluateAutoCapture(reading)
        val newExtrema = (extrema ?: SeriesExtrema(MeasurementKey.from(reading))).append(reading)
        extrema = newExtrema
        _uiState.update { state ->
            val previous = state.readingHistory.firstOrNull()
            val sameMode = previous == null || previous.compatibleWith(reading)
            val history = if (sameMode) state.readingHistory else emptyList()
            val newHistory = (listOf(reading) + history).take(100)
            val chartHistory = if (sameMode) state.chartHistory else emptyList()
            val nextChartHistory = (listOf(reading) + chartHistory).take(MeasurementChart.MAX_LIVE_SAMPLES)
            val newTotal = state.totalPackets + 1

            val newMin = newExtrema.minIn(reading.unit)
            val newMax = newExtrema.maxIn(reading.unit)
            val newAvg = newHistory.mapNotNull { it.valueIn(reading.unit) }.takeIf { it.isNotEmpty() }?.average()

            state.copy(
                latestReading = reading,
                captureCount = capture.size,
                readingHistory = newHistory,
                chartHistory = nextChartHistory,
                stabilityResult = state.stabilityConfig?.evaluate(nextChartHistory),
                passFailResult = state.passFailConfig?.evaluate(reading),
                relativeResult = state.reference?.difference(reading),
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
        if (paused) cancelAutoCapture()
        alarmTracker?.reset()
        preTriggerBuffer?.clear()
        _uiState.update { it.copy(measurementPaused = paused, latestReading = if (paused) it.latestReading else null,
            alarmStatus = if (it.alarmRule != null) AlarmStatus.WAITING else AlarmStatus.OFF,
            stabilityResult = it.stabilityConfig?.let { StabilityResult(StabilityStatus.WAITING) },
            passFailResult = it.passFailConfig?.evaluate(null), relativeResult = null) }
        usbSerialManager.setMeasurementsPaused(paused)
    }


    fun clearAlarmDraft() {
        if (_uiState.value.alarmRule == null) _uiState.update { it.copy(alarmDraft = null) }
    }

    fun saveProfile(name: String, includeAlarm: Boolean) {
        val state = _uiState.value
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed.length > 60 || state.profiles.size >= 100 ||
            state.profiles.any { it.name.equals(trimmed, ignoreCase = true) }) {
            _uiState.update { it.copy(notice = "Wybierz unikalną nazwę (1–60 znaków, maks. 100 profili).") }
            return
        }
        try {
            val profile = MeasurementProfile(UUID.randomUUID().toString(), trimmed,
                if (includeAlarm) state.alarmRule ?: state.alarmDraft else null,
                state.recorder.config, state.stabilityConfig)
            val items = listOf(profile) + state.profiles
            profileStore.save(items)
            _uiState.update { it.copy(profiles = items, notice = "Zapisano profil: " + trimmed) }
        } catch (e: Exception) {
            _uiState.update { it.copy(notice = "Nie udało się zapisać profilu.") }
        }
    }

    fun applyProfile(id: String) {
        val state = _uiState.value
        if (state.alarmRule != null || state.recorder.active || state.recorder.pending) {
            _uiState.update { it.copy(notice = "Najpierw wyłącz alarm i zakończ poprzednią rejestrację.") }
            return
        }
        val profile = state.profiles.firstOrNull { it.id == id } ?: return
        _uiState.update {
            it.copy(alarmDraft = profile.alarm, recorder = RecorderStatus(config = profile.recorder),
                stabilityConfig = profile.stability,
                stabilityResult = profile.stability?.let { config ->
                    if (state.isConnected && !state.measurementPaused && state.latestReading != null)
                        config.evaluate(state.chartHistory) else StabilityResult(StabilityStatus.WAITING)
                },
                notice = "Wczytano profil: " + profile.name + ". Alarm i rejestrator uruchom ręcznie.")
        }
    }

    fun deleteProfile(id: String) {
        val items = _uiState.value.profiles.filterNot { it.id == id }
        try {
            profileStore.save(items)
            _uiState.update { it.copy(profiles = items, notice = "Usunięto profil.") }
        } catch (e: Exception) {
            _uiState.update { it.copy(notice = "Nie udało się usunąć profilu.") }
        }
    }

    fun startStability(config: StabilityConfig) {
        val state = _uiState.value
        val reading = state.latestReading
        if (!state.isConnected || state.measurementPaused || reading == null ||
            !config.key.compatibleWith(MeasurementKey.from(reading))) {
            _uiState.update { it.copy(notice = "Do testu potrzebny aktualny odczyt wybranego rodzaju.") }
            return
        }
        _uiState.update { it.copy(stabilityConfig = config, stabilityResult = config.evaluate(state.chartHistory)) }
    }

    fun stopStability() {
        _uiState.update { it.copy(stabilityConfig = null, stabilityResult = null) }
    }

    /** Analysis always uses actual live frames, never the frozen display. */
    private fun liveReading(): Ut61dReading? {
        val state = _uiState.value
        return state.latestReading?.takeIf {
            state.isConnected && !state.measurementPaused && !it.isHold &&
                it.value?.isFinite() == true && System.currentTimeMillis() - it.timestamp <= 5000
        }
    }

    fun configurePassFail(config: PassFailConfig) {
        val reading = liveReading()
        if (reading == null || !config.key.compatibleWith(MeasurementKey.from(reading))) {
            _uiState.update { it.copy(notice = "Do testu potrzebny aktualny odczyt wybranego rodzaju.") }
            return
        }
        _uiState.update { it.copy(passFailConfig = config, passFailResult = config.evaluate(reading)) }
    }

    fun clearPassFail() = _uiState.update { it.copy(passFailConfig = null, passFailResult = null) }

    fun captureReference() {
        val reading = liveReading()
        if (reading == null || reading.isRel) {
            _uiState.update { it.copy(notice = "Wyłącz REL miernika i poczekaj na ważny odczyt.") }
            return
        }
        val value = reading.value ?: return
        val reference = ReferenceMeasurement(MeasurementKey.from(reading), value)
        _uiState.update { it.copy(reference = reference, relativeResult = reference.difference(reading)) }
    }

    fun clearReference() = _uiState.update { it.copy(reference = null, relativeResult = null) }

    fun armAutoCapture(config: AutoCaptureConfig) {
        val reading = liveReading()
        if (reading == null || !config.stability.key.compatibleWith(MeasurementKey.from(reading)) ||
            _uiState.value.autoCapture.pending || _uiState.value.autoCapture.active
        ) {
            _uiState.update { it.copy(notice = "Poczekaj na aktualny odczyt i zakończ poprzedni test.") }
            return
        }
        autoCaptureSession = AutoCaptureSession(config)
        _uiState.update { it.copy(heldReading = null,
            autoCapture = AutoCaptureStatus(AutoCapturePhase.ARMED, config, StabilityResult(StabilityStatus.WAITING))) }
    }

    fun cancelAutoCapture() {
        if (autoCaptureSession != null) {
            autoCaptureSession = null
            _uiState.update { it.copy(autoCapture = AutoCaptureStatus()) }
        }
    }

    fun releaseAutoHold() = _uiState.update { it.copy(heldReading = null) }

    private fun evaluateAutoCapture(reading: Ut61dReading) {
        val session = autoCaptureSession ?: return
        val observed = session.offer(reading) ?: return
        if (observed.captured == null) {
            _uiState.update { it.copy(autoCapture = it.autoCapture.copy(observation = observed.stability)) }
            return
        }
        autoCaptureSession = null
        val actual = observed.captured
        if (session.config.snapshot) pendingAutoSnapshot = actual
        _uiState.update { state ->
            state.copy(
                heldReading = if (session.config.hold) actual else state.heldReading,
                autoCapture = AutoCaptureStatus(
                    if (session.config.snapshot) AutoCapturePhase.WAITING_SAVE else AutoCapturePhase.COMPLETE,
                    session.config, observed.stability
                ),
                notice = if (session.config.hold) "Stabilny odczyt zamrożony na wyświetlaczu." else state.notice
            )
        }
        drainPendingSaves()
    }

    fun retryAutoSnapshot() {
        if (_uiState.value.autoCapture.phase == AutoCapturePhase.ERROR && pendingAutoSnapshot != null) {
            _uiState.update { it.copy(autoCapture = it.autoCapture.copy(phase = AutoCapturePhase.WAITING_SAVE)) }
            drainPendingSaves()
        }
    }

    private fun drainPendingSaves() {
        if (_uiState.value.saving) return
        savePendingRecording()
        val snapshot = pendingAutoSnapshot ?: return
        if (!_uiState.value.saving && _uiState.value.autoCapture.phase == AutoCapturePhase.WAITING_SAVE) {
            save(RecordKind.SNAPSHOT, listOf(snapshot), autoSnapshot = true)
        }
    }

    fun armAlarm(rule: AlarmRule) {
        val state = _uiState.value
        val reading = state.latestReading
        if (!state.isConnected || state.measurementPaused || reading == null ||
            reading.isHold || reading.value?.isFinite() != true ||
            !rule.key.compatibleWith(MeasurementKey.from(reading)) ||
            System.currentTimeMillis() - reading.timestamp > 5000
        ) {
            _uiState.update { it.copy(notice = "Do uzbrojenia alarmu potrzebny jest aktualny odczyt w wybranym trybie.") }
            return
        }
        alarmTracker = AlarmTracker(rule)
        preTriggerBuffer = rule.triggerRecording?.let { config ->
            if (rule.preTriggerSeconds > 0) PreTriggerBuffer(rule.key, rule.preTriggerSeconds, config.intervalSeconds) else null
        }
        triggeredRule = null
        _uiState.update { it.copy(alarmRule = rule, alarmDraft = rule, alarmStatus = AlarmStatus.WAITING) }
        // This is a genuine cached reading; don't insert it into the new rolling buffer.
        evaluateAlarm(reading, SystemClock.elapsedRealtime())
    }

    fun disableAlarm() {
        alarmTracker = null
        preTriggerBuffer = null
        triggeredRule = null
        _uiState.update { it.copy(alarmRule = null, alarmStatus = AlarmStatus.OFF) }
    }

    private fun evaluateAlarm(reading: Ut61dReading, nowMs: Long): Boolean {
        val state = _uiState.value
        val rule = state.alarmRule ?: return false
        val tracker = alarmTracker ?: AlarmTracker(rule).also { alarmTracker = it }
        val next = tracker.observe(reading, nowMs)
        val newlyOutside = shouldSignal(state.alarmStatus, next)
        var triggered = false
        if (newlyOutside) {
            signalAlarm(rule)
            if (rule.triggerRecording != null && recording == null && pendingRecording == null && !_uiState.value.backgroundStarting) {
                val preceding = preTriggerBuffer?.snapshotBefore(reading, nowMs).orEmpty()
                    .takeLast(MeasurementStore.MAX_CAPTURE - 1)
                startRecordingInternal(rule.triggerRecording, false, nowMs, preceding,
                    RecorderTrigger(reading.timestamp, preceding.size))
                triggered = recording != null
                if (triggered) {
                    triggeredRule = rule
                    // Retain the actual triggering frame exactly once, even for an armed cached reading.
                    captureTimedReading(reading, nowMs)
                }
            }
        }
        if (newlyOutside || (state.alarmStatus.outside && next == AlarmStatus.NORMAL)) {
            reading.valueIn(rule.key.unit)?.let { value ->
                val event = AlarmEvent(reading.timestamp, next, value, rule.key.label, triggered)
                val events = (listOf(event) + _uiState.value.alarmEvents).take(AlarmJournal.MAX_EVENTS)
                _uiState.update { it.copy(alarmEvents = events) }
                runCatching { alarmJournal.save(events) }
            }
        }
        _uiState.update { it.copy(alarmStatus = next) }
        if (state.alarmStatus.outside && next == AlarmStatus.NORMAL && triggeredRule == rule && rule.stopRecordingOnReturn && recording != null) {
            captureTimedReading(reading, nowMs)
            if (recording != null) finishRecording("Powrót do zakresu alarmu")
            return true
        }
        return triggered
    }

    fun clearAlarmEvents() {
        alarmJournal.save(emptyList())
        _uiState.update { it.copy(alarmEvents = emptyList()) }
    }

    fun exportUsbDiagnostics(uri: Uri, includeLogs: Boolean, includeRaw: Boolean) {
        val state = _uiState.value
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    @Suppress("DEPRECATION")
                    val version = app.packageManager.getPackageInfo(app.packageName,0).versionName ?: "unknown"
                    val descriptor = usbSerialManager.diagnosticDescriptor(state.selectedDeviceName)
                    val output = app.contentResolver.openOutputStream(uri,"wt") ?: throw IOException("Nie można otworzyć pliku.")
                    output.bufferedWriter(Charsets.UTF_8).use { writer ->
                        UsbDiagnosticExport.write(writer,version,Build.VERSION.SDK_INT,System.currentTimeMillis(),
                            state.isConnected,state.reception,descriptor,state.lastUsbTarget,state.logs,state.rawHexLogs,includeLogs,includeRaw,state.meterProfileId)
                    }
                }
                _uiState.update { it.copy(notice = "Zapisano diagnostykę USB w pliku JSON.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu diagnostyki: ${e.message}") }
            }
        }
    }

    fun exportAlarmEvents(uri: Uri) {
        val events = _uiState.value.alarmEvents.toList()
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.bufferedWriter(Charsets.UTF_8).use { writer -> AlarmEventCsv.write(events, writer) }
                }
                _uiState.update { it.copy(notice = "Wyeksportowano dziennik alarmów.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu dziennika: " + e.message) }
            }
        }
    }

    private fun signalAlarm(rule: AlarmRule) = playAlarmFeedback(rule.sound, rule.vibration)

    fun testAlarm(sound: Boolean, vibration: Boolean) = playAlarmFeedback(sound, vibration)

    @Suppress("DEPRECATION")
    private fun playAlarmFeedback(sound: Boolean, vibration: Boolean) {
        if (sound) {
            val result = runCatching {
                val audio = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as AudioManager
                if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0 ||
                    audio.isStreamMute(AudioManager.STREAM_ALARM)
                ) {
                    _uiState.update { it.copy(notice = "Dźwięk alarmów jest wyciszony. Zwiększ głośność alarmów w ustawieniach Androida.") }
                } else {
                    // A sustained tone is easier to hear than the short notification beep.
                    val generator = tone ?: ToneGenerator(AudioManager.STREAM_ALARM, 85).also { tone = it }
                    check(generator.startTone(ToneGenerator.TONE_DTMF_9, 700)) { "Nie udało się odtworzyć dźwięku." }
                }
            }
            if (result.isFailure) {
                runCatching { tone?.release() }
                tone = null
                _uiState.update { it.copy(notice = "Nie udało się odtworzyć alarmu. Sprawdź głośność alarmów i tryb Nie przeszkadzać.") }
            }
        }
        if (vibration) runCatching {
            val vibrator = getApplication<Application>().getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator?.hasVibrator() == true) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator.vibrate(VibrationEffect.createOneShot(250, VibrationEffect.DEFAULT_AMPLITUDE))
                } else vibrator.vibrate(250)
            }
        }
    }

    private suspend fun processCheckpoints() {
        val failed = mutableSetOf<String>()
        fun current(id: String) = recordingId == id || pendingRecordingId == id
        fun failure(id: String) {
            failed.add(id)
            if (current(id)) _uiState.update { it.copy(
                recorder = it.recorder.copy(checkpointError = true),
                notice = "Nie udało się utrwalić dziennika. Rejestracja trwa w pamięci; zapisz przed zamknięciem.") }
        }
        for (command in checkpointQueue) {
            when (command) {
                is CheckpointCommand.Start -> try {
                    withContext(Dispatchers.IO) { measurementStore.beginCheckpoint(command.id, command.trigger, command.preceding) }
                    if (current(command.id)) _uiState.update { it.copy(recorder = it.recorder.copy(checkpointed = it.recorder.checkpointed + command.preceding.size)) }
                } catch (e: CancellationException) { throw e } catch (_: Exception) { failure(command.id) }
                is CheckpointCommand.Append -> {
                    if (command.id !in failed) try {
                        withContext(Dispatchers.IO) { measurementStore.appendCheckpoint(command.id,command.reading) }
                        if (current(command.id)) _uiState.update { it.copy(recorder = it.recorder.copy(checkpointed = it.recorder.checkpointed+1)) }
                    } catch (e: CancellationException) { throw e } catch (_: Exception) { failure(command.id) }
                }
                is CheckpointCommand.Discard -> {
                    try { withContext(Dispatchers.IO) { measurementStore.discardEmptyCheckpoint(command.id) } }
                    catch (e: CancellationException) { throw e } catch (_: Exception) { /* journal recovered on next launch */ }
                    failed.remove(command.id)
                }
                is CheckpointCommand.Barrier -> { failed.remove(command.id); command.done.complete(Unit) }
            }
        }
    }

    fun prepareBackgroundRecording(): Boolean {
        val state = _uiState.value
        if (recoveryChecking || !state.isConnected || state.measurementPaused || recording != null ||
            pendingRecording != null || state.backgroundStarting || state.backgroundRecording) {
            _uiState.update { it.copy(notice = "Połącz miernik, wznów pomiary i zakończ poprzedni zapis.") }
            return false
        }
        _uiState.update { it.copy(backgroundStarting = true) }
        return true
    }

    fun backgroundStartFailed(message: String) {
        _uiState.update { it.copy(backgroundStarting = false, backgroundRecording = false, notice = message) }
    }

    fun backgroundStopped() {
        _uiState.update { it.copy(backgroundStarting = false, backgroundRecording = false) }
    }

    fun startBackgroundRecording(config: RecorderConfig): Boolean {
        if (!_uiState.value.backgroundStarting) return false
        startRecording(config, background = true)
        return recording != null && _uiState.value.backgroundRecording
    }

    fun startRecording(config: RecorderConfig, background: Boolean = false) =
        startRecordingInternal(config, background, SystemClock.elapsedRealtime())

    private fun startRecordingInternal(
        config: RecorderConfig, background: Boolean, nowMs: Long,
        preceding: List<Ut61dReading> = emptyList(), trigger: RecorderTrigger? = null
    ) {
        val state = _uiState.value
        if (state.backgroundStarting && !background) {
            _uiState.update { it.copy(notice = "Trwa uruchamianie rejestracji w tle.") }
            return
        }
        if (recoveryChecking) {
            _uiState.update { it.copy(notice = "Trwa sprawdzanie przerwanych rejestracji.") }
            return
        }
        if (!state.isConnected || state.measurementPaused || recording != null || pendingRecording != null) {
            _uiState.update { it.copy(notice = "Połącz miernik, wznów pomiary i zakończ poprzedni zapis.") }
            return
        }
        triggeredRule = null
        val id = UUID.randomUUID().toString()
        recordingId = id
        recordingTrigger = trigger
        checkpointQueue.trySend(CheckpointCommand.Start(id, trigger, preceding))
        recording = TimedRecording(config, nowMs, MeasurementStore.MAX_CAPTURE, preceding)
        // Start writes the buffered prefix as one atomic journal before any live append commands.
        _uiState.update { it.copy(recorder = RecorderStatus(RecorderPhase.ACTIVE, config, config.durationSeconds,
            count = preceding.size, preTriggerCount = preceding.size),
            backgroundStarting = false, backgroundRecording = background) }
    }

    private fun captureTimedReading(reading: Ut61dReading, now: Long) {
        val session = recording ?: return
        if (session.expired(now)) {
            finishRecording("Upłynął zaplanowany czas")
            return
        }
        if (session.accept(reading, now)) {
            recordingId?.let { checkpointQueue.trySend(CheckpointCommand.Append(it, reading)) }
            _uiState.update { it.copy(recorder = it.recorder.copy(count = session.count,
                remainingSeconds = session.remainingSeconds(now))) }
        }
        if (session.full) finishRecording("Osiągnięto limit próbek")
    }

    private fun updateRecorderClock() {
        val session = recording ?: return
        val now = SystemClock.elapsedRealtime()
        if (session.expired(now)) finishRecording("Upłynął zaplanowany czas")
        else _uiState.update { it.copy(recorder = it.recorder.copy(remainingSeconds = session.remainingSeconds(now))) }
    }

    fun stopRecording() = finishRecording("Zatrzymano ręcznie")

    private fun finishRecording(reason: String) {
        val session = recording ?: return
        val id = recordingId ?: return
        recordingId = null
        recording = null
        triggeredRule = null
        val readings = session.snapshot()
        val trigger = recordingTrigger
        recordingTrigger = null
        if (readings.isEmpty()) {
            checkpointQueue.trySend(CheckpointCommand.Discard(id))
            _uiState.update { it.copy(recorder = it.recorder.copy(phase = RecorderPhase.EMPTY,
                remainingSeconds = 0, reason = reason), notice = "Rejestrator: nie odebrano żadnych próbek.") }
            return
        }
        pendingRecording = readings
        pendingRecordingTrigger = trigger
        pendingRecordingId = id
        _uiState.update { it.copy(recorder = it.recorder.copy(phase = RecorderPhase.WAITING_SAVE,
            remainingSeconds = 0, count = readings.size, reason = reason)) }
        savePendingRecording()
    }

    fun retryRecordingSave() {
        if (_uiState.value.recorder.phase == RecorderPhase.ERROR && pendingRecording != null) {
            _uiState.update { it.copy(recorder = it.recorder.copy(phase = RecorderPhase.WAITING_SAVE)) }
            savePendingRecording()
        }
    }

    private fun savePendingRecording() {
        val pending = pendingRecording ?: return
        if (_uiState.value.saving || _uiState.value.recorder.phase != RecorderPhase.WAITING_SAVE) return
        save(RecordKind.AUTO_SERIES, pending, automatic = true)
    }

    private fun refreshArchive() {
        viewModelScope.launch {
            val records = withContext(Dispatchers.IO) { measurementStore.list() }
            _uiState.update { it.copy(savedRecords = records) }
        }
    }

    fun saveSnapshot() {
        val reading = _uiState.value.heldReading ?: _uiState.value.latestReading ?: capture.lastOrNull() ?: return
        save(RecordKind.SNAPSHOT, listOf(reading))
    }

    fun saveSeries() {
        if (capture.isEmpty()) return
        save(RecordKind.SERIES, capture.toList())
    }

    private fun save(kind: RecordKind, readings: List<Ut61dReading>, automatic: Boolean = false, autoSnapshot: Boolean = false) {
        if (_uiState.value.saving) return
        val automaticId = if (automatic) pendingRecordingId ?: return else null
        val automaticTrigger = if (automatic) pendingRecordingTrigger else null
        _uiState.update { it.copy(saving = true, recorder = if (automatic) it.recorder.copy(phase = RecorderPhase.SAVING) else it.recorder,
            autoCapture = if (autoSnapshot) it.autoCapture.copy(phase = AutoCapturePhase.SAVING) else it.autoCapture) }
        viewModelScope.launch {
            try {
                if (automaticId != null) {
                    val barrier = CompletableDeferred<Unit>()
                    checkpointQueue.send(CheckpointCommand.Barrier(automaticId,barrier))
                    barrier.await()
                }
                val records = withContext(Dispatchers.IO) {
                    if (automaticId != null) measurementStore.finishCheckpoint(automaticId,readings,automaticTrigger)
                    else measurementStore.save(kind, readings)
                    measurementStore.list()
                }
                if (automatic) { pendingRecording = null; pendingRecordingId = null; pendingRecordingTrigger = null }
                if (autoSnapshot) pendingAutoSnapshot = null
                _uiState.update { it.copy(savedRecords = records, notice = "Zapisano ${readings.size} pomiar(y/ów) w archiwum.",
                    recorder = if (automatic) it.recorder.copy(phase = RecorderPhase.SAVED) else it.recorder,
                    autoCapture = if (autoSnapshot) it.autoCapture.copy(phase = AutoCapturePhase.COMPLETE) else it.autoCapture) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Nie udało się zapisać danych: ${e.message}",
                    recorder = if (automatic) it.recorder.copy(phase = RecorderPhase.ERROR) else it.recorder,
                    autoCapture = if (autoSnapshot) it.autoCapture.copy(phase = AutoCapturePhase.ERROR) else it.autoCapture) }
            } finally {
                _uiState.update { it.copy(saving = false) }
                drainPendingSaves()
            }
        }
    }

    suspend fun loadRecordForComparison(id: String): SavedMeasurement =
        withContext(Dispatchers.IO) { measurementStore.load(id) }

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

    fun importSessionPhoto(id: String, uri: Uri) = changeSessionPhoto(id, "Zapisano zdjęcie.") {
        val input = getApplication<Application>().contentResolver.openInputStream(uri)
            ?: throw IOException("Nie można otworzyć zdjęcia.")
        val jpeg = input.use { SessionPhoto.normalize(it) }
        measurementStore.writePhoto(id, jpeg)
    }

    fun deleteSessionPhoto(id: String) = changeSessionPhoto(id, "Usunięto zdjęcie.") {
        measurementStore.deletePhoto(id)
    }

    private fun changeSessionPhoto(id: String, notice: String, operation: () -> SavedMeasurementSummary) {
        if (_uiState.value.photoBusy) return
        _uiState.update { it.copy(photoBusy = true) }
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) { operation() }
                _uiState.update { state -> state.copy(
                    savedRecords = state.savedRecords.map { if (it.id == id) it.copy(photoRevision = summary.photoRevision) else it },
                    openedRecord = state.openedRecord?.let { if (it.summary.id == id)
                        it.copy(summary = it.summary.copy(photoRevision = summary.photoRevision)) else it },
                    notice = notice) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd zdjęcia: ${e.message}") }
            } finally { _uiState.update { it.copy(photoBusy = false) } }
        }
    }

    suspend fun loadSessionPhoto(id: String): Bitmap? = withContext(Dispatchers.IO) {
        measurementStore.readPhoto(id)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
    }

    fun exportSessionPhoto(id: String, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val photo = measurementStore.readPhoto(id) ?: throw IOException("Brak zdjęcia.")
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.use { it.write(photo) }
                }
                _uiState.update { it.copy(notice = "Zapisano zdjęcie JPEG.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu zdjęcia: ${e.message}") }
            }
        }
    }

    fun updateSession(id: String, details: SessionDetails) {
        viewModelScope.launch {
            try {
                val summary = withContext(Dispatchers.IO) { measurementStore.updateDetails(id, details) }
                _uiState.update { state -> state.copy(
                    savedRecords = state.savedRecords.map { if (it.id == id) it.copy(details = summary.details) else it },
                    openedRecord = state.openedRecord?.let { if (it.summary.id == id) it.copy(summary = it.summary.copy(details = summary.details)) else it },
                    notice = "Zapisano opis sesji.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd zapisu opisu: ${e.message}") }
            }
        }
    }

    fun exportJson(id: String, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri, "wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.bufferedWriter(Charsets.UTF_8).use { measurementStore.writeJson(id, it) }
                }
                _uiState.update { it.copy(notice = "Eksport JSON zakończony.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd eksportu JSON: ${e.message}") }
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

    fun exportPdf(id: String, segmentIndex: Int, includePhoto: Boolean, uri: Uri) {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val record = measurementStore.load(id)
                    val report = MeasurementReport.from(record,segmentIndex)
                    val photo = if (includePhoto) measurementStore.readPhoto(id) ?: throw IOException("Zdjęcie nie jest już dostępne.") else null
                    val output = getApplication<Application>().contentResolver.openOutputStream(uri,"wt")
                        ?: throw IOException("Nie można otworzyć pliku.")
                    output.use { MeasurementPdf.write(report,photo,it) }
                }
                _uiState.update { it.copy(notice = "Zapisano raport PDF.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(notice = "Błąd raportu PDF: ${e.message}") }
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
        checkpointQueue.close()
        usbSerialManager.close()
        tone?.release()
        tone = null
        super.onCleared()
    }
}
