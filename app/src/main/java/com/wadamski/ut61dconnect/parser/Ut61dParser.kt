package com.wadamski.ut61dconnect.parser

import com.wadamski.ut61dconnect.model.Ut61dReading
import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * Parser for continuous byte stream emitted by UNI-T UT61D+ / UT61+ series multimeters.
 */
class Ut61dParser {

    private val buffer = StringBuilder()

    @Synchronized
    fun feedBytes(bytes: ByteArray, length: Int): List<Ut61dReading> {
        if (length <= 0) return emptyList()

        val text = String(bytes, 0, length, StandardCharsets.US_ASCII)
        buffer.append(text)

        val readings = mutableListOf<Ut61dReading>()

        while (true) {
            val newlineIndex = buffer.indexOf("\n")
            if (newlineIndex < 0) break

            var line = buffer.substring(0, newlineIndex)
            buffer.delete(0, newlineIndex + 1)

            line = line.trimEnd('\r', '\n')
            if (line.isNotBlank()) {
                val parsed = parseLine(line)
                if (parsed != null) {
                    readings.add(parsed)
                }
            }
        }

        if (buffer.length > 2048) {
            buffer.clear()
        }

        return readings
    }

    fun parseLine(rawLine: String): Ut61dReading? {
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty()) return null

        val bytes = rawLine.toByteArray(StandardCharsets.US_ASCII)
        val hexString = bytes.joinToString(" ") { String.format("%02X", it) }

        val upper = trimmed.uppercase(Locale.US)
        val overloadRegex = Regex("""\bO\.?L\.?\b""")
        val isOverload = overloadRegex.containsMatchIn(upper)

        val isAc = upper.contains("AC")
        val isDc = upper.contains("DC")
        val isAuto = upper.contains("AUTO")
        val isHold = upper.contains("HOLD")
        val isMax = upper.contains("MAX")
        val isMin = upper.contains("MIN")
        val isRel = upper.contains("REL") || upper.contains("DELTA")
        val isBat = upper.contains("BAT") || upper.contains("LOW")

        val unit = extractUnit(trimmed)

        var numericValue: Double? = null
        var formattedValue = "---"

        if (isOverload) {
            formattedValue = if (trimmed.startsWith("-")) "-O.L" else "O.L"
        } else {
            // Find numeric group (supporting +/-, decimal dot or comma)
            val numberRegex = Regex("""[+-]?\d+(?:[\.,]\d+)?""")
            val match = numberRegex.find(trimmed)
            if (match != null) {
                val numStr = match.value.replace(',', '.')
                val cleanNumStr = numStr.removePrefix("+")
                numericValue = cleanNumStr.toDoubleOrNull()
                formattedValue = cleanNumStr
            }
        }

        if (numericValue == null && !isOverload && formattedValue == "---") {
            if (bytes.size >= 14 && bytes[bytes.size - 2] == 0x0D.toByte() && bytes[bytes.size - 1] == 0x0A.toByte()) {
                return parseCyrustek14ByteFrame(bytes, hexString, rawLine)
            }
            return null
        }

        return Ut61dReading(
            value = numericValue,
            formattedValue = formattedValue,
            unit = unit,
            isAc = isAc,
            isDc = isDc,
            isAutoRange = isAuto,
            isHold = isHold,
            isMax = isMax,
            isMin = isMin,
            isRel = isRel,
            isLowBattery = isBat,
            rawAscii = rawLine,
            rawHex = hexString
        )
    }

    private fun extractUnit(rawLine: String): String {
        val upper = rawLine.uppercase(Locale.US)
        val tokens = upper.split(Regex("""\s+"""))

        for (token in tokens) {
            val cleanToken = token.trim(',', ';')
            when (cleanToken) {
                "MV" -> return "mV"
                "UA", "µA" -> return "µA"
                "MA" -> return "mA"
                "KOHM", "KΩ" -> return "kΩ"
                "MOHM", "MΩ" -> return "MΩ"
                "OHM", "Ω" -> return "Ω"
                "NF" -> return "nF"
                "UF", "µF" -> return "µF"
                "MF" -> return "mF"
                "KHZ" -> return "kHz"
                "MHZ" -> return "MHz"
                "HZ" -> return "Hz"
                "%" -> return "%"
                "DEGC", "°C" -> return "°C"
                "DEGF", "°F" -> return "°F"
                "V" -> return "V"
                "A" -> return "A"
            }
        }

        return when {
            upper.contains("KOHM") || upper.contains("KΩ") -> "kΩ"
            upper.contains("MOHM") || upper.contains("MΩ") -> "MΩ"
            upper.contains("OHM") || upper.contains("Ω") -> "Ω"
            upper.contains("MV") -> "mV"
            upper.contains("UA") || upper.contains("µA") -> "µA"
            upper.contains("MA") && !upper.contains("MAX") && !upper.contains("MANU") -> "mA"
            upper.contains("NF") -> "nF"
            upper.contains("UF") || upper.contains("µF") -> "µF"
            upper.contains("MF") -> "mF"
            upper.contains("KHZ") -> "kHz"
            upper.contains("MHZ") -> "MHz"
            upper.contains("HZ") -> "Hz"
            upper.contains("%") -> "%"
            upper.contains("DEGC") || upper.contains("°C") -> "°C"
            upper.contains("DEGF") || upper.contains("°F") -> "°F"
            upper.contains("V") -> "V"
            upper.contains("A") && !upper.contains("MAX") && !upper.contains("MANU") && !upper.contains("AUTO") -> "A"
            else -> ""
        }
    }

    private fun parseCyrustek14ByteFrame(bytes: ByteArray, rawHex: String, rawAscii: String): Ut61dReading? {
        try {
            val digitsStr = String(bytes, 0, 5, StandardCharsets.US_ASCII).trim()
            val valDouble = digitsStr.toDoubleOrNull()

            val isAc = (bytes[7].toInt() and 0x08) != 0
            val isDc = (bytes[7].toInt() and 0x04) != 0
            val isAuto = (bytes[7].toInt() and 0x02) != 0

            return Ut61dReading(
                value = valDouble,
                formattedValue = valDouble?.toString() ?: digitsStr,
                unit = "V",
                isAc = isAc,
                isDc = isDc,
                isAutoRange = isAuto,
                rawAscii = rawAscii,
                rawHex = rawHex
            )
        } catch (_: Exception) {
            return null
        }
    }

    @Synchronized
    fun reset() {
        buffer.clear()
    }
}
