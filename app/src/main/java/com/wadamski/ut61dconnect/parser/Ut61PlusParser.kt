package com.wadamski.ut61dconnect.parser

import com.wadamski.ut61dconnect.model.Ut61dReading
import com.wadamski.ut61dconnect.model.ParserMetrics

/** UT61+ wire protocol: AB CD | length | payload | big-endian additive checksum.
 * Unit/range map targets the 6000-count UT61D+, not the older ASCII UT61D.
 */
class Ut61PlusParser {
    private val pending = ArrayList<Byte>()
    private var valid = 0L
    private var rejected = 0L
    private var badChecksum = 0L
    private var badLength = 0L
    private var other = 0L
    private var discarded = 0L
    val metrics: ParserMetrics get() = ParserMetrics(valid,rejected,badChecksum,badLength,other,discarded)

    fun reset() = pending.clear()

    fun feedBytes(bytes: ByteArray, length: Int = bytes.size): List<Ut61dReading> {
        require(length in 0..bytes.size)
        val readings = mutableListOf<Ut61dReading>()
        repeat(length) { pending.add(bytes[it]) }
        while (pending.size >= 2) {
            if (u(pending[0]) != 0xAB || u(pending[1]) != 0xCD) {
                discarded++
                pending.removeAt(0)
                continue
            }
            if (pending.size < 3) break
            val declared = u(pending[2])
            // Commands, ACK, name and measurement frames all have a checksum.
            if (declared < 3) {
                badLength++; discarded++
                pending.removeAt(0)
                continue
            }
            val total = 3 + declared
            if (pending.size < total) break
            val frame = pending.subList(0, total).toByteArray()
            val checksum = frame.take(total - 2).sumOf { u(it) } and 0xFFFF
            val received = (u(frame[total - 2]) shl 8) or u(frame[total - 1])
            if (checksum != received) {
                badChecksum++; discarded++
                pending.removeAt(0)
                continue
            }
            pending.subList(0, total).clear()
            if (declared == 0x10) {
                val decoded = decodeMeasurement(frame)
                if (decoded != null) { valid++; readings.add(decoded) } else rejected++
            } else other++
        }
        // A single trailing AB may start the next frame.
        if (pending.size == 1 && u(pending[0]) != 0xAB) { discarded++; pending.clear() }
        return readings
    }

    private fun decodeMeasurement(frame: ByteArray): Ut61dReading? {
        val mode = u(frame[3])
        val range = u(frame[4]) - 0x30
        val unit = unitFor(mode, range) ?: return null
        val display = String(frame, 5, 7, Charsets.US_ASCII).replace(" ", "")
        val overload = display.contains('O', ignoreCase = true) && display.contains('L', ignoreCase = true)
        val value = if (overload || mode == 0x14) null else display.toDoubleOrNull()?.takeIf { it.isFinite() }
        if (!overload && mode != 0x14 && value == null) return null
        if (mode == 0x14 && display != "EF" && !display.all { it == '-' }) return null
        if (display.isEmpty()) return null
        val f1 = u(frame[14])
        val f2 = u(frame[15])
        val f3 = u(frame[16])
        return Ut61dReading(
            value = value,
            formattedValue = if (overload) (if ('-' in display) "-O.L" else "O.L") else display.removePrefix("+"),
            unit = unit,
            isAc = mode in setOf(0x00, 0x01, 0x0D, 0x0F, 0x11, 0x15),
            isDc = mode in setOf(0x02, 0x03, 0x0C, 0x0E, 0x10),
            isAutoRange = f2 and 4 == 0 && mode !in setOf(0x07, 0x08, 0x14),
            isHold = f1 and 2 != 0,
            isMax = f1 and 8 != 0 || f3 and 4 != 0,
            isMin = f1 and 4 != 0 || f3 and 2 != 0,
            isRel = f1 and 1 != 0,
            isLowBattery = f2 and 2 != 0,
            rawAscii = display,
            rawHex = frame.hex(),
            measurementMode = mode
        )
    }

    private fun unitFor(mode: Int, range: Int): String? {
        val units = when (mode) {
            0x00, 0x02 -> listOf("V", "V", "V", "V")
            0x01, 0x03 -> listOf("mV", "mV")
            0x04 -> listOf("Hz", "Hz", "kHz", "kHz", "kHz", "MHz")
            0x05 -> listOf("%")
            0x06 -> listOf("Ω", "kΩ", "kΩ", "kΩ", "MΩ", "MΩ")
            0x07 -> listOf("Ω")
            0x08 -> listOf("V")
            0x09 -> listOf("nF", "nF", "µF", "µF", "µF", "mF", "mF")
            0x0A -> listOf("°C", "°C")
            0x0B -> listOf("°F", "°F")
            0x0C, 0x0D -> listOf("µA", "µA")
            0x0E, 0x0F -> listOf("mA", "mA")
            0x10, 0x11 -> listOf("A", "A")
            0x15 -> listOf("V", "V")
            0x14 -> return "NCV"
            else -> return null
        }
        return units.getOrNull(range)
    }

    companion object {
        private fun u(value: Byte) = value.toInt() and 0xFF
        fun ByteArray.hex() = joinToString(" ") { "%02X".format(u(it)) }

        fun measurementRequest(): ByteArray {
            val command = byteArrayOf(0xAB.toByte(), 0xCD.toByte(), 3, 0x5E)
            val sum = command.sumOf { u(it) }
            return command + byteArrayOf((sum shr 8).toByte(), sum.toByte())
        }
    }
}
