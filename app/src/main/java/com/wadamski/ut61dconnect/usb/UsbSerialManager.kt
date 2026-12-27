package com.wadamski.ut61dconnect.usb

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.SystemClock
import android.util.Log
import com.hoho.android.usbserial.driver.UsbSerialPort
import com.hoho.android.usbserial.driver.UsbSerialProber
import com.wadamski.ut61dconnect.model.UsbDeviceItem
import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.UsbReception
import com.wadamski.ut61dconnect.model.PollRate
import com.wadamski.ut61dconnect.model.PollClock
import com.wadamski.ut61dconnect.model.PollBackoff
import com.wadamski.ut61dconnect.model.FastPollGate
import com.wadamski.ut61dconnect.model.ReceptionTracker
import com.wadamski.ut61dconnect.model.UsbReconnectTarget
import com.wadamski.ut61dconnect.model.UsbDiagnosticDescriptor
import com.wadamski.ut61dconnect.model.UsbConfigurationDescriptor
import com.wadamski.ut61dconnect.model.UsbInterfaceDescriptor
import com.wadamski.ut61dconnect.model.UsbEndpointDescriptor
import com.wadamski.ut61dconnect.protocol.MeterProtocol
import com.wadamski.ut61dconnect.protocol.MeterProtocols
import com.wadamski.ut61dconnect.protocol.MeterTransportKind
import com.wadamski.ut61dconnect.protocol.MeterByteTransport
import com.wadamski.ut61dconnect.protocol.CallbackMeterTransport
import com.wadamski.ut61dconnect.parser.Ut61PlusParser.Companion.hex
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

class UsbSerialManager(context: Context) {
    companion object {
        private const val TAG = "UsbSerialManager"
        private const val WCH_VENDOR_ID = 0x1A86
        private const val CH9329_PRODUCT_ID = 0xE429
        private const val WARNING_INTERVAL_MS = 5000L
        fun isCh9329(vid: Int, pid: Int) = vid == WCH_VENDOR_ID && pid == CH9329_PRODUCT_ID
    }

    private val usbManager = context.getSystemService(Context.USB_SERVICE) as UsbManager
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val connectionMutex = Mutex()
    private var sessionJob: Job? = null
    private var generation = 0L
    @Volatile private var measurementsPaused = false
    @Volatile private var pollRate = PollRate.NORMAL

    fun setPollRate(rate: PollRate) { pollRate = rate }

    fun setMeasurementsPaused(paused: Boolean) {
        measurementsPaused = paused
        log(if (paused) "Pauza pomiarów: odpytywanie wstrzymane." else "Pomiary wznowione.")
    }

    private val _reception = MutableStateFlow(UsbReception())
    val reception = _reception.asStateFlow()
    private val _lastConnectedTarget = MutableStateFlow<UsbReconnectTarget?>(null)
    val lastConnectedTarget = _lastConnectedTarget.asStateFlow()
    private val _connectedDevice = MutableStateFlow<UsbDevice?>(null)
    val connectedDevice = _connectedDevice.asStateFlow()
    private val _isConnected = MutableStateFlow(false)
    val isConnected = _isConnected.asStateFlow()
    private val _readingsFlow = MutableSharedFlow<Ut61dReading>(extraBufferCapacity = 64)
    val readingsFlow = _readingsFlow.asSharedFlow()
    private val _logsFlow = MutableSharedFlow<String>(extraBufferCapacity = 128)
    val logsFlow = _logsFlow.asSharedFlow()
    private val _rawHexFlow = MutableSharedFlow<String>(extraBufferCapacity = 64)
    val rawHexFlow = _rawHexFlow.asSharedFlow()

    fun scanDevices(): List<UsbDeviceItem> = usbManager.deviceList.values.map { dev ->
        UsbDeviceItem(
            deviceName = dev.deviceName,
            vendorId = dev.vendorId,
            productId = dev.productId,
            manufacturerName = runCatching { dev.manufacturerName }.getOrNull() ?: "Unknown",
            productName = runCatching { dev.productName }.getOrNull() ?: dev.deviceName,
            isKnownWchOrUnitDevice = dev.vendorId == WCH_VENDOR_ID
        )
    }

