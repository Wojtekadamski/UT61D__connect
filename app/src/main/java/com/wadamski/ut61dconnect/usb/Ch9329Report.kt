package com.wadamski.ut61dconnect.usb

object Ch9329Report {
    const val SIZE = 64
    fun encode(payload: ByteArray): ByteArray {
        require(payload.size in 1 until SIZE)
        return ByteArray(SIZE).apply {
            this[0] = payload.size.toByte()
            payload.copyInto(this, destinationOffset = 1)
        }
    }

    fun decode(report: ByteArray): ByteArray? {
        if (report.size != SIZE) return null
        val size = report[0].toInt() and 0xFF
        if (size >= SIZE) return null
        return report.copyOfRange(1, 1 + size)
    }
}
