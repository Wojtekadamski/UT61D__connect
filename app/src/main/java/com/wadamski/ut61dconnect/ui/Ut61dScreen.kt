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
import androidx.compose.material3.Switch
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
import com.wadamski.ut61dconnect.ui.components.DashboardMenu
import com.wadamski.ut61dconnect.ui.components.DashboardAction
import com.wadamski.ut61dconnect.ui.components.DashboardSection
import com.wadamski.ut61dconnect.ui.components.SecondaryPanel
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
    onOpenSettings: () -> Unit = {},
    onAdvancedModeChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(1) }
    var showMainMenu by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showRawConsole by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedTab) { selectedTab = DashboardPresentation.normalizeTab(selectedTab) }
    var frozenChart by remember { mutableStateOf<List<Ut61dReading>?>(null) }
    var chartExpanded by rememberSaveable { mutableStateOf(false) }
    var showLargeDisplay by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(advancedMode) { if (!advancedMode) showRawConsole = false }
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
                    TextButton(onClick = { showMainMenu = true }) { Text("Więcej ⋮", maxLines = 1) }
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

                Spacer(modifier = Modifier.height(4.dp))

                ControlsToolbar(
                    baudRate = uiState.baudRate,
                    showBaud = advancedMode && showUsbDetails,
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
                    onDisconnectClick = { viewModel.disconnect() }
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
                val activeTests = uiState.autoCapture.active || uiState.autoCapture.pending || uiState.heldReading != null
                if (DashboardPresentation.showAutomationTools(advancedMode, uiState.alarmRule != null || activeTests,
                    uiState.recorder.active || uiState.backgroundStarting, uiState.recorder.pending)) MeasurementToolsBar(
                    alarm = uiState.alarmRule,
                    alarmStatus = uiState.alarmStatus,
                    recorder = uiState.recorder,
                    onAlarm = { showAlarm = true },
                    onRecorder = { showRecorder = true },
                    showRecorder = uiState.recorder.active || uiState.recorder.pending || uiState.backgroundStarting,
                    onTests = if (activeTests) ({ showTests = true }) else null,
                    testSummary = if (activeTests) autoCaptureLabel(uiState.autoCapture) else null
                )

                Spacer(modifier = Modifier.height(6.dp))

                StatisticsCard(
                    min = uiState.minReading,
                    max = uiState.maxReading,
                    avg = uiState.avgReading,
                    packets = uiState.totalPackets,
                    unit = uiState.readingHistory.firstOrNull()?.unit ?: uiState.latestReading?.unit ?: "",
                    onReset = {
                        if (uiState.captureCount > 0) resetConfirmation = true
                        else { frozenChart = null; viewModel.clearStats() }
                    }
                )

                Spacer(modifier = Modifier.height(6.dp))

            }
            val dashboardTabs: @Composable () -> Unit = {
                val visibleTabs = DashboardPresentation.tabs(advancedMode)
                TabRow(selectedTabIndex = visibleTabs.indexOf(DashboardPresentation.normalizeTab(selectedTab))) {
                    Tab(selected = selectedTab != 3,onClick = { selectedTab = 1 },text = { Text("Wykres") })
                    Tab(selected = selectedTab == 3,onClick = { selectedTab = 3 },
                        text = { Text("Zapisane (${uiState.savedRecords.size})",maxLines = 1,overflow = TextOverflow.Ellipsis) })
                }
            }
            val liveChart: @Composable (Modifier) -> Unit = { chartModifier ->
                MeasurementChartView(
                    readings = chartReadings, paused = frozenChart != null,
                    isConnected = uiState.isConnected,
                    hasLiveReading = uiState.latestReading != null && !uiState.measurementPaused,
                    expanded = false,onTogglePause = toggleChartPause,onToggleExpand = { chartExpanded = true },
                    modifier = chartModifier,automationStatus = automationStatus,automationAlarm = uiState.alarmStatus.outside,
                    advancedMode = advancedMode
                )
            }
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp),verticalAlignment = Alignment.CenterVertically) {
                    Text("Tryb zaawansowany",modifier = Modifier.weight(1f),fontWeight = FontWeight.Medium)
                    Switch(checked = advancedMode,onCheckedChange = onAdvancedModeChange)
                }
                dashboardTabs()
                Spacer(Modifier.height(6.dp))
                if (selectedTab == 3) {
                    SavedMeasurementsView(uiState.savedRecords,viewModel::openRecord,exportCsv,viewModel::deleteRecord,
                        advancedMode = advancedMode,onCompare = { showComparison = true })
                } else if (compact) {
                    // The single live page always contains the connection and meter controls
                    // plus a chart of real height, even on a small phone or large font.
                    val chartHeight = (if (advancedMode) 440 else 320).dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
                    LazyColumn(Modifier.fillMaxSize(),verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item { Column { measurementHeader() } }
                        item { liveChart(Modifier.fillMaxWidth().height(chartHeight)) }
                    }
                } else {
                    measurementHeader()
                    liveChart(Modifier.fillMaxWidth().weight(1f))
                }
            }
        }
    }

    if (showMainMenu) {
        val sections = buildList {
            add(DashboardSection("Aplikacja",listOf(
                DashboardAction("Ustawienia","Motyw, czcionka, tryb zaawansowany, częstotliwość odczytu i kanał beta.",onOpenSettings)
            )))
            add(DashboardSection("Pomiary i wykres",listOf(
                DashboardAction("Historia bieżąca","Lista ostatnich odczytów z godziną i jednostką.") { showHistory = true },
                DashboardAction("Pełny ekran wykresu","Większy wykres, wygodne przewijanie i powiększanie.") { chartExpanded = true },
                DashboardAction("Duży wyświetlacz","Pokaż bieżący odczyt w dużym rozmiarze.") { showLargeDisplay = true }
            )))
            val actions = buildList {
                if (advancedMode || uiState.recorder.active || uiState.recorder.pending || uiState.backgroundStarting)
                    add(DashboardAction("Rejestrator","Automatycznie zapisuje odczyty przez zadany czas, opcjonalnie w tle.") { showRecorder = true })
                if (advancedMode || uiState.alarmRule != null)
                    add(DashboardAction("Alarm progowy","Dźwięk lub wibracja po przekroczeniu ustawionej granicy.") { showAlarm = true })
                if (advancedMode) {
                    add(DashboardAction("Profile pomiarów","Zapisz i wczytaj zestaw ustawień alarmu, rejestracji i stabilności.") { showProfiles = true })
                    add(DashboardAction("Test stabilności","Sprawdź, czy odczyt mieści się w dopuszczalnym zakresie wahań przez określony czas.") { showStability = true })
                }
                if (advancedMode || uiState.autoCapture.active || uiState.autoCapture.pending || uiState.heldReading != null)
                    add(DashboardAction("Testy pomiarowe","PASS/FAIL (tolerancja), automatyczne zatrzymanie lub zapis stabilnego odczytu i wartość odniesienia.") { showTests = true })
            }
            if (actions.isNotEmpty()) add(DashboardSection("Narzędzia pomiarowe",actions))
            if (DashboardPresentation.showRawInMenu(advancedMode)) add(DashboardSection("Połączenie USB",listOf(
                DashboardAction(if(showUsbDetails) "Ukryj szczegóły USB" else "Pokaż szczegóły USB",
                    "Wybór kabla, uprawnienia i ustawienia transportu.") { showUsbDetails = !showUsbDetails; selectedTab = 1 },
                DashboardAction("Jakość USB","Tempo odbioru, stan połączenia, przerwy i błędy ramek.") { showUsbReception = true },
                DashboardAction("USB RAW – logi techniczne","Surowe ramki, komunikaty sterownika i eksport diagnostyki.") { showRawConsole = true }
            )))
        }
        DashboardMenu(sections,onDismiss = { showMainMenu = false })
    }
    if (showHistory) SecondaryPanel("Historia bieżąca (${uiState.readingHistory.size})",onDismiss = { showHistory = false }) {
        HistoryListSection(uiState.readingHistory)
    }
    if (showRawConsole && advancedMode) SecondaryPanel("USB RAW – diagnostyka",onDismiss = { showRawConsole = false }) {
        RawConsoleSection(uiState.logs,uiState.rawHexLogs,onClearLogs = viewModel::clearLogs,
            onReception = { showUsbReception = true },
            onExport = { diagnosticLogs = true; diagnosticRaw = false; showDiagnosticsExport = true })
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
            onDismiss = { showAlarm = false },
            advancedMode = advancedMode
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
            title = { Text("Reset pomiarów?") },
            text = { Text("Reset wyczyści bufor bieżących ${uiState.captureCount} pomiarów, wykres i statystyki. Archiwum pozostanie bez zmian. Aktywna rejestracja automatyczna nie zostanie zatrzymana. Jeśli chcesz zachować bufor, najpierw użyj Zapisz serię.") },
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
    onDisconnectClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (showBaud) Arrangement.SpaceBetween else Arrangement.Center,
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

        Row(modifier = if (showBaud) Modifier else Modifier.fillMaxWidth(),
            horizontalArrangement = if (isConnected) Arrangement.End else Arrangement.Center) {
            if (isConnected) {
                OutlinedButton(onClick = onDisconnectClick) {
                    Text("Rozłącz")
                }
            } else {
                Button(
                    onClick = onConnectClick,
                    modifier = if (showBaud) Modifier else Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                ) {
                    Text("Połącz")
                }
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
    unit: String,
    onReset: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        val values = listOf(
            "MIN" to (min?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---"),
            "MAX" to (max?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---"),
            "ŚR. (100)" to (avg?.let { String.format(Locale.US, "%.6g %s", it, unit) } ?: "---"),
            "RAMKI" to packets.toString()
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(6.dp)) {
            val perRow = if (maxWidth.value < 360f * LocalDensity.current.fontScale.coerceAtLeast(1f)) 2 else 4
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment = Alignment.CenterVertically) {
                    Text("Statystyki",fontWeight = FontWeight.SemiBold,modifier = Modifier.weight(1f))
                    TextButton(onClick = onReset) { Text("Reset pomiarów") }
                }
                values.chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { (label,value) -> StatItem(label,value,Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier,horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun HistoryListSection(history: List<Ut61dReading>) {
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }
    if (history.isEmpty()) {
        Box(Modifier.fillMaxSize(),contentAlignment = Alignment.Center) {
            Text("Brak odebranych pomiarów. Połącz miernik.",color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    } else {
        LazyColumn(Modifier.fillMaxSize()) {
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
