package com.wadamski.ut61dconnect.model

import kotlin.math.abs

/** Explicit unit whitelist. Never infer a dimension from an arbitrary suffix. */
object MeasurementUnits {
    private data class Spec(val dimension: String, val toBase: Double)
    private val units = mapOf(
        "V" to Spec("voltage", 1.0), "mV" to Spec("voltage", 1e-3), "µV" to Spec("voltage", 1e-6),
        "A" to Spec("current", 1.0), "mA" to Spec("current", 1e-3), "µA" to Spec("current", 1e-6),
        "Ω" to Spec("resistance", 1.0), "kΩ" to Spec("resistance", 1e3), "MΩ" to Spec("resistance", 1e6),
        "Hz" to Spec("frequency", 1.0), "kHz" to Spec("frequency", 1e3), "MHz" to Spec("frequency", 1e6),
        "F" to Spec("capacitance", 1.0), "mF" to Spec("capacitance", 1e-3),
        "µF" to Spec("capacitance", 1e-6), "nF" to Spec("capacitance", 1e-9), "pF" to Spec("capacitance", 1e-12),
        "°C" to Spec("temperature", 1.0), "°F" to Spec("temperature", 5.0 / 9.0)
    )

    fun compatible(from: String, to: String): Boolean =
        from == to || (units[from]?.dimension != null && units[from]?.dimension == units[to]?.dimension)

    fun convert(value: Double?, from: String, to: String, relative: Boolean = false): Double? {
        val number = value?.takeIf { it.isFinite() } ?: return null
        if (from == to) return number
        if (!compatible(from, to)) return null
        val converted = when {
            from == "°F" && to == "°C" && !relative -> (number - 32.0) * 5.0 / 9.0
            from == "°C" && to == "°F" && !relative -> number * 9.0 / 5.0 + 32.0
            else -> number * (units.getValue(from).toBase / units.getValue(to).toBase)
        }
        return converted.takeIf { it.isFinite() }
    }

    /** Protocol modes that are only alternative ranges/scales of the same quantity.
     * Diode, continuity, NCV and special voltage modes deliberately stay separate.
     */
    fun family(mode: Int?): Int? = when (mode) {
        0x00, 0x01 -> 0x00 // AC voltage
        0x02, 0x03 -> 0x02 // DC voltage
        0x0C, 0x0E, 0x10 -> 0x0C // DC current
        0x0D, 0x0F, 0x11 -> 0x0D // AC current
        0x0A, 0x0B -> 0x0A // temperature
        else -> mode
    }

    /** Do not turn tiny numerical conversion roundoff into a threshold event. */
    fun strictlyBelow(value: Double, threshold: Double): Boolean =
        value < threshold && abs(value - threshold) > 8 * maxOf(Math.ulp(value), Math.ulp(threshold))

    fun strictlyAbove(value: Double, threshold: Double): Boolean =
        value > threshold && abs(value - threshold) > 8 * maxOf(Math.ulp(value), Math.ulp(threshold))
}

fun Ut61dReading.valueIn(unit: String): Double? =
    MeasurementUnits.convert(value, this.unit, unit, isRel)

/** A derived chart sample; the incoming frame and archive stay unmodified. */
fun Ut61dReading.normalizedTo(unit: String): Ut61dReading {
    val converted = valueIn(unit)
    return copy(value = converted, unit = unit,
        formattedValue = if (converted != null && this.unit != unit) converted.toString() else formattedValue)
}

/** Track extrema in a fixed anchor unit to avoid cumulative scaling roundoff. */
data class SeriesExtrema(
    val key: MeasurementKey,
    val minimum: Double? = null,
    val maximum: Double? = null
) {
    fun append(reading: Ut61dReading): SeriesExtrema {
        val incoming = MeasurementKey.from(reading)
        val current = if (key.compatibleWith(incoming)) this else SeriesExtrema(incoming)
        val value = reading.valueIn(current.key.unit) ?: return current
        return current.copy(minimum = current.minimum?.let { minOf(it, value) } ?: value,
            maximum = current.maximum?.let { maxOf(it, value) } ?: value)
    }

    fun minIn(unit: String): Double? = MeasurementUnits.convert(minimum, key.unit, unit, key.relative)
    fun maxIn(unit: String): Double? = MeasurementUnits.convert(maximum, key.unit, unit, key.relative)
}
