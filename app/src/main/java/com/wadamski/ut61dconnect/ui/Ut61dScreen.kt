package com.wadamski.ut61dconnect.ui

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wadamski.ut61dconnect.usb.UsbSerialManager
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.ui.components.MultimeterDisplay
import com.wadamski.ut61dconnect.ui.components.MeasurementChartView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val ACTION_USB_PERMISSION = "com.wadamski.ut61dconnect.USB_PERMISSION"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Ut61dScreen(
    viewModel: Ut61dViewModel
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var frozenChart by remember { mutableStateOf<List<Ut61dReading>?>(null) }
    var chartExpanded by rememberSaveable { mutableStateOf(false) }
    val chartReadings = frozenChart ?: uiState.readingHistory
    val toggleChartPause: () -> Unit = {
        frozenChart = if (frozenChart == null) uiState.readingHistory.toList() else null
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
                        Text("UNI-T UT61D+ Connect", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (uiState.isConnected) "Status: Połączono" else "Status: Rozłączono",
                            fontSize = 12.sp,
                            color = if (uiState.isConnected) Color(0xFF00E676) else Color.LightGray
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { chartExpanded = true }) { Text("Wykres") }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(12.dp)
        ) {
            DeviceSelectionSection(
                deviceList = uiState.deviceList,
                selectedDeviceName = uiState.selectedDeviceName,
                onScanClick = { viewModel.scanDevices() },
                onSelectDevice = { viewModel.selectDevice(it) },
                onRequestPermission = { deviceName ->
                    requestUsbPermission(context, deviceName)
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            ControlsToolbar(
                baudRate = uiState.baudRate,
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
                onClearStatsClick = { frozenChart = null; viewModel.clearStats() }
            )

            Spacer(modifier = Modifier.height(12.dp))

            MultimeterDisplay(
                reading = uiState.latestReading,
                isConnected = uiState.isConnected,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            StatisticsCard(
                min = uiState.minReading,
                max = uiState.maxReading,
                avg = uiState.avgReading,
                packets = uiState.totalPackets,
                unit = uiState.latestReading?.unit ?: ""
            )

            Spacer(modifier = Modifier.height(12.dp))

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Historia (${uiState.readingHistory.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Wykres") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("USB RAW (${uiState.rawHexLogs.size})") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            when (selectedTab) {
                0 -> HistoryListSection(history = uiState.readingHistory)
                1 -> MeasurementChartView(
                    readings = chartReadings,
                    paused = frozenChart != null,
                    isConnected = uiState.isConnected,
                    hasLiveReading = uiState.latestReading != null,
                    expanded = false,
                    onTogglePause = toggleChartPause,
                    onToggleExpand = { chartExpanded = true },
                    modifier = Modifier.fillMaxSize()
                )
                2 -> RawConsoleSection(
                    logs = uiState.logs,
                    rawHex = uiState.rawHexLogs,
                    onClearLogs = { viewModel.clearLogs() }
                )
            }
        }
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
                hasLiveReading = uiState.latestReading != null,
                expanded = true,
                onTogglePause = toggleChartPause,
                onToggleExpand = { chartExpanded = false },
                modifier = Modifier.fillMaxSize().padding(8.dp)
            )
        }
    }
}

@Composable
private fun DeviceSelectionSection(
    deviceList: List<UsbDeviceItem>,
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
                            Column {
                                Text(
                                    text = "${item.productName} (${if (item.isKnownWchOrUnitDevice) "★ Kabel WCH/UNI-T" else "USB"})",
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = "VID: 0x${item.vendorId.toString(16).uppercase(Locale.US)} PID: 0x${item.productId.toString(16).uppercase(Locale.US)}",
                                    fontSize = 11.sp,
                                    color = Color.Gray
                                )
                            }
                            if (isSelected) {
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
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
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
            StatItem(label = "MIN", value = min?.let { String.format(Locale.US, "%.3f %s", it, unit) } ?: "---")
            StatItem(label = "MAX", value = max?.let { String.format(Locale.US, "%.3f %s", it, unit) } ?: "---")
            StatItem(label = "ŚR. (100)", value = avg?.let { String.format(Locale.US, "%.3f %s", it, unit) } ?: "---")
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
private fun HistoryListSection(history: List<Ut61dReading>) {
    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }

    if (history.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Brak odebranych pomiarów. Naciśnij 'Połącz'.", color = Color.Gray)
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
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
    onClearLogs: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Konsola diagnostyczna USB:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = onClearLogs) {
                Text("Wyczyść logi", fontSize = 10.sp)
            }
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
