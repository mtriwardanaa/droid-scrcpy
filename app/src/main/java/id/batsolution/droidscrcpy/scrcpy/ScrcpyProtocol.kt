package id.batsolution.droidscrcpy.scrcpy

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/**
 * Binary protocol helpers matching scrcpy-server v5.2.
 */
object ScrcpyProtocol {
    const val SERVER_VERSION = "5.2"
    const val REMOTE_SERVER_PATH = "/data/local/tmp/scrcpy-server.jar"

    const val DEVICE_NAME_LENGTH = 64

    // Video codec IDs (4-byte ASCII)
    const val CODEC_ID_H264 = 0x68_32_36_34 // "h264"
    const val CODEC_ID_H265 = 0x68_32_36_35 // "h265"

    // Audio codec IDs (4-byte ASCII)
    const val CODEC_ID_AAC = 0x00_61_61_63 // "aac"
    const val CODEC_ID_OPUS = 0x6f_70_75_73 // "opus"

    const val CODEC_ID_DISABLED = 0
    const val CODEC_ID_CONFIG_ERROR = 1

    const val PACKET_FLAG_SESSION: Long = 1L shl 63
    const val PACKET_FLAG_CONFIG: Long = 1L shl 62
    const val PACKET_FLAG_KEY_FRAME: Long = 1L shl 61
    const val PACKET_PTS_MASK: Long = PACKET_FLAG_KEY_FRAME - 1L

    // ControlMessage types (v5.2)
    const val TYPE_INJECT_KEYCODE = 0
    const val TYPE_INJECT_TEXT = 1
    const val TYPE_INJECT_TOUCH_EVENT = 2
    const val TYPE_INJECT_SCROLL_EVENT = 3
    const val TYPE_BACK_OR_SCREEN_ON = 4
    const val TYPE_EXPAND_NOTIFICATION_PANEL = 5
    const val TYPE_EXPAND_SETTINGS_PANEL = 6
    const val TYPE_COLLAPSE_PANELS = 7
    const val TYPE_GET_CLIPBOARD = 8
    const val TYPE_SET_CLIPBOARD = 9
    const val TYPE_SET_DISPLAY_POWER = 10
    const val TYPE_ROTATE_DEVICE = 11
    const val TYPE_START_APP = 16
    const val TYPE_RESET_VIDEO = 17
    const val TYPE_SCAN_FILE = 22

    // DeviceMessage types (v5.2, server -> client)
    const val DEVICE_MSG_CLIPBOARD = 0
    const val DEVICE_MSG_ACK_CLIPBOARD = 1
    const val DEVICE_MSG_UHID_OUTPUT = 2

    const val COPY_KEY_NONE = 0
    const val INJECT_TEXT_MAX_LENGTH = 300

    fun encodeKeycode(
        action: Int,
        keycode: Int,
        repeat: Int = 0,
        metaState: Int = 0
    ): ByteArray {
        return ByteBuffer.allocate(14).order(ByteOrder.BIG_ENDIAN).apply {
            put(TYPE_INJECT_KEYCODE.toByte())
            put(action.toByte())
            putInt(keycode)
            putInt(repeat)
            putInt(metaState)
        }.array()
    }

    fun encodeTouchEvent(
        action: Int,
        pointerId: Long,
        x: Int,
        y: Int,
        screenWidth: Int,
        screenHeight: Int,
        pressure: Float,
        actionButton: Int = 0,
        buttons: Int = 0
    ): ByteArray {
        val u16Pressure = (pressure.coerceIn(0f, 1f) * 65535f).roundToInt().toShort()
        val clampedX = x.coerceIn(0, (screenWidth - 1).coerceAtLeast(0))
        val clampedY = y.coerceIn(0, (screenHeight - 1).coerceAtLeast(0))
        return ByteBuffer.allocate(32).order(ByteOrder.BIG_ENDIAN).apply {
            put(TYPE_INJECT_TOUCH_EVENT.toByte())
            put(action.toByte())
            putLong(pointerId)
            putInt(clampedX)
            putInt(clampedY)
            putShort(screenWidth.coerceIn(0, 65535).toShort())
            putShort(screenHeight.coerceIn(0, 65535).toShort())
            putShort(u16Pressure)
            putInt(actionButton)
            putInt(buttons)
        }.array()
    }

