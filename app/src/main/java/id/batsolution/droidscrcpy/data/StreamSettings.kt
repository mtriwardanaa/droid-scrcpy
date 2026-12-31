package id.batsolution.droidscrcpy.data

import android.content.Context
import org.json.JSONObject

data class StreamSettings(
    val maxSize: Int = 1280,
    val bitRate: Int = 4_000_000,
    val maxFps: Int = 60,
    val videoCodec: String = CODEC_H264,
    val audioEnabled: Boolean = false,
    val clipboardAutosync: Boolean = false,
    val autoScreenOff: Boolean = false,
    val powerOffOnClose: Boolean = false,
    val virtualDisplay: Boolean = false,
    val showStats: Boolean = true
) {
    val summary: String
        get() {
            val res = if (maxSize == 0) "Asli" else "${maxSize}p"
            val br = "${bitRate / 1_000_000} Mbps"
            val codecLabel = if (videoCodec == CODEC_H265) "H.265" else "H.264"
            val base = "$res, $br, ${maxFps}fps $codecLabel"
            val extras = buildList {
                if (audioEnabled) add("Audio")
                if (autoScreenOff) add("Layar mati")
                if (virtualDisplay) add("VD")
            }
            return if (extras.isEmpty()) base else "$base (${extras.joinToString(", ")})"
        }

    fun toJson(): JSONObject = JSONObject().apply {
        put("maxSize", maxSize)
        put("bitRate", bitRate)
        put("maxFps", maxFps)
        put("videoCodec", videoCodec)
        put("audioEnabled", audioEnabled)
        put("clipboardAutosync", clipboardAutosync)
        put("autoScreenOff", autoScreenOff)
        put("powerOffOnClose", powerOffOnClose)
        put("virtualDisplay", virtualDisplay)
        put("showStats", showStats)
    }

    companion object {
        const val CODEC_H264 = "h264"
        const val CODEC_H265 = "h265"

        val MAX_SIZE_OPTIONS = listOf(720, 960, 1280, 1600, 0)
        val BIT_RATE_OPTIONS = listOf(1_000_000, 2_000_000, 4_000_000, 6_000_000, 8_000_000)
        val MAX_FPS_OPTIONS = listOf(15, 30, 60)
        val CODEC_OPTIONS = listOf(CODEC_H264, CODEC_H265)

        val PRESET_SAVER = StreamSettings(maxSize = 720, bitRate = 1_000_000, maxFps = 30)
        val PRESET_BALANCED = StreamSettings(maxSize = 1280, bitRate = 4_000_000, maxFps = 60)
        val PRESET_SHARP = StreamSettings(maxSize = 0, bitRate = 8_000_000, maxFps = 60)

        fun fromJson(obj: JSONObject): StreamSettings = StreamSettings(
            maxSize = obj.optInt("maxSize", 1280),
            bitRate = obj.optInt("bitRate", 4_000_000),
            maxFps = obj.optInt("maxFps", 60),
            videoCodec = obj.optString("videoCodec", CODEC_H264).let {
                if (it == CODEC_H265) CODEC_H265 else CODEC_H264
            },
            audioEnabled = obj.optBoolean("audioEnabled", false),
            clipboardAutosync = obj.optBoolean("clipboardAutosync", false),
            autoScreenOff = obj.optBoolean("autoScreenOff", false),
            powerOffOnClose = obj.optBoolean("powerOffOnClose", false),
            virtualDisplay = obj.optBoolean("virtualDisplay", false),
            showStats = obj.optBoolean("showStats", true)
        )
    }
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): StreamSettings {
        val raw = prefs.getString(KEY_SETTINGS_JSON, null)
        if (!raw.isNullOrBlank()) {
            return runCatching { StreamSettings.fromJson(JSONObject(raw)) }
                .getOrElse { StreamSettings() }
        }
        // Migrate legacy flat keys from v1.x
        return StreamSettings(
            maxSize = prefs.getInt(KEY_MAX_SIZE, 1280),
            bitRate = prefs.getInt(KEY_BIT_RATE, 4_000_000),
            maxFps = prefs.getInt(KEY_MAX_FPS, 60),
            autoScreenOff = prefs.getBoolean(KEY_AUTO_SCREEN_OFF, false),
            powerOffOnClose = prefs.getBoolean(KEY_POWER_OFF_ON_CLOSE, false)
        )
    }

    fun save(settings: StreamSettings) {
        prefs.edit()
            .putString(KEY_SETTINGS_JSON, settings.toJson().toString())
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "droid_scrcpy_settings"
        private const val KEY_SETTINGS_JSON = "settings_json"
        private const val KEY_MAX_SIZE = "max_size"
        private const val KEY_BIT_RATE = "bit_rate"
        private const val KEY_MAX_FPS = "max_fps"
        private const val KEY_AUTO_SCREEN_OFF = "auto_screen_off"
        private const val KEY_POWER_OFF_ON_CLOSE = "power_off_on_close"
    }
}
