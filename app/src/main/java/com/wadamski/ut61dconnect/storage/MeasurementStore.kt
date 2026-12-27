package com.wadamski.ut61dconnect.storage

import com.wadamski.ut61dconnect.model.SessionDetails
import com.wadamski.ut61dconnect.model.SessionMarker
import com.wadamski.ut61dconnect.model.RecordKind
import com.wadamski.ut61dconnect.model.RecorderTrigger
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
        const val MAX_PHOTO_BYTES = 4 * 1024 * 1024
        private const val CHECKPOINT_EXT = ".pending-recording"
        private const val EXTENSION = ".ut61"
        private const val ALARM_MARKER = "Alarm – wyzwolenie"
    }

    private fun file(id: String): File {
        require(UUID.fromString(id).toString() == id) { "Nieprawidłowy identyfikator zapisu." }
        return File(directory, id + EXTENSION)
    }

    @Synchronized
    fun save(kind: RecordKind, readings: List<Ut61dReading>): SavedMeasurementSummary =
        saveWithId(UUID.randomUUID().toString(), kind, readings, recovered = false)

    private fun saveWithId(id: String, kind: RecordKind, readings: List<Ut61dReading>, recovered: Boolean,
        trigger: RecorderTrigger? = null): SavedMeasurementSummary {
        require(readings.isNotEmpty())
        require(readings.size <= MAX_CAPTURE)
        require(kind != RecordKind.SNAPSHOT || readings.size == 1)
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) throw IOException("Nie można utworzyć archiwum.")
        val summary = SavedMeasurementSummary(
            id, kind, System.currentTimeMillis(), readings.size,
            readings.map { it.unit }.distinct(), readings.first().timestamp, readings.last().timestamp,
            readings.last().formattedValue + " " + readings.last().unit,
            details = SessionDetails(markers = listOfNotNull(trigger?.takeIf {
                // A recovered partial journal may end before the trigger frame. Never invent a marker.
                readings.getOrNull(it.precedingCount)?.timestamp == it.timestamp &&
                    it.timestamp in readings.first().timestamp..readings.last().timestamp
            }?.let { SessionMarker(it.timestamp, ALARM_MARKER) })),
            recovered = recovered
        )
        val target = file(summary.id)
        require(!target.exists()) { "Identyfikator zapisu już istnieje." }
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

    @Synchronized
    fun list(): List<SavedMeasurementSummary> = directory.listFiles()
        ?.filter { it.isFile && it.name.endsWith(EXTENSION) }
        ?.mapNotNull { item ->
            runCatching { item.bufferedReader(Charsets.UTF_8).use { withDetails(readSummary(JSONObject(it.readLine()))) } }.getOrNull()
        }?.sortedByDescending { it.savedAt } ?: emptyList()

    @Synchronized
    fun load(id: String): SavedMeasurement = file(id).bufferedReader(Charsets.UTF_8).use { reader ->
        val summary = withDetails(readSummary(JSONObject(reader.readLine())))
        require(summary.id == id)
        require(summary.count in 1..MAX_CAPTURE)
        val readings = reader.lineSequence().take(summary.count + 1).map { readReading(JSONObject(it)) }.toList()
        if (readings.size != summary.count) throw IOException("Niepełny zapis pomiarów.")
        SavedMeasurement(summary, readings)
    }

    @Synchronized
    fun delete(id: String): Boolean {
        val deleted = file(id).delete()
        if (deleted) {
            detailsFile(id).delete()
            photoFile(id).delete()
            checkpointFile(id).delete()
        }
        return deleted
    }

    data class RecoveryResult(val recovered: Int, val samples: Int, val failed: Int)

    private fun checkpointFile(id: String) = File(directory, file(id).name + CHECKPOINT_EXT)

    /** One append-only private journal per active recording. Each sample is flushed to disk. */
    @Synchronized
    fun beginCheckpoint(id: String, trigger: RecorderTrigger? = null, preceding: List<Ut61dReading> = emptyList()) {
        require(preceding.size < MAX_CAPTURE && (preceding.isEmpty() || trigger?.precedingCount == preceding.size))
        if (!directory.exists() && !directory.mkdirs() && !directory.isDirectory) throw IOException("Nie można utworzyć archiwum.")
        val target = checkpointFile(id)
        require(!target.exists() && !file(id).exists())
        val tmp = File(directory, ".$id.checkpoint.tmp")
        try {
            FileOutputStream(tmp).use { output ->
                val header = JSONObject().put("schema",1).put("id",id).put("startedAt",System.currentTimeMillis())
                trigger?.let { header.put("alarmTimestamp", it.timestamp).put("precedingCount", it.precedingCount) }
                val writer = output.bufferedWriter(Charsets.UTF_8)
                writer.appendLine(header.toString())
                preceding.forEach { writer.appendLine(readingJson(it).toString()) }
                writer.flush()
                output.fd.sync()
            }
            if (!tmp.renameTo(target)) throw IOException("Nie udało się rozpocząć dziennika.")
        } finally { tmp.delete() }
    }

    @Synchronized
    fun appendCheckpoint(id: String, reading: Ut61dReading) {
        val target = checkpointFile(id)
        if (!target.isFile) throw IOException("Brak dziennika rejestracji.")
        FileOutputStream(target,true).use { output ->
            output.write((readingJson(reading).toString()+"\n").toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }

    @Synchronized
    fun discardEmptyCheckpoint(id: String) {
        val target = checkpointFile(id)
        if (target.exists() && !target.delete()) throw IOException("Nie można usunąć pustego dziennika.")
    }

    /** Stable id means an interrupted finalization is idempotent on restart. */
    @Synchronized
    fun finishCheckpoint(id: String, readings: List<Ut61dReading>, trigger: RecorderTrigger? = null): SavedMeasurementSummary {
        val summary = if (file(id).exists()) {
            val existing = load(id)
            require(existing.summary.kind == RecordKind.AUTO_SERIES && existing.readings == readings)
            existing.summary
        } else saveWithId(id,RecordKind.AUTO_SERIES,readings,recovered=false,trigger=trigger)
        checkpointFile(id).delete()
        return summary
    }

    /** Recover the readable prefix if the final write was torn. Unreadable journals
     * are retained rather than deleted, and a completed archive is not duplicated. */
    @Synchronized
    fun recoverCheckpoints(): RecoveryResult {
        var recovered = 0
        var sampleCount = 0
        var failed = 0
        directory.listFiles()?.filter { it.isFile && it.name.endsWith(EXTENSION + CHECKPOINT_EXT) }?.forEach { pending ->
            try {
                val id = pending.name.removeSuffix(EXTENSION + CHECKPOINT_EXT)
                if (file(id).exists()) {
                    load(id) // Only remove journal if the archived record is readable.
                    if (!pending.delete()) failed++
                } else {
                    val samples = ArrayList<Ut61dReading>()
                    var invalid = false
                    var trigger: RecorderTrigger? = null
                    pending.bufferedReader(Charsets.UTF_8).use { reader ->
                        val header = JSONObject(reader.readLine())
                        require(header.getInt("schema") == 1 && header.getString("id") == id)
                        trigger = runCatching { RecorderTrigger(header.getLong("alarmTimestamp"),header.getInt("precedingCount")) }.getOrNull()
                        while (samples.size < MAX_CAPTURE) {
                            val line = reader.readLine() ?: break
                            val reading = runCatching { readReading(JSONObject(line)) }.getOrNull()
                            if (reading == null) { invalid = true; break }
                            samples.add(reading)
                        }
                    }
                    if (samples.isNotEmpty()) {
                        saveWithId(id,RecordKind.AUTO_SERIES,samples,recovered=true,trigger=trigger)
                        recovered++; sampleCount += samples.size
                        if (!pending.delete()) failed++
                    } else if (invalid) {
                        failed++ // Keep a damaged journal that has no readable samples.
                    } else if (!pending.delete()) failed++
                }
            } catch (_: Exception) { failed++ }
        }
        return RecoveryResult(recovered,sampleCount,failed)
    }

    private fun photoFile(id: String): File = File(directory, file(id).name + ".photo.jpg")

    @Synchronized
    fun writePhoto(id: String, jpeg: ByteArray): SavedMeasurementSummary {
        require(jpeg.size in 4..MAX_PHOTO_BYTES)
        require(jpeg[0] == 0xff.toByte() && jpeg[1] == 0xd8.toByte() &&
            jpeg[jpeg.lastIndex - 1] == 0xff.toByte() && jpeg.last() == 0xd9.toByte())
        val record = load(id)
        val target = photoFile(id)
        val temporary = File(directory, ".$id.photo.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(jpeg)
                output.fd.sync()
            }
            if (!temporary.renameTo(target)) throw IOException("Nie udało się zapisać zdjęcia.")
        } finally {
            temporary.delete()
        }
        return record.summary.copy(photoRevision = target.lastModified())
    }

    @Synchronized
    fun readPhoto(id: String): ByteArray? {
        if (!file(id).isFile) throw IOException("Nie znaleziono zapisu.")
        val target = photoFile(id)
        if (!target.isFile) return null
        if (target.length() !in 4L..MAX_PHOTO_BYTES.toLong()) throw IOException("Nieprawidłowy plik zdjęcia.")
        return target.readBytes()
    }

    @Synchronized
    fun deletePhoto(id: String): SavedMeasurementSummary {
        val record = load(id)
        val target = photoFile(id)
        if (target.exists() && !target.delete()) throw IOException("Nie udało się usunąć zdjęcia.")
        return record.summary.copy(photoRevision = null)
    }

    private fun detailsFile(id: String): File = File(directory, file(id).name + ".details.json")

    private fun detailsJson(details: SessionDetails) = JSONObject().apply {
        put("project", details.project); put("name", details.name); put("notes", details.notes)
        put("markers", JSONArray().apply {
            details.markers.forEach { marker -> put(JSONObject().apply {
                put("timestamp", marker.timestamp); put("label", marker.label)
            }) }
        })
    }

    private fun withDetails(summary: SavedMeasurementSummary): SavedMeasurementSummary {
        val sidecar = detailsFile(summary.id)
        val photo = photoFile(summary.id).takeIf { it.isFile }?.lastModified()
        if (!sidecar.isFile) return summary.copy(photoRevision = photo)
        val details = runCatching {
            val j = JSONObject(sidecar.readText(Charsets.UTF_8))
            val markers = j.optJSONArray("markers") ?: JSONArray()
            SessionDetails(j.optString("project"), j.optString("name"), j.optString("notes"),
                (0 until markers.length()).map { i ->
                    val marker = markers.getJSONObject(i)
                    SessionMarker(marker.getLong("timestamp"), marker.getString("label"))
                }).validated(summary.firstTime, summary.lastTime)
        }.getOrDefault(SessionDetails())
        return summary.copy(details = details, photoRevision = photo)
    }

    @Synchronized
    fun updateDetails(id: String, details: SessionDetails): SavedMeasurementSummary {
        val record = load(id)
        val validated = details.validated(record.summary.firstTime, record.summary.lastTime)
        require(validated.markers.all { marker -> record.readings.any { it.timestamp == marker.timestamp } }) {
            "Znacznik musi odpowiadać zapisanej próbce."
        }
        val target = detailsFile(id)
        val temporary = File(directory, ".$id.details.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(detailsJson(validated).toString().toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (!temporary.renameTo(target)) throw IOException("Nie udało się zapisać opisu.")
        } finally {
            temporary.delete()
        }
        return record.summary.copy(details = validated)
    }

    /** Streaming export, without changing CSV or the original archive format. */
    @Synchronized
    fun writeJson(id: String, writer: Writer) {
        val record = load(id)
        writer.write("{\"schema\":1,\"summary\":")
        writer.write(summaryJson(record.summary).toString())
        writer.write(",\"details\":")
        writer.write(detailsJson(record.summary.details).toString())
        writer.write(",\"readings\":[")
        record.readings.forEachIndexed { index, reading ->
            if (index > 0) writer.write(",")
            writer.write(readingJson(reading).toString())
        }
        writer.write("]}")
        writer.flush()
    }

    private fun summaryJson(s: SavedMeasurementSummary) = JSONObject().apply {
        put("schema", 1); put("id", s.id); put("kind", s.kind.name); put("savedAt", s.savedAt)
        put("count", s.count); put("units", JSONArray(s.units)); put("firstTime", s.firstTime)
        put("lastTime", s.lastTime); put("lastValue", s.lastValue)
        put("hasPhoto", s.photoRevision != null)
        put("recovered", s.recovered)
        s.details.markers.firstOrNull { it.label == ALARM_MARKER }?.let { put("alarmTimestamp",it.timestamp) }
    }

    private fun readSummary(j: JSONObject): SavedMeasurementSummary {
        require(j.getInt("schema") == 1)
        val units = j.getJSONArray("units")
        return SavedMeasurementSummary(j.getString("id"), RecordKind.valueOf(j.getString("kind")),
            j.getLong("savedAt"), j.getInt("count"), (0 until units.length()).map { units.getString(it) },
            j.getLong("firstTime"), j.getLong("lastTime"), j.getString("lastValue"),
            details = SessionDetails(markers = listOfNotNull(j.optLong("alarmTimestamp",Long.MIN_VALUE)
                .takeIf { it in j.getLong("firstTime")..j.getLong("lastTime") && it != Long.MIN_VALUE }
                ?.let { SessionMarker(it,ALARM_MARKER) })), recovered = j.optBoolean("recovered",false))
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
