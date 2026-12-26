package com.wadamski.ut61dconnect

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.wadamski.ut61dconnect.ui.theme.UT61DConnectTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            UT61DConnectTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    UsbDiagnosticScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

private const val ACTION_USB_PERMISSION = "com.wadamski.ut61dconnect.USB_PERMISSION"

@Composable
fun UsbDiagnosticScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val usbManager = remember { context.getSystemService(Context.USB_SERVICE) as UsbManager }

    var deviceList by remember { mutableStateOf<List<UsbDevice>>(emptyList()) }
    var permissionStatusText by remember { mutableStateOf("Brak zgłoszeń") }
    var activeReadingDevice by remember { mutableStateOf<UsbDevice?>(null) }

    fun refreshDevices() {
        deviceList = usbManager.deviceList.values.toList()
    }

    LaunchedEffect(Unit) {
        refreshDevices()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (intent.action == ACTION_USB_PERMISSION) {
                    val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val devName = device?.deviceName ?: "Nieznane urządzenie"
                    permissionStatusText = if (granted) {
                        "Zgoda PRZYZNANA dla: $devName (VID=0x${"%04X".format(device?.vendorId ?: 0)}, PID=0x${"%04X".format(device?.productId ?: 0)})"
                    } else {
                        "Zgoda ODRZUCONA dla: $devName"
                    }
                    refreshDevices()
                }
            }
        }

        val filter = IntentFilter(ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    fun requestPermission(device: UsbDevice) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(context.packageName)
        val pendingIntent = PendingIntent.getBroadcast(context, 0, intent, flags)
        usbManager.requestPermission(device, pendingIntent)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text(
            text = "UT61D+ Connect - Diagnostyka USB",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { refreshDevices() }) {
                Text("Odśwież listę USB")
            }
            Text(
                text = "Wykryto urządzeń: ${deviceList.size}",
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = "Ostatni status zgody:",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                Text(
                    text = permissionStatusText,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (activeReadingDevice != null) {
            UsbRawDataView(
                device = activeReadingDevice!!,
                usbManager = usbManager,
                onStopReading = { activeReadingDevice = null }
            )
        } else if (deviceList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text("Brak podłączonych urządzeń USB Host.")
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(deviceList, key = { it.deviceName }) { device ->
                    UsbDeviceCard(
                        device = device,
                        hasPermission = usbManager.hasPermission(device),
                        onRequestPermission = { requestPermission(device) },
                        onStartReading = { activeReadingDevice = device }
                    )
                }
            }
        }
    }
}

