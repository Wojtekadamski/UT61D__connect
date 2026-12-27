package com.wadamski.ut61dconnect.storage

import android.content.Context
import com.wadamski.ut61dconnect.model.*
import org.json.JSONArray
import org.json.JSONObject

/** Versioned, local-only profile settings; loading does not arm an alarm or start recording. */
object ProfileCodec {
    fun encode(profiles: List<MeasurementProfile>): String = JSONArray().apply {
        profiles.forEach { profile ->
            put(JSONObject().put("schema", 1).put("id", profile.id).put("name", profile.name)
                .put("alarm", profile.alarm?.let(::encodeAlarm) ?: JSONObject.NULL)
                .put("recorder", encodeRecorder(profile.recorder))
                .put("stability", profile.stability?.let(::encodeStability) ?: JSONObject.NULL))
        }
    }.toString()

    fun decode(text: String): List<MeasurementProfile> = runCatching {
        val array = JSONArray(text)
        (0 until array.length()).mapNotNull { i ->
            runCatching {
                val json = array.getJSONObject(i)
                require(json.getInt("schema") == 1)
                MeasurementProfile(json.getString("id"), json.getString("name"),
                    if (json.isNull("alarm")) null else decodeAlarm(json.getJSONObject("alarm")),
                    decodeRecorder(json.getJSONObject("recorder")),
                    if (json.isNull("stability")) null else decodeStability(json.getJSONObject("stability")))
            }.getOrNull()
        }.take(100)
    }.getOrElse { emptyList() }

    private fun encodeStability(config: StabilityConfig) = JSONObject()
        .put("mode", config.key.mode ?: JSONObject.NULL).put("unit", config.key.unit)
        .put("ac", config.key.ac).put("dc", config.key.dc).put("relative", config.key.relative)
        .put("seconds", config.seconds).put("tolerance", config.tolerance)

    private fun decodeStability(json: JSONObject) = StabilityConfig(
        MeasurementKey(if (json.isNull("mode")) null else json.getInt("mode"), json.getString("unit"),
            json.getBoolean("ac"), json.getBoolean("dc"), json.optBoolean("relative")),
        json.getInt("seconds"), json.getDouble("tolerance")
    )

    private fun encodeRecorder(config: RecorderConfig) =
        JSONObject().put("duration", config.durationSeconds).put("interval", config.intervalSeconds)

    private fun decodeRecorder(json: JSONObject) =
        RecorderConfig(json.getInt("duration"), json.getInt("interval"))

    private fun encodeAlarm(rule: AlarmRule) = JSONObject()
        .put("mode", rule.key.mode ?: JSONObject.NULL).put("unit", rule.key.unit)
        .put("ac", rule.key.ac).put("dc", rule.key.dc).put("relative", rule.key.relative)
        .put("lower", rule.lower ?: JSONObject.NULL).put("upper", rule.upper ?: JSONObject.NULL)
        .put("sound", rule.sound).put("vibration", rule.vibration)
        .put("hysteresis", rule.hysteresis).put("dwell", rule.dwellSeconds)
        .put("trigger", rule.triggerRecording?.let(::encodeRecorder) ?: JSONObject.NULL)
        .put("stopOnReturn", rule.stopRecordingOnReturn)
        .put("preTriggerSeconds", rule.preTriggerSeconds)

    private fun decodeAlarm(json: JSONObject) = AlarmRule(
        MeasurementKey(if (json.isNull("mode")) null else json.getInt("mode"), json.getString("unit"),
            json.getBoolean("ac"), json.getBoolean("dc"), json.optBoolean("relative")),
        if (json.isNull("lower")) null else json.getDouble("lower"),
        if (json.isNull("upper")) null else json.getDouble("upper"),
        json.getBoolean("sound"), json.getBoolean("vibration"),
        json.optDouble("hysteresis", 0.0), json.optInt("dwell", 0),
        if (json.isNull("trigger")) null else decodeRecorder(json.getJSONObject("trigger")),
        json.optBoolean("stopOnReturn"), json.optInt("preTriggerSeconds", 0)
    )
}

class MeasurementProfileStore(context: Context) {
    private val preferences = context.getSharedPreferences("measurement_profiles", Context.MODE_PRIVATE)
    fun load(): List<MeasurementProfile> = ProfileCodec.decode(preferences.getString("profiles", "[]") ?: "[]")
    fun save(items: List<MeasurementProfile>) {
        require(items.size <= 100) { "Limit 100 profili." }
        preferences.edit().putString("profiles", ProfileCodec.encode(items)).apply()
    }
}