    fun encodeBackOrScreenOn(action: Int): ByteArray {
        return byteArrayOf(TYPE_BACK_OR_SCREEN_ON.toByte(), action.toByte())
    }

    fun encodeEmpty(type: Int): ByteArray {
        return byteArrayOf(type.toByte())
    }

    fun encodeSetDisplayPower(on: Boolean): ByteArray {
        return byteArrayOf(TYPE_SET_DISPLAY_POWER.toByte(), if (on) 1 else 0)
    }

    fun encodeInjectText(text: String): ByteArray {
        val utf8 = text.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(5 + utf8.size).order(ByteOrder.BIG_ENDIAN).apply {
            put(TYPE_INJECT_TEXT.toByte())
            putInt(utf8.size)
            put(utf8)
        }.array()
    }

    fun encodeGetClipboard(copyKey: Int = COPY_KEY_NONE): ByteArray {
        return byteArrayOf(TYPE_GET_CLIPBOARD.toByte(), copyKey.toByte())
    }

    fun encodeSetClipboard(sequence: Long, text: String, paste: Boolean): ByteArray {
        val utf8 = text.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(14 + utf8.size).order(ByteOrder.BIG_ENDIAN).apply {
            put(TYPE_SET_CLIPBOARD.toByte())
            putLong(sequence)
            put(if (paste) 1 else 0)
            putInt(utf8.size)
            put(utf8)
        }.array()
    }

    fun encodeStartApp(packageName: String): ByteArray {
        val utf8 = packageName.toByteArray(Charsets.UTF_8)
        val len = utf8.size.coerceAtMost(255)
        return ByteBuffer.allocate(2 + len).apply {
            put(TYPE_START_APP.toByte())
            put(len.toByte())
            put(utf8, 0, len)
        }.array()
    }

    fun encodeScanFile(remotePath: String): ByteArray {
        val utf8 = remotePath.toByteArray(Charsets.UTF_8)
        return ByteBuffer.allocate(5 + utf8.size).order(ByteOrder.BIG_ENDIAN).apply {
            put(TYPE_SCAN_FILE.toByte())
            putInt(utf8.size)
            put(utf8)
        }.array()
    }

    fun buildServerCommand(
        scid: Int,
        maxSize: Int = 1280,
        bitRate: Int = 4_000_000,
        maxFps: Int = 60,
        videoCodec: String = "h264",
        audio: Boolean = false,
        clipboardAutosync: Boolean = false,
        keepActive: Boolean = false,
        powerOffOnClose: Boolean = false,
        virtualDisplay: Boolean = false
    ): String {
        val scidHex = String.format("%08x", scid)
        return buildString {
            append("CLASSPATH=$REMOTE_SERVER_PATH ")
            append("app_process / com.genymobile.scrcpy.Server ")
            append("$SERVER_VERSION ")
            append("scid=$scidHex ")
            append("log_level=info ")
            append("tunnel_forward=true ")
            append("video=true ")
            append("video_codec=$videoCodec ")
            if (audio) {
                append("audio=true ")
                append("audio_codec=aac ")
                append("audio_source=output ")
            } else {
                append("audio=false ")
            }
            append("control=true ")
            append("max_size=$maxSize ")
            append("video_bit_rate=$bitRate ")
            append("max_fps=$maxFps ")
            append("clipboard_autosync=$clipboardAutosync ")
            // Keep scrcpy-server.jar cached so reconnects are instant and list_apps works during sessions
            append("cleanup=false ")
            append("power_on=true ")
            if (keepActive) append("keep_active=true ")
            if (powerOffOnClose) append("power_off_on_close=true ")
            if (virtualDisplay) {
                append("new_display= ")
                append("vd_destroy_content=true ")
                append("vd_system_decorations=true ")
            }
            append("send_dummy_byte=true ")
            append("send_device_meta=true ")
            append("send_stream_meta=true ")
            append("send_frame_meta=true")
        }
    }
}
