package com.wadamski.ut61dconnect.storage

import com.wadamski.ut61dconnect.model.UsbDiagnosticDescriptor
import com.wadamski.ut61dconnect.model.UsbReconnectTarget
import com.wadamski.ut61dconnect.model.UsbReception
import org.json.JSONArray
import org.json.JSONObject
import java.io.Writer

/** Local diagnostic export. Operational logs omit measurements; raw data is opt-in. */
object UsbDiagnosticExport {
    fun write(writer: Writer, version: String, androidApi: Int, generatedAt: Long, connected: Boolean,
        reception: UsbReception, selectedDevice: UsbDiagnosticDescriptor?, lastTarget: UsbReconnectTarget?,
        logs: List<String>, raw: List<String>, includeLogs: Boolean, includeRaw: Boolean, selectedProfileId: String? = null) {
        fun sanitize(text: String): String {
            val redacted = Regex("/dev/bus/(?:usb/)?[0-9]+/[0-9]+").replace(text.take(4096),"[USB address]")
            val serial = lastTarget?.serial?.takeIf { it.isNotBlank() }
            return if (serial != null) redacted.replace(serial,"[serial]") else redacted
        }
        val root = JSONObject().apply {
            put("schema",1); put("appVersion",version); put("androidApi",androidApi); put("generatedAtMs",generatedAt)
            put("connected",connected)
            put("selectedMeterProfile",selectedProfileId ?: JSONObject.NULL)
            put("modelDetection","manual-profile-not-confirmed")
            put("includesOperationalLogs",includeLogs); put("includesRawMeasurementData",includeRaw)
            put("selectedDevice",selectedDevice?.let(::descriptor) ?: JSONObject.NULL)
            put("previousDevice",lastTarget?.let { JSONObject().put("vendorId",it.vendorId).put("productId",it.productId).put("baud",it.baud).put("profileId",it.profileId) } ?: JSONObject.NULL)
            put("reception",JSONObject().apply {
                put("durationMs",reception.durationMs); put("requestsOk",reception.requestsOk); put("requestsFailed",reception.requestsFailed)
                put("payloadBytes",reception.payloadBytes); put("delivered",reception.delivered)
                put("lastAgeMs",reception.lastAgeMs ?: JSONObject.NULL); put("gapCount",reception.gapCount)
                put("longestGapMs",reception.longestGapMs); put("paused",reception.paused)
                put("requestedIntervalMs",reception.requestedIntervalMs)
                put("effectiveIntervalMs",reception.effectiveIntervalMs)
                put("observedRequestsPerSecond",reception.observedRequestsPerSecond ?: JSONObject.NULL)
                put("fastGateEnabled",reception.fastGateEnabled); put("waitingForFrame",reception.waitingForFrame)
                put("frameWaitTimeouts",reception.frameWaitTimeouts)
                put("observedFramesPerSecond",reception.observedFramesPerSecond ?: JSONObject.NULL)
                put("lastError",reception.lastError?.let(::sanitize) ?: JSONObject.NULL)
                put("parser",JSONObject().apply {
                    put("validMeasurement",reception.parser.validMeasurement); put("rejectedMeasurement",reception.parser.rejectedMeasurement)
                    put("checksumErrors",reception.parser.checksumErrors); put("invalidLengthHeaders",reception.parser.invalidLengthHeaders)
                    put("otherFrames",reception.parser.otherFrames); put("discardedBytes",reception.parser.discardedBytes)
                })
            })
            if (includeLogs) put("operationalLogs", JSONArray(logs.takeLast(200)
                .filterNot { it.startsWith("Pomiar:",true) || it.startsWith("UART RX",true) || it.startsWith("HID RX",true) || it.startsWith("RAW",true) }
                .map(::sanitize)))
            if (includeRaw) put("rawFrames",JSONArray(raw.takeLast(100).map { it.take(4096) }))
            put("note","Gaps are observed time intervals, not a lost-frame estimate. Raw frames may contain measurement data or device identifiers; they are not redacted. No USB serial string descriptor is exported.")
        }
        writer.write(root.toString(2))
        writer.flush()
    }

    private fun descriptor(device: UsbDiagnosticDescriptor) = JSONObject().apply {
        put("vendorId",device.vendorId); put("productId",device.productId)
        put("class",device.usbClass); put("subclass",device.subclass); put("protocol",device.protocol)
        put("declaredConfigurations",device.declaredConfigurations)
        put("configurations",JSONArray().apply { device.configurations.forEach { cfg ->
            put(JSONObject().apply {
                put("id",cfg.id); put("maximumPowerMa",cfg.maximumPowerMa)
                put("selfPowered",cfg.selfPowered); put("remoteWakeup",cfg.remoteWakeup)
                put("declaredInterfaces",cfg.declaredInterfaces)
                put("interfaces",JSONArray().apply { cfg.interfaces.forEach { intf ->
                    put(JSONObject().apply {
                        put("id",intf.id); put("alternateSetting",intf.alternateSetting)
                        put("class",intf.usbClass); put("subclass",intf.subclass); put("protocol",intf.protocol)
                        put("declaredEndpoints",intf.declaredEndpoints)
                        put("endpoints",JSONArray().apply { intf.endpoints.forEach { ep ->
                            put(JSONObject().apply {
                                put("address",ep.address); put("direction",ep.direction); put("type",ep.type)
                                put("maximumPacketSize",ep.maximumPacketSize); put("interval",ep.interval)
                            })
                        } })
                    })
                } })
            })
        } })
    }
}
