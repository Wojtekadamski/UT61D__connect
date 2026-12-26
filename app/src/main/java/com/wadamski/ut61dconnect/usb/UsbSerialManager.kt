package com.wadamski.ut61dconnect.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.util.Log
import com.hoho.android.usbserial.driver.Ch34xSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialDriver
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.parser.Ut61dParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.IOException

class UsbSerialManager(context: Context) {

    companion object {
        private const val TAG = "UsbSerialManager"
        private const val READ_WAIT_MILLIS = 500
        private const val WCH_VENDOR_ID = 0x1A86
    }

    private val usbManager: UsbManager =
        context.getSystemService(Context.USB_SERVICE) as UsbManager

    private val parser = Ut61dParser()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var readJob: Job? = null

    private var currentPort: UsbSerialPort? = null
    private var currentConnection: UsbDeviceConnection? = null

    private val _connectedDevice = MutableStateFlow<UsbDevice?>(null)
    val connectedDevice: StateFlow<UsbDevice?> = _connectedDevice.asStateFlow()

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _readingsFlow = MutableSharedFlow<Ut61dReading>(extraBufferCapacity = 64)
    val readingsFlow: SharedFlow<Ut61dReading> = _readingsFlow.asSharedFlow()

    private val _logsFlow = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val logsFlow: SharedFlow<String> = _logsFlow.asSharedFlow()

    private val _rawHexFlow = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val rawHexFlow: SharedFlow<String> = _rawHexFlow.asSharedFlow()

    /**
     * Scans and returns all connected USB devices.
     */
    fun scanDevices(): List<UsbDeviceItem> {
        val deviceList = usbManager.deviceList.values.toList()
        return deviceList.map { dev ->
            val isWch = dev.vendorId == WCH_VENDOR_ID
            UsbDeviceItem(
                deviceName = dev.deviceName,
                vendorId = dev.vendorId,
                productId = dev.productId,
                manufacturerName = dev.manufacturerName ?: "Unknown",
                productName = dev.productName ?: dev.deviceName,
                isKnownWchOrUnitDevice = isWch
            )
        }
    }

    fun getUsbDevice(deviceName: String): UsbDevice? {
        return usbManager.deviceList[deviceName]
    }

    private fun getCustomProber(): UsbSerialProber {
        val probeTable = UsbSerialProber.getDefaultProbeTable()
        probeTable.addProduct(WCH_VENDOR_ID, 0x7523, Ch34xSerialDriver::class.java)
        probeTable.addProduct(WCH_VENDOR_ID, 0x5523, Ch34xSerialDriver::class.java)
        probeTable.addProduct(WCH_VENDOR_ID, 0xE008, Ch34xSerialDriver::class.java)
        return UsbSerialProber(probeTable)
    }

    /**
     * Connects to specified USB device with given baud rate.
     */
    fun connect(device: UsbDevice, baudRate: Int = 9600): Boolean {
        disconnect()

        val prober = getCustomProber()
        var driver: UsbSerialDriver? = prober.probeDevice(device)

        if (driver == null) {
            log("Brak sterownika w tabeli próbnika dla ${device.deviceName}. Próba podpięcia sterownika Ch34xSerialDriver...")
            driver = Ch34xSerialDriver(device)
        }

        val connection = usbManager.openDevice(device)
        if (connection == null) {
            log("Błąd: Nie udało się otworzyć urządzenia USB (brak uprawnień lub błąd I/O).")
            return false
        }

        val port = driver.ports.firstOrNull()
        if (port == null) {
            log("Błąd: Brak dostępnych portów USB w sterowniku.")
            connection.close()
            return false
        }

        try {
            port.open(connection)
            port.setParameters(
                baudRate,
                8,
                UsbSerialPort.STOPBITS_1,
                UsbSerialPort.PARITY_NONE
            )

            // CRITICAL STEP FOR UNI-T OPTICAL CABLE: Power up the IR optocoupler via DTR and RTS
            port.dtr = true
            port.rts = true

            currentPort = port
            currentConnection = connection
            _connectedDevice.value = device
            _isConnected.value = true

            log("Połączono z urządzeniem USB: ${device.productName ?: device.deviceName} przy $baudRate baud. Linie DTR/RTS aktywne (zasilanie opto-kabla).")

            if (device.vendorId == WCH_VENDOR_ID) {
                sendCh9329BaudConfig(port, baudRate)
            }

            parser.reset()
            startReadingLoop()
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Error connecting USB serial port", e)
            log("Błąd inicjalizacji połączenia USB Serial: ${e.message}")
            try {
                port.close()
            } catch (_: Exception) {}
            connection.close()
            return false
        }
    }

    private fun sendCh9329BaudConfig(port: UsbSerialPort, baudRate: Int) {
        try {
            val packet = ByteArray(64)
            packet[0] = 0x57.toByte()
            packet[1] = 0xAB.toByte()
            packet[2] = 0x00.toByte()
            packet[3] = 0x22.toByte()
            packet[4] = 0x07.toByte()

            packet[5] = (baudRate and 0xFF).toByte()
            packet[6] = ((baudRate shr 8) and 0xFF).toByte()
            packet[7] = ((baudRate shr 16) and 0xFF).toByte()
            packet[8] = ((baudRate shr 24) and 0xFF).toByte()

            packet[9] = 0x00.toByte()
            packet[10] = 0x00.toByte()
            packet[11] = 0x00.toByte()

            port.write(packet, 100)
            log("Wysłano pakiet konfiguracyjny CH9329 UART ($baudRate baud).")
        } catch (e: Exception) {
            log("Informacja CH9329: Pominięto ramkę konfiguracyjną (${e.message}).")
        }
    }

    private fun startReadingLoop() {
        readJob?.cancel()
        readJob = scope.launch {
            val buffer = ByteArray(1024)
            log("Rozpoczęto pętlę nasłuchiwania danych USB...")
            while (isActive && _isConnected.value) {
                val port = currentPort ?: break
                try {
                    val len = port.read(buffer, READ_WAIT_MILLIS)
                    if (len > 0) {
                        val hexStr = buffer.take(len).joinToString(" ") { String.format("%02X", it) }
                        _rawHexFlow.emit("RAW [$len B]: $hexStr")

                        val readings = parser.feedBytes(buffer, len)
                        for (reading in readings) {
                            _readingsFlow.emit(reading)
                            log("Pomiar: ${reading.formattedValue} ${reading.unit} [${reading.rawAscii.trim()}]")
                        }
                    }
                } catch (e: IOException) {
                    if (isActive) {
                        log("Błąd odczytu z portu USB Serial: ${e.message}")
                    }
                    break
                } catch (e: Exception) {
                    log("Wyjątek podczas odczytu USB: ${e.message}")
                }
            }
        }
    }

    fun disconnect() {
        readJob?.cancel()
        readJob = null

        currentPort?.let {
            try {
                it.dtr = false
                it.rts = false
                it.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing serial port", e)
            }
        }
        currentPort = null

        currentConnection?.let {
            try {
                it.close()
            } catch (e: Exception) {
                Log.e(TAG, "Error closing USB connection", e)
            }
        }
        currentConnection = null

        if (_isConnected.value) {
            _isConnected.value = false
            _connectedDevice.value = null
            log("Rozłączono połączenie USB.")
        }
    }

    private fun log(msg: String) {
        Log.d(TAG, msg)
        _logsFlow.tryEmit(msg)
    }
}
