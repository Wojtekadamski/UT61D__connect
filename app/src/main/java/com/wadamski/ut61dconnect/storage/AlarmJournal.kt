package com.wadamski.ut61dconnect.storage

import android.content.Context
import com.wadamski.ut61dconnect.model.AlarmEvent
import com.wadamski.ut61dconnect.model.AlarmStatus
import org.json.JSONArray
import org.json.JSONObject
import java.io.Writer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class AlarmJournal(context: Context) {
    private val preferences = context.getSharedPreferences("alarm_journal", Context.MODE_PRIVATE)

    fun load(): List<AlarmEvent> = runCatching {
        val array = JSONArray(preferences.getString("events", "[]"))
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val e = array.getJSONObject(i)
                AlarmEvent(e.getLong("time"), AlarmStatus.valueOf(e.getString("status")),
                    e.getDouble("value"), e.getString("unit"), e.optBoolean("recording"))
            }.getOrNull()
        }.take(MAX_EVENTS)
    }.getOrElse { emptyList() }

    fun save(events: List<AlarmEvent>) {
        val json = JSONArray()
        for (e in events.take(MAX_EVENTS)) {
            json.put(JSONObject().put("time", e.timestamp).put("status", e.status.name)
                .put("value", e.value).put("unit", e.unit).put("recording", e.startedRecording))
        }
        preferences.edit().putString("events", json.toString()).apply()
    }

    companion object { const val MAX_EVENTS = 500 }
}

object AlarmEventCsv {
    fun write(events: List<AlarmEvent>, writer: Writer) {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        writer.write("timestamp_utc,timestamp_ms,event,value,unit,started_recording\r\n")
        for (e in events.asReversed()) {
            val unit = "\"" + e.unit.replace("\"", "\"\"") + "\""
            writer.write(listOf(format.format(Date(e.timestamp)), e.timestamp.toString(), e.status.name,
                e.value.toString(), unit, e.startedRecording.toString()).joinToString(",") + "\r\n")
        }
        writer.flush()
    }
}