@Composable
fun UsbDeviceCard(
    device: UsbDevice,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartReading: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            val vidHex = "0x%04X".format(device.vendorId)
            val pidHex = "0x%04X".format(device.productId)
            val isWch = device.vendorId == 0x1A86

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isWch) "★ Urządzenie WCH (Kabel UNI-T)" else "Urządzenie USB",
                        fontWeight = FontWeight.Bold,
                        color = if (isWch) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = device.deviceName,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                }

                Surface(
                    color = if (hasPermission) Color(0xFF2E7D32) else Color(0xFFC62828),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = if (hasPermission) "ZGODA: TAK" else "ZGODA: BRAK",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text("Producent: ${device.manufacturerName ?: "Brak danych"}", fontSize = 13.sp)
            Text("Produkt: ${device.productName ?: "Brak danych"}", fontSize = 13.sp)
            Text("VID: $vidHex (${device.vendorId}) | PID: $pidHex (${device.productId})", fontSize = 13.sp, fontFamily = FontFamily.Monospace)
            Text("Klasa: ${usbClassName(device.deviceClass)} (${device.deviceClass}), Subklasa: ${device.deviceSubclass}, Protokół: ${device.deviceProtocol}", fontSize = 13.sp)
            Text("Liczba interfejsów: ${device.interfaceCount}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRequestPermission,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (hasPermission) "Poproś ponownie o zgodę" else "Poproś o zgodę USB", fontSize = 12.sp)
                }

                if (hasPermission) {
                    Button(
                        onClick = onStartReading,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Rozpocznij odbiór (Raw)", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(8.dp))

            Text("Szczegóły interfejsów i endpointów:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)

            for (i in 0 until device.interfaceCount) {
                val iface = device.getInterface(i)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Column(modifier = Modifier.padding(8.dp)) {
                        Text(
                            text = "Interfejs #$i (ID=${iface.id}): Klasa=${usbClassName(iface.interfaceClass)} (${iface.interfaceClass}), Subklasa=${iface.interfaceSubclass}, Protokół=${iface.interfaceProtocol}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(text = "  Liczba endpointów: ${iface.endpointCount}", fontSize = 12.sp)

                        for (j in 0 until iface.endpointCount) {
                            val ep = iface.getEndpoint(j)
                            val dirStr = if (ep.direction == UsbConstants.USB_DIR_IN) "IN (od urządzenia do tabletu)" else "OUT (od tabletu do urządzenia)"
                            val typeStr = when (ep.type) {
                                UsbConstants.USB_ENDPOINT_XFER_INT -> "INTERRUPT"
                                UsbConstants.USB_ENDPOINT_XFER_BULK -> "BULK"
                                UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "CONTROL"
                                UsbConstants.USB_ENDPOINT_XFER_ISOC -> "ISOCHRONOUS"
                                else -> "INNY (${ep.type})"
                            }
                            Text(
                                text = "    • Endpoint #$j (Adres: 0x${"%02X".format(ep.address)}): Kierunek=$dirStr, Typ=$typeStr, MaxPacketSize=${ep.maxPacketSize} B, Interval=${ep.interval}",
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun UsbRawDataView(
    device: UsbDevice,
    usbManager: UsbManager,
    onStopReading: () -> Unit
) {
    var logs by remember { mutableStateOf<List<String>>(emptyList()) }
    var totalBytes by remember { mutableLongStateOf(0L) }
    var totalPackets by remember { mutableLongStateOf(0L) }
    var connectionStatus by remember { mutableStateOf("Łączenie...") }
    var isReading by remember { mutableStateOf(true) }
    var activeConnection by remember { mutableStateOf<UsbDeviceConnection?>(null) }
    var outEndpointState by remember { mutableStateOf<UsbEndpoint?>(null) }

    val dateFormat = remember { SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()) }

    fun addLog(msg: String) {
        val timestamp = dateFormat.format(Date())
        logs = (listOf("[$timestamp] $msg") + logs).take(50)
    }

    fun sendCh9329SetBaud(baud: Int) {
        val conn = activeConnection
        val outEp = outEndpointState
        if (conn == null || outEp == null) {
            addLog("BŁĄD SET BAUD: Brak połączenia OUT.")
            return
        }
        val cmd = ByteArray(64)
        val baudBytes = ByteBuffer.allocate(4).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(baud).array()
        val payload = byteArrayOf(
            0x57.toByte(), 0xAB.toByte(), 0x00, 0x22, 0x07,
            baudBytes[0], baudBytes[1], baudBytes[2], baudBytes[3],
            0x00, // Parity None
            0x00, // Stop 1 bit
            0x08  // Data 8 bits
        )
        // Obliczenie SUM
        var sum = 0
        for (i in 2 until payload.size) {
            sum += payload[i].toInt() and 0xFF
        }
        val fullPayload = payload + (sum and 0xFF).toByte()
        System.arraycopy(fullPayload, 0, cmd, 0, fullPayload.size)

        val sent = conn.bulkTransfer(outEp, cmd, cmd.size, 1000)
        if (sent >= 0) {
            addLog("USTAWIONO PRĘDKOŚĆ $baud BAUD (Wyślij 64B OK)")
        } else {
            addLog("BŁĄD USTAWIENIA BAUD $baud: $sent")
        }
    }

    fun sendCh9329Reset() {
        val conn = activeConnection
        val outEp = outEndpointState
        if (conn == null || outEp == null) {
            addLog("BŁĄD RESET: Brak połączenia OUT.")
            return
        }
        val cmd = ByteArray(64)
        cmd[0] = 0x57.toByte()
        cmd[1] = 0xAB.toByte()
        cmd[2] = 0x00
        cmd[3] = 0x02 // CMD Reset
        cmd[4] = 0x00
        cmd[5] = 0x02 // SUM
        val sent = conn.bulkTransfer(outEp, cmd, cmd.size, 1000)
        if (sent >= 0) {
            addLog("WYSŁANO CH9329 RESET ($sent B)")
        } else {
            addLog("BŁĄD WYSYŁANIA RESET: $sent")
        }
    }

    LaunchedEffect(isReading) {
        if (!isReading) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            val connection: UsbDeviceConnection? = usbManager.openDevice(device)
            if (connection == null) {
                withContext(Dispatchers.Main) {
                    connectionStatus = "BŁĄD: Nie można otworzyć połączenia z urządzeniem."
                    addLog("Nie udało się otworzyć połączenia z urządzeniem.")
                }
                return@withContext
            }

            if (device.interfaceCount == 0) {
                withContext(Dispatchers.Main) {
                    connectionStatus = "BŁĄD: Urządzenie nie posiada interfejsów."
                }
                connection.close()
                return@withContext
            }

            val iface: UsbInterface = device.getInterface(0)
            val claimed = connection.claimInterface(iface, true)
            if (!claimed) {
                withContext(Dispatchers.Main) {
                    connectionStatus = "BŁĄD: Nie udało się zająć interfejsu #0 (claimInterface failed)."
                    addLog("Błąd claimInterface")
                }
                connection.close()
                return@withContext
            }

            var inEndpoint: UsbEndpoint? = null
            var outEndpoint: UsbEndpoint? = null
            for (i in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(i)
                if (ep.direction == UsbConstants.USB_DIR_IN && inEndpoint == null) {
                    inEndpoint = ep
                } else if (ep.direction == UsbConstants.USB_DIR_OUT && outEndpoint == null) {
                    outEndpoint = ep
                }
            }

            if (inEndpoint == null) {
                withContext(Dispatchers.Main) {
                    connectionStatus = "BŁĄD: Nie znaleziono endpointa IN w interfejsie #0."
                }
                connection.releaseInterface(iface)
                connection.close()
                return@withContext
            }

            withContext(Dispatchers.Main) {
                activeConnection = connection
                outEndpointState = outEndpoint
                connectionStatus = "POŁĄCZONO. Odsłuch na Endpoint 0x${"%02X".format(inEndpoint.address)} (MaxPacket: ${inEndpoint.maxPacketSize} B)..."
                addLog("Rozpoczęto nasłuch na Endpoint 0x${"%02X".format(inEndpoint.address)}")
            }

            val packetSize = inEndpoint.maxPacketSize.coerceAtLeast(64)
            val buffer = ByteArray(packetSize)

            val request = UsbRequest()
            val byteBuffer = ByteBuffer.wrap(buffer)
            request.initialize(connection, inEndpoint)

            try {
                while (isActive && isReading) {
                    // Próba #1: bulkTransfer
                    val bytesRead = connection.bulkTransfer(inEndpoint, buffer, buffer.size, 300)
                    if (bytesRead > 0) {
                        val data = buffer.copyOf(bytesRead)
                        val hexStr = data.joinToString(" ") { "%02X".format(it) }
                        val asciiStr = data.map { b ->
                            val c = b.toInt().toChar()
                            if (c in ' '..'~') c else '.'
                        }.joinToString("")

                        withContext(Dispatchers.Main) {
                            totalBytes += bytesRead
                            totalPackets += 1
                            addLog("[$bytesRead B] HEX: $hexStr  |  ASCII: $asciiStr")
                        }
                    } else {
                        // Próba #2: UsbRequest
                        byteBuffer.clear()
                        val queued = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            request.queue(byteBuffer)
                        } else {
                            @Suppress("DEPRECATION")
                            request.queue(byteBuffer, packetSize)
                        }
                        if (queued) {
                            val req = connection.requestWait()
                            if (req == request) {
                                val position = byteBuffer.position()
                                if (position > 0) {
                                    val data = buffer.copyOf(position)
                                    val hexStr = data.joinToString(" ") { "%02X".format(it) }
                                    val asciiStr = data.map { b ->
                                        val c = b.toInt().toChar()
                                        if (c in ' '..'~') c else '.'
                                    }.joinToString("")

                                    withContext(Dispatchers.Main) {
                                        totalBytes += position
                                        totalPackets += 1
                                        addLog("[REQ $position B] HEX: $hexStr  |  ASCII: $asciiStr")
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    addLog("Błąd odczytu: ${e.message}")
                }
            } finally {
                request.close()
                connection.releaseInterface(iface)
                connection.close()
                withContext(Dispatchers.Main) {
                    activeConnection = null
                    outEndpointState = null
                    connectionStatus = "ROZŁĄCZONO."
                    addLog("Rozłączono i zwolniono połączenie USB.")
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Podgląd Surowych Danych (Raw USB)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = {
                    isReading = false
                    onStopReading()
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Zatrzymaj i Wróć")
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Text("Status: $connectionStatus", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                Text("Odebrane pakiety: $totalPackets  |  Łącznie bajtów: $totalBytes B", fontSize = 12.sp, fontFamily = FontFamily.Monospace)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text("Przetestuj prędkości portu UART w CH9329:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
        Spacer(modifier = Modifier.height(4.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { sendCh9329SetBaud(9600) },
                modifier = Modifier.weight(1f)
            ) {
                Text("9600", fontSize = 11.sp)
            }
            Button(
                onClick = { sendCh9329SetBaud(19200) },
                modifier = Modifier.weight(1f)
            ) {
                Text("19200", fontSize = 11.sp)
            }
            Button(
                onClick = { sendCh9329SetBaud(2400) },
                modifier = Modifier.weight(1f)
            ) {
                Text("2400", fontSize = 11.sp)
            }
            Button(
                onClick = { sendCh9329SetBaud(115200) },
                modifier = Modifier.weight(1f)
            ) {
                Text("115200", fontSize = 11.sp)
            }
            Button(
                onClick = { sendCh9329Reset() },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                modifier = Modifier.weight(1f)
            ) {
                Text("Reset", fontSize = 11.sp)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text("Dziennik odebranych ramek (Hex / ASCII):", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Spacer(modifier = Modifier.height(4.dp))

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            color = Color(0xFF1E1E1E),
            shape = RoundedCornerShape(8.dp)
        ) {
            if (logs.isEmpty()) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text("Oczekiwanie na przychodzące pakiety danych z multimetru...", color = Color.Gray, fontSize = 12.sp)
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(logs) { log ->
                        Text(
                            text = log,
                            color = Color(0xFF00FF66),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }
    }
}

private fun usbClassName(cls: Int): String {
    return when (cls) {
        UsbConstants.USB_CLASS_PER_INTERFACE -> "PER_INTERFACE (0)"
        UsbConstants.USB_CLASS_AUDIO -> "AUDIO (1)"
        UsbConstants.USB_CLASS_COMM -> "COMM/CDC (2)"
        UsbConstants.USB_CLASS_HID -> "HID (3)"
        UsbConstants.USB_CLASS_PHYSICA -> "PHYSICAL (5)"
        UsbConstants.USB_CLASS_STILL_IMAGE -> "STILL_IMAGE (6)"
        UsbConstants.USB_CLASS_PRINTER -> "PRINTER (7)"
        UsbConstants.USB_CLASS_MASS_STORAGE -> "MASS_STORAGE (8)"
        UsbConstants.USB_CLASS_HUB -> "HUB (9)"
        UsbConstants.USB_CLASS_CDC_DATA -> "CDC_DATA (10)"
        UsbConstants.USB_CLASS_CSCID -> "SMART_CARD (11)"
        UsbConstants.USB_CLASS_CONTENT_SEC -> "CONTENT_SEC (13)"
        UsbConstants.USB_CLASS_VIDEO -> "VIDEO (14)"
        UsbConstants.USB_CLASS_WIRELESS_CONTROLLER -> "WIRELESS (224)"
        UsbConstants.USB_CLASS_MISC -> "MISC (239)"
        UsbConstants.USB_CLASS_APP_SPEC -> "APP_SPEC (254)"
        UsbConstants.USB_CLASS_VENDOR_SPEC -> "VENDOR_SPEC (255)"
        else -> "UNKNOWN ($cls)"
    }
}
