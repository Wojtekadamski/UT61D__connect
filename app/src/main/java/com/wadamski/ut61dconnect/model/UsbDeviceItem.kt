package com.wadamski.ut61dconnect.model

/**
 * Data class representing an attached USB device.
 */
data class UsbDeviceItem(
    val deviceName: String,
    val vendorId: Int,
    val productId: Int,
    val manufacturerName: String?,
    val productName: String?,
    val isKnownWchOrUnitDevice: Boolean
)