    fun getUsbDevice(deviceName: String): UsbDevice? = usbManager.deviceList[deviceName]

    /** Read Android's enumerated descriptors, without opening or probing USB. */
    fun diagnosticDescriptor(name: String?): UsbDiagnosticDescriptor? {
        val device = name?.let { usbManager.deviceList[it] } ?: return null
        return UsbDiagnosticDescriptor(device.vendorId,device.productId,device.deviceClass,device.deviceSubclass,
            device.deviceProtocol,device.configurationCount,(0 until device.configurationCount.coerceAtMost(32)).map { ci ->
                val cfg = device.getConfiguration(ci)
                UsbConfigurationDescriptor(cfg.id,cfg.maxPower,cfg.isSelfPowered,cfg.isRemoteWakeup,cfg.interfaceCount,
                    (0 until cfg.interfaceCount.coerceAtMost(64)).map { ii ->
                        val intf = cfg.getInterface(ii)
                        UsbInterfaceDescriptor(intf.id,intf.alternateSetting,intf.interfaceClass,intf.interfaceSubclass,
                            intf.interfaceProtocol,intf.endpointCount,(0 until intf.endpointCount.coerceAtMost(32)).map { ei ->
                                val ep = intf.getEndpoint(ei)
                                UsbEndpointDescriptor(ep.address,ep.direction,ep.type,ep.maxPacketSize,ep.interval)
                            })
                    })
            })
    }

    fun reconnectTarget(device: UsbDevice, baud: Int, profileId: String): UsbReconnectTarget = UsbReconnectTarget(
        device.deviceName,device.vendorId,device.productId,runCatching { device.serialNumber }.getOrNull(),baud,profileId)

    fun reconnectCandidate(target: UsbReconnectTarget): UsbDevice? {
        val device = usbManager.deviceList[target.name] ?: return null
        if (!usbManager.hasPermission(device)) return null
        val serial = runCatching { device.serialNumber }.getOrNull()
        return device.takeIf { target.matches(it.deviceName,it.vendorId,it.productId,serial) }
    }

    @Synchronized
    fun connect(device: UsbDevice, baudRate: Int = 9600, profileId: String = MeterProtocols.DEFAULT_ID) {
        val protocol = MeterProtocols.find(profileId)
        if (protocol == null) { log("Nieobsługiwany profil miernika; nie otwieram USB."); return }
        val kind = if (isCh9329(device.vendorId,device.productId)) MeterTransportKind.CH9329_HID else MeterTransportKind.USB_UART
        if (kind !in protocol.supportedTransports) { log("Profil nie obsługuje wybranego transportu."); return }
        sessionJob?.cancel()
        val token = ++generation
        _reception.value = UsbReception()
        measurementsPaused = false
        _isConnected.value = false
        _connectedDevice.value = null
        sessionJob = scope.launch {
            connectionMutex.withLock {
                try {
                    if (!usbManager.hasPermission(device)) throw IOException("Brak uprawnień USB.")
                    log("Wybrany profil: ${protocol.displayName}; transport: ${kind.name} (model nie został automatycznie wykryty).")
                    if (kind == MeterTransportKind.CH9329_HID) {
                        runHid(device, token, protocol)
                    } else {
                        runSerial(device, baudRate, token, protocol)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "USB session failed", e)
                    if (isCurrent(token)) {
                        log("Błąd połączenia USB: ${e.message}")
                        recordReceptionError(token,e.message ?: "Błąd USB")
                    }
                } finally {
                    clearConnection(token)
                }
            }
        }
    }

    private suspend fun runHid(device: UsbDevice, token: Long, protocol: MeterProtocol) {
        val connection = usbManager.openDevice(device) ?: throw IOException("Nie udało się otworzyć USB.")
        try {
            Ch9329HidTransport(connection, device, ::log).use { hid ->
                if (!markConnected(token, device, protocol.id, 9600)) return
                log("Połączono USB HID CH9329 (1A86:E429), 9600 8N1. Oczekiwanie na miernik.")
                pollMeasurements(device, token, protocol, CallbackMeterTransport(MeterTransportKind.CH9329_HID,
                    writer = { hid.write(it) },
                    reader = { timeout ->
                        hid.read(timeout.toLong())?.let { report ->
                            _rawHexFlow.emit("HID RX [${report.size} B]: ${report.hex()}")
                            Ch9329Report.decode(report) ?: run {
                                log("Nieprawidłowa długość raportu CH9329.")
                                null
                            }
                        }
                    }))
            }
        } finally {
            // Covers transport constructor failure before the use block.
            runCatching { connection.close() }
        }
    }

