package com.wadamski.ut61dconnect

import com.wadamski.ut61dconnect.model.*
import com.wadamski.ut61dconnect.storage.UsbDiagnosticExport
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.StringWriter

class UsbDiagnosticExportTest {
    private val endpoint = UsbEndpointDescriptor(0x84,128,3,64,1)
    private val descriptor = UsbDiagnosticDescriptor(0x1a86,0xe429,0,0,0,1,
        listOf(UsbConfigurationDescriptor(1,100,false,false,1,
            listOf(UsbInterfaceDescriptor(0,0,3,0,0,1,listOf(endpoint))))))
    private val target = UsbReconnectTarget("/dev/bus/001/003",0x1a86,0xe429,"SECRET-SERIAL",9600)
    private val logs = listOf("Pomiar: 1.234 V","USB error SECRET-SERIAL /dev/bus/001/003","UART RX AA BB")
    private val raw = listOf("UART RX [2 B]: AA BB")

    @Test fun defaultReportOmitsMeasurementAndHardwareIdentifierStrings() {
        val writer = StringWriter()
        UsbDiagnosticExport.write(writer,"2.1.1",34,1000,true,UsbReception(delivered=7,lastError="SECRET-SERIAL"),
            descriptor,target,logs,raw,true,false)
        val output = writer.toString()
        assertFalse(output.contains("SECRET-SERIAL"))
        assertFalse(output.contains("/dev/bus/001/003"))
        assertFalse(output.contains("1.234"))
        assertFalse(output.contains("AA BB"))
        val json = JSONObject(output)
        assertFalse(json.has("rawFrames"))
        assertEquals(7,json.getJSONObject("reception").getInt("delivered"))
        assertEquals(1,json.getJSONArray("operationalLogs").length())
        val exportedEndpoint = json.getJSONObject("selectedDevice").getJSONArray("configurations").getJSONObject(0)
            .getJSONArray("interfaces").getJSONObject(0).getJSONArray("endpoints").getJSONObject(0)
        assertEquals(64,exportedEndpoint.getInt("maximumPacketSize"))
    }

    @Test fun rawRequiresExplicitFlagAndLogsAreIndependent() {
        val writer = StringWriter()
        UsbDiagnosticExport.write(writer,"2.1.1",34,1000,false,UsbReception(),null,null,logs,raw,false,true)
        val json = JSONObject(writer.toString())
        assertFalse(json.has("operationalLogs"))
        assertTrue(json.getBoolean("includesRawMeasurementData"))
        assertEquals(raw[0],json.getJSONArray("rawFrames").getString(0))
        assertTrue(json.isNull("selectedDevice"))
    }
}
