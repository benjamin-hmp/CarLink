package com.carlink.app.ui.settings

import android.content.SharedPreferences
import org.json.JSONArray

internal enum class VideoTiming { STANDARD, DIRECT, PACED }

/** These are the values requested from the iPhone. Delivered frame rate can differ. */
internal data class ResponseProfile(val fps: Int, val scale: Int, val timing: VideoTiming) {
    companion object {
        fun from(values: Map<String, String>?): ResponseProfile? {
            val fps = values?.get("cp_fps")?.toIntOrNull() ?: return null
            val scale = values["cp_scale"]?.toIntOrNull() ?: return null
            val direct = values["cp_direct_output"]?.toBooleanStrictOrNull() ?: return null
            val paced = values["cp_smooth"]?.toBooleanStrictOrNull() ?: return null
            return ResponseProfile(fps, scale, when {
                paced -> VideoTiming.PACED
                direct -> VideoTiming.DIRECT
                else -> VideoTiming.STANDARD
            })
        }
    }
}

internal class CameraTrial private constructor(
    val profile: ResponseProfile, val captureFps: Double, val contact: Int, val changed: Int,
) {
    val frameMs get() = 1000.0 / captureFps
    val elapsedMs get() = (changed - contact) * frameMs

    companion object {
        fun from(profile: ResponseProfile, captureFps: Double?, contact: Int?, changed: Int?): CameraTrial? {
            if (captureFps == null || !captureFps.isFinite() || captureFps < 1.0 ||
                contact == null || changed == null || contact < 0 || changed < contact) return null
            return CameraTrial(profile, captureFps, contact, changed)
        }
    }
}

internal fun List<CameraTrial>.medianMs(): Double {
    val times = map { it.elapsedMs }.sorted()
    return (times[(size - 1) / 2] + times[size / 2]) / 2
}

internal class TouchResponseMeasurements(private val preferences: SharedPreferences) {
    private val key = "camera_trials"

    fun load(): List<CameraTrial> {
        val entries = runCatching { JSONArray(preferences.getString(key, "[]")) }.getOrNull() ?: return emptyList()
        return (0 until entries.length()).mapNotNull { index ->
            val row = entries.optJSONArray(index) ?: return@mapNotNull null
            runCatching {
                val profile = ResponseProfile(row.getInt(0), row.getInt(1), VideoTiming.valueOf(row.getString(2)))
                CameraTrial.from(profile, row.getDouble(3), row.getInt(4), row.getInt(5))
            }.getOrNull()
        }
    }

    fun append(trial: CameraTrial): List<CameraTrial> {
        val trials = (load() + trial).takeLast(100)
        val entries = JSONArray()
        for (item in trials) {
            entries.put(JSONArray(listOf(item.profile.fps, item.profile.scale, item.profile.timing.name,
                item.captureFps, item.contact, item.changed)))
        }
        preferences.edit().putString(key, entries.toString()).apply()
        return trials
    }
}
