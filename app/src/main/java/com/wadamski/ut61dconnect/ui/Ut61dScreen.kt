package com.wadamski.ut61dconnect.ui

import android.Manifest
import android.app.PendingIntent
import android.content.pm.PackageManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wadamski.ut61dconnect.usb.UsbSerialManager
import com.wadamski.ut61dconnect.recording.RecordingService
import com.wadamski.ut61dconnect.model.RecorderConfig
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.DashboardPresentation
import com.wadamski.ut61dconnect.model.AlarmStatus
import com.wadamski.ut61dconnect.model.usesCompactDashboard
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.SavedMeasurementSummary
import com.wadamski.ut61dconnect.ui.components.MultimeterDisplay
import com.wadamski.ut61dconnect.ui.components.LargeReadingDialog
import com.wadamski.ut61dconnect.ui.components.MeasurementChartView
import com.wadamski.ut61dconnect.ui.components.CaptureToolbar
import com.wadamski.ut61dconnect.ui.components.MeasurementToolsBar
import com.wadamski.ut61dconnect.ui.components.AlarmSetupDialog
import com.wadamski.ut61dconnect.ui.components.AlarmJournalDialog
import com.wadamski.ut61dconnect.ui.components.ProfileManagerDialog
import com.wadamski.ut61dconnect.ui.components.StabilityDialog
import com.wadamski.ut61dconnect.ui.components.MeasurementTestsDialog
import com.wadamski.ut61dconnect.ui.components.autoCaptureLabel
import com.wadamski.ut61dconnect.ui.components.RecorderSetupDialog
import com.wadamski.ut61dconnect.ui.components.formatRemaining
import com.wadamski.ut61dconnect.ui.components.SavedMeasurementsView
import com.wadamski.ut61dconnect.ui.components.SessionComparisonDialog
import com.wadamski.ut61dconnect.ui.components.UsbReceptionDialog
import com.wadamski.ut61dconnect.ui.components.SavedMeasurementDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ACTION_USB_PERMISSION = "com.wadamski.ut61dconnect.USB_PERMISSION"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Ut61dScreen(
    viewModel: Ut61dViewModel,
    advancedMode: Boolean = false,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var frozenChart by remember { mutableStateOf<List<Ut61dReading>?>(null) }
    var chartExpanded by rememberSaveable { mutableStateOf(false) }
    var showLargeDisplay by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(advancedMode) { if (!advancedMode && selectedTab == 2) selectedTab = 0 }
    var resetConfirmation by remember { mutableStateOf(false) }
    var showAlarm by rememberSaveable { mutableStateOf(false) }
    var showAlarmJournal by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsExport by rememberSaveable { mutableStateOf(false) }
    var showUsbReception by rememberSaveable { mutableStateOf(false) }
    var showComparison by rememberSaveable { mutableStateOf(false) }
    var showProfiles by rememberSaveable { mutableStateOf(false) }
    var showTests by rememberSaveable { mutableStateOf(false) }
    var showUsbDetails by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.isConnected) { if (uiState.isConnected) showUsbDetails = false }
    var showStability by rememberSaveable { mutableStateOf(false) }
    var showRecorder by rememberSaveable { mutableStateOf(false) }
    val screenView = LocalView.current
    DisposableEffect(screenView, uiState.recorder.active, uiState.backgroundRecording, showLargeDisplay) {
        val previous = screenView.keepScreenOn
        if ((uiState.recorder.active && !uiState.backgroundRecording) || showLargeDisplay) screenView.keepScreenOn = true
        onDispose { screenView.keepScreenOn = previous }
    }
    val displayReading = uiState.heldReading ?: uiState.latestReading
    val automationStatus = listOfNotNull(
        if (uiState.alarmRule != null) when (uiState.alarmStatus) {
            AlarmStatus.BELOW -> "Alarm ↓"
            AlarmStatus.ABOVE -> "Alarm ↑"
            AlarmStatus.NORMAL -> "Alarm OK"
            AlarmStatus.PENDING_BELOW, AlarmStatus.PENDING_ABOVE -> "Alarm… potwierdzanie"
            else -> "Alarm wstrz."
        } else null,
        if (uiState.recorder.active) "REC " + formatRemaining(uiState.recorder.remainingSeconds) else null,
        if (advancedMode) uiState.stabilityResult?.let { "Stab. " + it.status.label } else null,
        if (uiState.heldReading != null) "AUTO HOLD" else null,
        if (uiState.autoCapture.active) "AUTO • oczekiwanie" else null,
        if (advancedMode) uiState.passFailResult?.status?.label else null
    ).joinToString(" • ").takeIf { it.isNotBlank() }
    var diagnosticLogs by rememberSaveable { mutableStateOf(true) }
    var diagnosticRaw by rememberSaveable { mutableStateOf(false) }
    val diagnosticLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportUsbDiagnostics(uri,diagnosticLogs,diagnosticRaw)
    }
    var pendingBgDuration by rememberSaveable { mutableIntStateOf(0) }
    var pendingBgInterval by rememberSaveable { mutableIntStateOf(0) }
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        val config = runCatching { RecorderConfig(pendingBgDuration,pendingBgInterval) }.getOrNull()
        pendingBgDuration = 0
        pendingBgInterval = 0
        if (allowed && config != null) RecordingService.requestStart(context,config)
        else viewModel.backgroundStartFailed("Zezwól na powiadomienia lub wybierz rejestrację bez pracy w tle.")
    }
    val startBackground: (RecorderConfig) -> Unit = { config ->
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) {
            pendingBgDuration = config.durationSeconds
            pendingBgInterval = config.intervalSeconds
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else RecordingService.requestStart(context,config)
    }
    var pendingPhotoId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPhotoExportId by rememberSaveable { mutableStateOf<String?>(null) }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val id = pendingPhotoId
        pendingPhotoId = null
        if (uri != null && id != null) viewModel.importSessionPhoto(id, uri)
    }
    val photoExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val id = pendingPhotoExportId
        pendingPhotoExportId = null
        if (uri != null && id != null) viewModel.exportSessionPhoto(id, uri)
    }
    var pendingJsonId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCsvId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPdfId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPdfSegment by rememberSaveable { mutableIntStateOf(0) }
    var pendingPdfPhoto by rememberSaveable { mutableStateOf(false) }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        val id = pendingPdfId
        pendingPdfId = null
        if (uri != null && id != null) viewModel.exportPdf(id,pendingPdfSegment,pendingPdfPhoto,uri)
    }
    val exportPdf: (SavedMeasurementSummary,Int,Boolean) -> Unit = { record,segment,photo ->
        pendingPdfId = record.id
        pendingPdfSegment = segment
        pendingPdfPhoto = photo
        pdfLauncher.launch("UT61D_raport_${record.savedAt}_${segment+1}.pdf")
    }
    var pendingPngId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingPngSegment by rememberSaveable { mutableIntStateOf(0) }

    val journalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportAlarmEvents(uri)
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val id = pendingJsonId
        pendingJsonId = null
        if (uri != null && id != null) viewModel.exportJson(id, uri)
    }
    val exportJson: (SavedMeasurementSummary) -> Unit = { record ->
        pendingJsonId = record.id
        jsonLauncher.launch("UT61D_${record.savedAt}.json")
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val id = pendingCsvId
        pendingCsvId = null
        if (uri != null && id != null) viewModel.exportCsv(id, uri)
    }
    val pngLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val id = pendingPngId
        pendingPngId = null
        if (uri != null && id != null) viewModel.exportPng(id, pendingPngSegment, uri)
    }
    val exportCsv: (SavedMeasurementSummary) -> Unit = { record ->
        pendingCsvId = record.id
        csvLauncher.launch("UT61D_${record.kind.name.lowercase()}_${record.savedAt}.csv")
    }
    val exportPng: (SavedMeasurementSummary, Int) -> Unit = { record, segment ->
        pendingPngId = record.id
        pendingPngSegment = segment
        pngLauncher.launch("UT61D_${record.savedAt}_${segment + 1}.png")
    }
    LaunchedEffect(uiState.notice) {
        uiState.notice?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.consumeNotice()
        }
    }

    val chartReadings = frozenChart ?: uiState.chartHistory
    val toggleChartPause: () -> Unit = {
        frozenChart = if (frozenChart == null) uiState.chartHistory.toList() else null
    }
    var baudDropdownExpanded by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        val filter = IntentFilter(ACTION_USB_PERMISSION).apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED ||
                    intent?.action == UsbManager.ACTION_USB_DEVICE_DETACHED
                ) {
                    viewModel.scanDevices()
                    return
                }
                if (intent?.action == ACTION_USB_PERMISSION) {
                    val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }

                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    if (granted && device != null) {
                        Toast.makeText(context, "Zezwolono na dostęp do USB!", Toast.LENGTH_SHORT).show()
                        viewModel.connectSelectedDevice(device.deviceName)
                    } else {
                        Toast.makeText(context, "Odmowa dostępu do USB.", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        onDispose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("UNI-T UT61D+ Connect", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = automationStatus ?: when {
                                uiState.measurementPaused -> "Status: Pauza pomiarów"
                                uiState.isConnected -> "Status: Połączono"
                                else -> "Status: Rozłączono"
                            },
                            fontSize = 12.sp,
                            color = if (uiState.alarmStatus.outside) Color(0xFFFF5252) else if (uiState.isConnected) Color(0xFF00E676) else Color.LightGray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { chartExpanded = true }) { Text("Wykres", maxLines = 1) }
                    TextButton(onClick = onOpenSettings) { Text("Ustawienia", maxLines = 1) }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
        ) {
            val compact = usesCompactDashboard(
                maxWidth.value, maxHeight.value, LocalDensity.current.fontScale
            )
            val measurementHeader: @Composable () -> Unit = {
                if (DashboardPresentation.showUsbSelector(uiState.isConnected, advancedMode, showUsbDetails)) DeviceSelectionSection(
                    deviceList = uiState.deviceList,
                    showDetails = advancedMode,
                    selectedDeviceName = uiState.selectedDeviceName,
                    onScanClick = { viewModel.scanDevices() },
                    onSelectDevice = { viewModel.selectDevice(it) },
                    onRequestPermission = { deviceName ->
                        requestUsbPermission(context, deviceName)
                    }
                )

                if (advancedMode && uiState.isConnected) {
                    TextButton(onClick = { showUsbDetails = !showUsbDetails }) {
                        Text(if (showUsbDetails) "Ukryj urządzenia USB" else "Pokaż urządzenia USB", fontSize = 11.sp)
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))

                ControlsToolbar(
                    baudRate = uiState.baudRate,
                    showBaud = advancedMode,
                    fixedHid = uiState.deviceList.firstOrNull { it.deviceName == uiState.selectedDeviceName }?.let {
                        UsbSerialManager.isCh9329(it.vendorId, it.productId)
                    } == true,
                    isConnected = uiState.isConnected,
                    baudDropdownExpanded = baudDropdownExpanded,
                    onBaudExpandedChange = { baudDropdownExpanded = it },
                    onSelectBaud = { baud ->
                        viewModel.setBaudRate(baud)
                        baudDropdownExpanded = false
                    },
                    onConnectClick = {
                        val devName = uiState.selectedDeviceName
                        if (devName != null) {
                            requestUsbPermissionAndConnect(context, devName, viewModel)
                        } else {
                            Toast.makeText(context, "Wybierz urządzenie USB!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDisconnectClick = { viewModel.disconnect() },
                    onClearStatsClick = {
                        if (uiState.captureCount > 0) resetConfirmation = true
                        else { frozenChart = null; viewModel.clearStats() }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                MultimeterDisplay(
                    reading = displayReading,
                    isConnected = uiState.isConnected,
                    modifier = Modifier.fillMaxWidth(),
                    measurementPaused = uiState.measurementPaused,
                    onExpand = { showLargeDisplay = true },
                    autoHeld = uiState.heldReading != null
                )

                if (uiState.heldReading != null) TextButton(onClick = viewModel::releaseAutoHold, modifier = Modifier.fillMaxWidth()) { Text("Auto Hold: wznów wyświetlacz") }
                CaptureToolbar(
                    isConnected = uiState.isConnected,
                    paused = uiState.measurementPaused,
                    captureCount = uiState.captureCount,
                    saving = uiState.saving,
                    onTogglePause = viewModel::toggleMeasurementPause,
                    onSnapshot = viewModel::saveSnapshot,
                    onSaveSeries = viewModel::saveSeries
                )
                if (DashboardPresentation.showAutomationTools(advancedMode, uiState.alarmRule != null || uiState.autoCapture.active, uiState.recorder.active, uiState.recorder.pending || uiState.autoCapture.pending)) MeasurementToolsBar(
                    alarm = uiState.alarmRule,
                    alarmStatus = uiState.alarmStatus,
                    recorder = uiState.recorder,
                    onAlarm = { showAlarm = true },
                    onRecorder = { showRecorder = true },
                    onProfiles = if (advancedMode) ({ showProfiles = true }) else null,
                    onStability = if (advancedMode) ({ showStability = true }) else null,
                    onTests = if (advancedMode || uiState.autoCapture.active || uiState.autoCapture.pending) ({ showTests = true }) else null,
                    stabilitySummary = if (advancedMode) uiState.stabilityResult?.let { "Stabilność: " + it.status.label } else null,
                    testSummary = if (uiState.autoCapture.active || uiState.autoCapture.pending) autoCaptureLabel(uiState.autoCapture) else if (advancedMode) uiState.relativeResult?.let { "Δ " + String.format(Locale.US, "%.6g", it.delta) + " " + it.unit } else null
                )

                Spacer(modifier = Modifier.height(6.dp))

                StatisticsCard(
                    min = uiState.minReading,
                    max = uiState.maxReading,
                    avg = uiState.avgReading,
                    packets = uiState.totalPackets,
                    unit = uiState.readingHistory.firstOrNull()?.unit ?: uiState.latestReading?.unit ?: ""
                )

                Spacer(modifier = Modifier.height(12.dp))

            }
            val dashboardTabs: @Composable () -> Unit = {
                val visibleTabs = DashboardPresentation.tabs(advancedMode)
                TabRow(selectedTabIndex = visibleTabs.indexOf(selectedTab).coerceAtLeast(0)) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(if (compact) "Pomiary" else "Historia (${uiState.readingHistory.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("Wykres") }
                    )
                    if (advancedMode) Tab(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        text = { Text(if (compact) "USB" else "USB RAW", maxLines = 1) }
                    )
                    Tab(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        text = { Text(if (compact) "Zapisane" else "Zapisane (${uiState.savedRecords.size})", maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    )
                }
            }
            Column(Modifier.fillMaxSize()) {
                // Compact windows keep navigation visible and dedicate the entire
                // remaining surface to the selected tab, rather than starving the chart.
                if (compact) dashboardTabs()
                if (!compact && selectedTab != 3) measurementHeader()
                if (!compact) dashboardTabs()
                Spacer(modifier = Modifier.height(8.dp))
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (selectedTab) {
                        0 -> HistoryListSection(
                            history = uiState.readingHistory,
                            header = if (compact) measurementHeader else null
                        )
                        1 -> MeasurementChartView(
                            readings = chartReadings,
                            paused = frozenChart != null,
                            isConnected = uiState.isConnected,
                            hasLiveReading = uiState.latestReading != null && !uiState.measurementPaused,
                            expanded = false,
                            onTogglePause = toggleChartPause,
                            onToggleExpand = { chartExpanded = true },
                            modifier = Modifier.fillMaxSize(),
                            automationStatus = automationStatus,
                            automationAlarm = uiState.alarmStatus.outside,
                            advancedMode = advancedMode
                        )
                        2 -> RawConsoleSection(
                            logs = uiState.logs,
                            rawHex = uiState.rawHexLogs,
                            onClearLogs = { viewModel.clearLogs() },
                            onReception = { showUsbReception = true },
                            onExport = { diagnosticLogs = true; diagnosticRaw = false; showDiagnosticsExport = true }
                        )
                        3 -> SavedMeasurementsView(
                            records = uiState.savedRecords,
                            onOpen = viewModel::openRecord,
                            onExport = exportCsv,
                            onDelete = viewModel::deleteRecord,
                            advancedMode = advancedMode,
                            onCompare = { showComparison = true }
                        )
                    }
                }
            }
        }
    }

    if (showDiagnosticsExport && advancedMode) {
        AlertDialog(onDismissRequest = { showDiagnosticsExport = false },title = { Text("Eksport diagnostyki USB") },
            text = { Column {
                Text("Zapisz lokalny JSON z jakością odbioru i deskryptorami wybranego urządzenia. Aplikacja nie wysyła pliku do internetu.")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(diagnosticLogs,{ diagnosticLogs = it })
                    Text("Logi operacyjne (bez odczytów)")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(diagnosticRaw,{ diagnosticRaw = it })
                    Text("Dołącz surowe ramki")
                }
                Text("Surowe ramki mogą zawierać dane pomiarowe i identyfikatory urządzenia. Sprawdź plik przed udostępnieniem.",
                    style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = { TextButton(onClick = {
                showDiagnosticsExport = false
                diagnosticLauncher.launch("UT61D_diagnostyka_${System.currentTimeMillis()}.json")
            }) { Text("Zapisz JSON") } },
            dismissButton = { TextButton(onClick = { showDiagnosticsExport = false }) { Text("Anuluj") } })
    }
    if (showUsbReception && advancedMode) {
        UsbReceptionDialog(uiState.reception, uiState.isConnected, uiState.lastUsbTarget,
            profileId = uiState.meterProfileId, onSelectProfile = viewModel::selectMeterProfile,
            canRetry = !uiState.isConnected && !uiState.backgroundStarting && !uiState.backgroundRecording && !uiState.recorder.active && !uiState.recorder.pending,
            onRetry = viewModel::reconnectLastUsb, onDismiss = { showUsbReception = false })
    }
    if (showComparison && advancedMode) {
        SessionComparisonDialog(uiState.savedRecords, viewModel::loadRecordForComparison,
            onDismiss = { showComparison = false })
    }
    if (showProfiles && advancedMode) {
        ProfileManagerDialog(uiState.profiles, uiState.alarmRule ?: uiState.alarmDraft,
            uiState.recorder, uiState.stabilityConfig, uiState.alarmRule != null,
            onSave = viewModel::saveProfile, onApply = viewModel::applyProfile, onDelete = viewModel::deleteProfile,
            onDismiss = { showProfiles = false })
    }
    if (showStability && advancedMode) {
        StabilityDialog(uiState.latestReading?.takeIf { uiState.isConnected && !uiState.measurementPaused },
            uiState.stabilityConfig, uiState.stabilityResult,
            onStart = viewModel::startStability, onStop = viewModel::stopStability,
            onDismiss = { showStability = false })
    }
    if (showTests && (advancedMode || uiState.autoCapture.active || uiState.autoCapture.pending || uiState.heldReading != null)) {
        MeasurementTestsDialog(uiState.latestReading?.takeIf { uiState.isConnected && !uiState.measurementPaused },
            uiState.passFailConfig, uiState.passFailResult, uiState.reference, uiState.relativeResult,
            uiState.autoCapture, uiState.heldReading != null,
            onPass = viewModel::configurePassFail, onClearPass = viewModel::clearPassFail,
            onArm = viewModel::armAutoCapture, onCancelAuto = viewModel::cancelAutoCapture,
            onRetry = viewModel::retryAutoSnapshot, onReleaseHold = viewModel::releaseAutoHold,
            onReference = viewModel::captureReference, onClearReference = viewModel::clearReference,
            onDismiss = { showTests = false })
    }
    if (showLargeDisplay) {
        LargeReadingDialog(displayReading, uiState.isConnected, uiState.measurementPaused,
            automationStatus = automationStatus, alarmActive = uiState.alarmStatus.outside,
            canSnapshot = (uiState.captureCount > 0 || uiState.heldReading != null) && !uiState.saving,
            autoHeld = uiState.heldReading != null, onReleaseHold = viewModel::releaseAutoHold,
            onTogglePause = viewModel::toggleMeasurementPause, onSnapshot = viewModel::saveSnapshot,
            onDismiss = { showLargeDisplay = false })
    }
    if (showAlarm) {
        AlarmSetupDialog(
            reading = uiState.latestReading?.takeIf { uiState.isConnected && !uiState.measurementPaused },
            rule = uiState.alarmRule,
            draft = uiState.alarmDraft,
            status = uiState.alarmStatus,
            onArm = viewModel::armAlarm,
            onDisable = viewModel::disableAlarm,
            onClearDraft = viewModel::clearAlarmDraft,
            onTest = viewModel::testAlarm,
            onOpenJournal = { showAlarm = false; showAlarmJournal = true },
            onDismiss = { showAlarm = false }
        )
    }
    if (showAlarmJournal) {
        AlarmJournalDialog(uiState.alarmEvents,
            onExport = { journalLauncher.launch("UT61D_alarmy.csv") },
            onClear = viewModel::clearAlarmEvents,
            onDismiss = { showAlarmJournal = false })
    }
    if (showRecorder) {
        RecorderSetupDialog(uiState.recorder, uiState.isConnected, uiState.measurementPaused,
            onStart = { viewModel.startRecording(it) }, onStop = viewModel::stopRecording,
            backgroundStarting = uiState.backgroundStarting, backgroundRecording = uiState.backgroundRecording,
            onStartBackground = startBackground,
            onRetry = viewModel::retryRecordingSave, onDismiss = { showRecorder = false })
    }

    if (resetConfirmation) {
        AlertDialog(
            onDismissRequest = { resetConfirmation = false },
            title = { Text("Rozpocząć nową serię?") },
            text = { Text("Reset wyczyści bufor bieżących ${uiState.captureCount} pomiarów. Zapisy w archiwum pozostaną. Jeśli chcesz zachować pomiary, najpierw użyj Zapisz serię.") },
            confirmButton = { TextButton(onClick = {
                resetConfirmation = false
                frozenChart = null
                viewModel.clearStats()
            }) { Text("Reset") } },
            dismissButton = { TextButton(onClick = { resetConfirmation = false }) { Text("Anuluj") } }
        )
    }

    uiState.openedRecord?.let { record ->
        SavedMeasurementDialog(record, viewModel::closeRecord, exportCsv, exportPng, advancedMode = advancedMode,
            onUpdateDetails = { viewModel.updateSession(record.summary.id, it) }, onExportJson = exportJson,
            onExportPdf = exportPdf,
            photoBusy = uiState.photoBusy,
            onSelectPhoto = { pendingPhotoId = record.summary.id; photoPicker.launch("image/*") },
            onRemovePhoto = { viewModel.deleteSessionPhoto(record.summary.id) },
            onExportPhoto = { pendingPhotoExportId = record.summary.id; photoExporter.launch("UT61D_${record.summary.savedAt}.jpg") },
            loadPhoto = { viewModel.loadSessionPhoto(record.summary.id) })
    }

    if (chartExpanded) {
        Dialog(
            onDismissRequest = { chartExpanded = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            MeasurementChartView(
                readings = chartReadings,
                paused = frozenChart != null,
                isConnected = uiState.isConnected,
                hasLiveReading = uiState.latestReading != null && !uiState.measurementPaused,
                expanded = true,
                onTogglePause = toggleChartPause,
                onToggleExpand = { chartExpanded = false },
                modifier = Modifier.fillMaxSize().padding(8.dp),
                automationStatus = automationStatus,
                automationAlarm = uiState.alarmStatus.outside,
                advancedMode = advancedMode
            )
        }
    }
}

@Composable
private fun DeviceSelectionSection(
    deviceList: List<UsbDeviceItem>,
    showDetails: Boolean,
    selectedDeviceName: String?,
    onScanClick: () -> Unit,
    onSelectDevice: (String) -> Unit,
    onRequestPermission: (String) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Urządzenia USB (${deviceList.size}):", fontWeight = FontWeight.SemiBold)
                Button(onClick = onScanClick) {
                    Text("Skanuj")
                }
            }

            if (deviceList.isEmpty()) {
                Text(
                    text = "Nie wykryto urządzeń USB. Podłącz kabel z przejściówką OTG.",
                    fontSize = 12.sp,
                    color = Color.Red,
                    modifier = Modifier.padding(top = 4.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.height(80.dp)) {
                    items(deviceList) { item ->
                        val isSelected = item.deviceName == selectedDeviceName
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectDevice(item.deviceName) }
                                .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .padding(6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "${item.productName} (${if (item.isKnownWchOrUnitDevice) "★ Kabel WCH/UNI-T" else "USB"})",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                                if (showDetails) Text(
                                    text = "VID: 0x${item.vendorId.toString(16).uppercase(Locale.US)} PID: 0x${item.productId.toString(16).uppercase(Locale.US)}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                            if (isSelected && showDetails) {
                                OutlinedButton(onClick = { onRequestPermission(item.deviceName) }) {
                                    Text("Uprawnienia USB", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ControlsToolbar(
    baudRate: Int,
    showBaud: Boolean,
    fixedHid: Boolean,
    isConnected: Boolean,
    baudDropdownExpanded: Boolean,
    onBaudExpandedChange: (Boolean) -> Unit,
    onSelectBaud: (Int) -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onClearStatsClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (showBaud) Arrangement.SpaceBetween else Arrangement.End,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showBaud) Box {
            OutlinedButton(onClick = { onBaudExpandedChange(true) }, enabled = !fixedHid) {
                Text(if (fixedHid) "HID • 9600 8N1" else "Prędkość: $baudRate 8N1")
            }
            DropdownMenu(
                expanded = baudDropdownExpanded && !fixedHid,
                onDismissRequest = { onBaudExpandedChange(false) }
            ) {
                listOf(9600, 19200, 2400, 115200).forEach { speed ->
                    DropdownMenuItem(
                        text = { Text("$speed baud") },
                        onClick = { onSelectBaud(speed) }
                    )
                }
            }
        }

        Row {
            if (isConnected) {
                Button(
                    onClick = onDisconnectClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF1744))
                ) {
                    Text("Rozłącz")
                }
            } else {
                Button(
                    onClick = onConnectClick,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                ) {
                    Text("Połącz")
                }
            }

            Spacer(modifier = Modifier.width(6.dp))

            OutlinedButton(onClick = onClearStatsClick) {
                Text("Reset")
            }
        }
    }
}

@Composable
private fun StatisticsCard(
    min: Double?,
    max: Double?,
    avg: Double?,
    packets: Long,
    unit: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceAround
        ) {
            StatItem(label = "MIN", value = min?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---")
            StatItem(label = "MAX", value = max?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---")
            StatItem(label = "ŚR. (100)", value = avg?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---")
            StatItem(label = "RAMKI", value = packets.toString())
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HistoryListSection(
    history: List<Ut61dReading>,
    header: (@Composable () -> Unit)? = null
) {
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }

    if (history.isEmpty() && header == null) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Brak odebranych pomiarów. Naciśnij 'Połącz'.", color = Color.Gray)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            if (header != null) {
                item { Column { header() } }
                item {
                    Text("Historia (${history.size})", fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(vertical = 8.dp))
                }
            }
            if (history.isEmpty()) {
                item {
                    Text("Brak odebranych pomiarów. Naciśnij 'Połącz'.", color = Color.Gray,
                        modifier = Modifier.padding(vertical = 12.dp))
                }
            }
            items(history) { reading ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp, horizontal = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = dateFormat.format(Date(reading.timestamp)),
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = Color.Gray
                    )

                    Text(
                        text = "${reading.formattedValue} ${reading.unit}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = listOfNotNull(
                            if (reading.isAc) "AC" else if (reading.isDc) "DC" else null,
                            if (reading.isHold) "HOLD" else null,
                            if (reading.isMax) "MAX" else null,
                            if (reading.isMin) "MIN" else null
                        ).joinToString(" "),
                        fontSize = 10.sp,
                        color = Color.DarkGray
                    )
                }
            }
        }
    }
}

@Composable
private fun RawConsoleSection(
    logs: List<String>,
    rawHex: List<String>,
    onClearLogs: () -> Unit,
    onReception: () -> Unit,
    onExport: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = onReception) { Text("Jakość USB", fontSize = 11.sp) }
            OutlinedButton(onClick = onExport) { Text("Eksport", fontSize = 11.sp) }
            OutlinedButton(onClick = onClearLogs) { Text("Wyczyść logi", fontSize = 10.sp) }
        }

        Spacer(modifier = Modifier.height(4.dp))

        val combinedLogs = remember(logs, rawHex) { (logs + rawHex).takeLast(100) }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1E1E1E), RoundedCornerShape(8.dp))
                .padding(8.dp)
        ) {
            items(combinedLogs) { line ->
                Text(
                    text = line,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = if (line.startsWith("RAW") || line.startsWith("HID") || line.startsWith("UART")) Color(0xFF80CBC4) else Color(0xFFC3E88D)
                )
            }
        }
    }
}

private fun requestUsbPermission(context: Context, deviceName: String) {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    val device = usbManager.deviceList[deviceName] ?: return

    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_MUTABLE
    } else {
        0
    }

    val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
    val permissionIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
    usbManager.requestPermission(device, permissionIntent)
}

private fun requestUsbPermissionAndConnect(
    context: Context,
    deviceName: String,
    viewModel: Ut61dViewModel
) {
    val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    val device = usbManager.deviceList[deviceName] ?: return

    if (usbManager.hasPermission(device)) {
        viewModel.connectSelectedDevice()
    } else {
        requestUsbPermission(context, deviceName)
    }
}
