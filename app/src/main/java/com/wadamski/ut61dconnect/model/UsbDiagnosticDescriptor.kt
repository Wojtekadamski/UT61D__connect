package com.wadamski.ut61dconnect.model

data class UsbEndpointDescriptor(val address: Int, val direction: Int, val type: Int, val maximumPacketSize: Int, val interval: Int)
data class UsbInterfaceDescriptor(val id: Int, val alternateSetting: Int, val usbClass: Int, val subclass: Int,
    val protocol: Int, val declaredEndpoints: Int, val endpoints: List<UsbEndpointDescriptor>)
data class UsbConfigurationDescriptor(val id: Int, val maximumPowerMa: Int, val selfPowered: Boolean, val remoteWakeup: Boolean,
    val declaredInterfaces: Int, val interfaces: List<UsbInterfaceDescriptor>)
/** Selected device only. No serial number, bus path, user name or device string descriptors. */
data class UsbDiagnosticDescriptor(val vendorId: Int, val productId: Int, val usbClass: Int, val subclass: Int,
    val protocol: Int, val declaredConfigurations: Int, val configurations: List<UsbConfigurationDescriptor>)