    private suspend fun runSerial(device: UsbDevice, baudRate: Int, token: Long, protocol: MeterProtocol) {
        val driver = UsbSerialProber.getDefaultProber().probeDevice(device)
            ?: throw IOException("Nieobsługiwane USB VID/PID; nie wymuszam CH34x.")
        val port = driver.ports.firstOrNull() ?: throw IOException("Brak portu szeregowego.")
        val connection = usbManager.openDevice(device) ?: throw IOException("Nie udało się otworzyć USB.")
        try {
            port.open(connection)
            port.setParameters(baudRate, 8, UsbSerialPort.STOPBITS_1, UsbSerialPort.PARITY_NONE)
            // Conventional USB-UART adapters may not expose these signals.
            runCatching { port.dtr = true }
            runCatching { port.rts = true }
            if (!markConnected(token, device, protocol.id, baudRate)) return
            log("Połączono port szeregowy $baudRate 8N1. Oczekiwanie na miernik.")
            val buffer = ByteArray(1024)
            pollMeasurements(device, token, protocol, CallbackMeterTransport(MeterTransportKind.USB_UART,
                writer = { port.write(it, 500); true },
                reader = { timeout ->
                    val count = port.read(buffer, timeout)
                    if (count > 0) buffer.copyOf(count) else null
                }))
        } finally {
            runCatching { port.close() }
            runCatching { connection.close() }
        }
    }

