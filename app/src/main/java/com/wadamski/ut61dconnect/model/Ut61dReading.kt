package com.wadamski.ut61dconnect.model

/**
 * Data class representing a parsed reading from the UNI-T UT61D+ multimeter.
 */
data class Ut61dReading(
    val value: Double?,
    val formattedValue: String,
    val unit: String,
    val isAc: Boolean = false,
    val isDc: Boolean = false,
    val isAutoRange: Boolean = false,
    val isHold: Boolean = false,
    val isMax: Boolean = false,
    val isMin: Boolean = false,
    val isRel: Boolean = false,
    val isLowBattery: Boolean = false,
    val rawAscii: String = "",
    val rawHex: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val measurementMode: Int? = null
)
