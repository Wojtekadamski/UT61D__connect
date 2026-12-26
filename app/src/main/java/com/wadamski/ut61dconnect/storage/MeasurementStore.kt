package com.wadamski.ut61dconnect.storage

import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.SavedMeasurement
import com.wadamski.ut61dconnect.model.SavedMeasurementSummary
import com.wadamski.ut61dconnect.model.Ut61dReading
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

/** Private app storage: one atomic file per immutable saved record.
 * The first JSON line is metadata so listing the archive does not parse samples.
 */
class MeasurementStore(private val directory: File) {
    companion object {
        const val MAX_CAPTURE = 20_000
        private const val EXTENSION = ".ut61"
    }

    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id) { "Nieprawidłowy identyfikator zapisu." }
        return File(directory, id + EXTENSION)
    }

    fun save(kind: RecordKind, readings: List<Ut61dReading>): SavedMeasurementSummary {
        require(readings.isNotEmpty())
        require(readings.size <= MAX_CAPTURE)
        require(kind != RecordKind.SNAPSHOT || readings.size == 1)
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) throw IOException("Nie można utworzyć archiwum.")
        val summary = SavedMeasurementSummary(
            UUID.randomUUID().toString(), kind, System.currentTimeMillis(), readings.size,
            readings.map { it.unit }.distinct(), readings.first().timestamp, readings.last().timestamp,
            readings.last().formattedValue + " " + readings.last().unit
        )
        val target = file(summary.id)
        val temporary = File(directory, ".${summary.id}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                val writer = output.bufferedWriter(Charsets.UTF_8)
                writer.appendLine(summaryJson(summary).toString())
                readings.forEach { writer.appendLine(readingJson(it).toString()) }
                writer.flush()
                output.fd.sync()
            }
            if (!temporary.renameTo(target)) throw IOException("Nie udało się zapisać archiwum.")
        } finally {
            if (temporary.exists()) temporary.delete()
        }
        return summary
    }

    fun list(): List<SavedMeasurementSummary> = directory.listFiles()
        ?.filter { it.isFile && it.name.endsWith(EXTENSION) }
        ?.mapNotNull { item ->
            runCatching { item.bufferedReader(Charsets.UTF_8).use { readSummary(JSONObject(it.readLine())) } }.getOrNull()
        }?.sortedByDescending { it.savedAt } ?: emptyList()

    fun load(id: String): SavedMeasurement = file(id).bufferedReader(Charsets.UTF_8).use { reader ->
        val summary = readSummary(JSONObject(reader.readLine()))
        require(summary.id == id)
        require(summary.count in 1..MAX_CAPTURE)
        val readings = reader.lineSequence().take(summary.count + 1).map { readReading(JSONObject(it)) }.toList()
        if (readings.size != summary.count) throw IOException("Niepełny zapis pomiarów.")
        SavedMeasurement(summary, readings)
    }

    fun delete(id: String): Boolean = file(id).delete()

    private fun summaryJson(s: SavedMeasurementSummary) = JSONObject().apply {
        put("schema", 1); put("id", s.id); put("kind", s.kind.name); put("savedAt", s.savedAt)
        put("count", s.count); put("units", JSONArray(s.units)); put("firstTime", s.firstTime)
        put("lastTime", s.lastTime); put("lastValue", s.lastValue)
    }

    private fun readSummary(j: JSONObject): SavedMeasurementSummary {
        require(j.getInt("schema") == 1)
        val units = j.getJSONArray("units")
        return SavedMeasurementSummary(j.getString("id"), RecordKind.valueOf(j.getString("kind")),
            j.getLong("savedAt"), j.getInt("count"), (0 until units.length()).map { units.getString(it) },
            j.getLong("firstTime"), j.getLong("lastTime"), j.getString("lastValue"))
    }

    private fun readingJson(r: Ut61dReading) = JSONObject().apply {
        put("value", r.value?.takeIf { it.isFinite() } ?: JSONObject.NULL)
        put("display", r.formattedValue); put("unit", r.unit); put("timestamp", r.timestamp)
        put("mode", r.measurementMode ?: JSONObject.NULL)
        put("ac", r.isAc); put("dc", r.isDc); put("auto", r.isAutoRange); put("hold", r.isHold)
        put("max", r.isMax); put("min", r.isMin); put("rel", r.isRel); put("battery", r.isLowBattery)
        put("ascii", r.rawAscii); put("hex", r.rawHex)
    }

    private fun readReading(j: JSONObject) = Ut61dReading(
        value = if (j.isNull("value")) null else j.getDouble("value"),
        formattedValue = j.getString("display"), unit = j.getString("unit"),
        isAc = j.getBoolean("ac"), isDc = j.getBoolean("dc"), isAutoRange = j.getBoolean("auto"),
        isHold = j.getBoolean("hold"), isMax = j.getBoolean("max"), isMin = j.getBoolean("min"),
        isRel = j.getBoolean("rel"), isLowBattery = j.getBoolean("battery"),
        rawAscii = j.getString("ascii"), rawHex = j.getString("hex"), timestamp = j.getLong("timestamp"),
        measurementMode = if (j.isNull("mode")) null else j.getInt("mode")
    )
}

object MeasurementCsv {
    /** UTF-8 RFC-style CSV; numeric values use a decimal dot independent of locale. */
    fun write(record: SavedMeasurement, writer: Writer) {
        val utc = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        writer.write("timestamp_utc,timestamp_ms,value,display,unit,mode,ac,dc,auto,hold,min,max,rel,low_battery,raw_hex\r\n")
        for (r in record.readings) {
            val fields = listOf(utc.format(Date(r.timestamp)), r.timestamp.toString(),
                r.value?.takeIf { it.isFinite() }?.toString() ?: "", r.formattedValue, r.unit,
                r.measurementMode?.toString() ?: "", r.isAc.toString(), r.isDc.toString(), r.isAutoRange.toString(),
                r.isHold.toString(), r.isMin.toString(), r.isMax.toString(), r.isRel.toString(),
                r.isLowBattery.toString(), r.rawHex)
            writer.write(fields.joinToString(",") { escape(it) } + "\r\n")
        }
        writer.flush()
    }

    private fun escape(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) "\"" + value.replace("\"", "\"\"") + "\"" else value
}