    private suspend fun pollMeasurements(
        device: UsbDevice,
        token: Long,
        protocol: MeterProtocol,
        transport: MeterByteTransport
    ) {
        require(transport.kind in protocol.supportedTransports)
        val parser = protocol.newSession()
        val tracker = ReceptionTracker(SystemClock.elapsedRealtime())
        var lastPublish = 0L
        val command = protocol.pollRequest()
        val pollClock = PollClock()
        val backoff = PollBackoff()
        val fastGate = FastPollGate()
        fun requestedInterval() = if (protocol.id == MeterProtocols.DEFAULT_ID) pollRate.intervalMs else protocol.pollIntervalMs
        var lastValid = SystemClock.elapsedRealtime()
        fun interval(now: Long) = if (protocol.id == MeterProtocols.DEFAULT_ID)
            backoff.interval(requestedInterval(),(now-lastValid).coerceAtLeast(0L)) else requestedInterval()
        fun gateEnabled() = protocol.id == MeterProtocols.DEFAULT_ID && requestedInterval() < 100L
        fun nextWait(now: Long) = maxOf(pollClock.remaining(now,interval(now)),if(gateEnabled()) fastGate.remaining(now) else 0L)
        fun snapshot(now: Long) = tracker.snapshot(now,parser.metrics).copy(
            requestedIntervalMs = requestedInterval(),effectiveIntervalMs = interval(now),
            fastGateEnabled = gateEnabled(),waitingForFrame = gateEnabled() && fastGate.waiting)
        var lastWarning = lastValid
        var wasPaused = false
        var wasGateEnabled = false
        while (scope.isActive && isCurrent(token)) {
            if (usbManager.deviceList[device.deviceName] == null) throw IOException("Kabel odłączony.")
            val now = SystemClock.elapsedRealtime()
            val pausedNow = measurementsPaused
            if (pausedNow != wasPaused) {
                parser.reset()
                tracker.setPaused(pausedNow,now)
                lastValid = now
                lastWarning = now
                pollClock.reset()
                backoff.reset()
                fastGate.reset()
                wasPaused = pausedNow
            }
            val gated = gateEnabled()
            if (gated != wasGateEnabled) {
                fastGate.reset()
                backoff.resetFrameWait()
                wasGateEnabled = gated
            }
            if (!pausedNow && gated && fastGate.expire(now)) {
                tracker.frameWaitExpired()
                backoff.frameWaitExpired()
                pollClock.failed(now)
            }
            val intervalMs = interval(now)
            if (!pausedNow && command != null && pollClock.due(now,intervalMs) && (!gated || !fastGate.waiting)) {
                pollClock.attempted(now)
                val sent = try { transport.send(command) } catch (e: Exception) {
                    val afterSend = SystemClock.elapsedRealtime()
                    tracker.poll(false,afterSend); backoff.sent(false); publishReception(token,snapshot(afterSend)); throw e
                }
                val afterSend = SystemClock.elapsedRealtime()
                tracker.poll(sent,afterSend)
                backoff.sent(sent)
                if (!sent) pollClock.failed(afterSend)
                if (sent) {
                    if (gated) fastGate.sent(afterSend)
                    _rawHexFlow.emit("UART TX: ${command.hex()}")
                } else {
                    _rawHexFlow.emit("UART TX nieudany: ${command.hex()}")
                }
            }
            val waitMs = if (pausedNow || command == null) 200 else
                SystemClock.elapsedRealtime().let { nextWait(it) }.coerceIn(1L,200L).toInt()
            val payload = transport.receive(waitMs)
            if (!isCurrent(token)) break
            if (payload != null && payload.isNotEmpty()) {
                tracker.payload(payload.size)
                _rawHexFlow.emit("UART RX [${payload.size} B]: ${payload.hex()}")
                for (reading in parser.feed(payload)) {
                    if (!isCurrent(token) || measurementsPaused || pausedNow) break
                    lastValid = SystemClock.elapsedRealtime()
                    if (gated) { fastGate.validFrame(); backoff.validFrameSeen() }
                    tracker.delivered(lastValid)
                    _readingsFlow.emit(reading)
                    log("Pomiar: ${reading.formattedValue} ${reading.unit}")
                }
            }
            // Some Android drivers complete a failed/no-data USB request
            // immediately. Avoid spinning at full CPU in that case.
            if (payload == null || payload.isEmpty()) {
                val wait = if (pausedNow || command == null) 20L else
                    SystemClock.elapsedRealtime().let { nextWait(it) }.coerceAtMost(20L)
                if (wait > 0) delay(wait)
            }
            val after = SystemClock.elapsedRealtime()
            if (after-lastPublish >= 500L || (payload != null && payload.isNotEmpty())) {
                publishReception(token,snapshot(after)); lastPublish = after
            }
            if (!measurementsPaused && after - lastValid >= WARNING_INTERVAL_MS && after - lastWarning >= WARNING_INTERVAL_MS) {
                log("USB otwarte, brak poprawnych ramek pomiarowych. Sprawdź symbol USB i kabel optyczny miernika.")
                lastWarning = after
            }
        }
    }

    @Synchronized
    private fun publishReception(token: Long, stats: UsbReception) {
        if (generation == token) _reception.value = stats
    }

    @Synchronized
    private fun recordReceptionError(token: Long, error: String) {
        if (generation == token) _reception.value = _reception.value.copy(lastError = error)
    }

    @Synchronized
    private fun isCurrent(token: Long) = generation == token

    @Synchronized
    private fun markConnected(token: Long, device: UsbDevice, profileId: String, baud: Int): Boolean {
        if (generation != token) return false
        _lastConnectedTarget.value = reconnectTarget(device,baud,profileId)
        _connectedDevice.value = device
        _isConnected.value = true
        return true
    }

    @Synchronized
    private fun clearConnection(token: Long) {
        if (generation == token) {
            _connectedDevice.value = null
            _isConnected.value = false
        }
    }

    @Synchronized
    fun disconnect() {
        ++generation
        measurementsPaused = false
        sessionJob?.cancel()
        sessionJob = null
        _connectedDevice.value = null
        _isConnected.value = false
        log("Rozłączono połączenie USB.")
    }

    fun close() {
        disconnect()
        scope.cancel()
    }

    private fun log(msg: String) {
        Log.d(TAG, msg)
        _logsFlow.tryEmit(msg)
    }
}
