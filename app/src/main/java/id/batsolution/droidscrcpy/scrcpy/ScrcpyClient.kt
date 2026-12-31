package id.batsolution.droidscrcpy.scrcpy

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.Log
import android.view.KeyEvent
import android.view.Surface
import id.batsolution.droidscrcpy.adb.DroidAdbManager
import id.batsolution.droidscrcpy.data.StreamSettings
import io.github.muntashirakon.adb.AdbPairingRequiredException
import io.github.muntashirakon.adb.AdbStream
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

data class RemoteAppInfo(
    val name: String,
    val packageName: String,
    val isSystem: Boolean
)

data class StreamStats(
    val fps: Int = 0,
    val kbps: Int = 0,
    val width: Int = 0,
    val height: Int = 0,
    val codecLabel: String = "H.264"
)

class ScrcpyClient(
    private val context: Context,
    private val host: String,
    private val port: Int,
    private val settings: StreamSettings,
    private val listener: Listener
) {
    interface Listener {
        fun onStatus(message: String)
        fun onDeviceMeta(deviceName: String)
        fun onVideoSize(width: Int, height: Int)
        fun onStats(stats: StreamStats)
        fun onAudioState(active: Boolean, message: String? = null)
        fun onVirtualDisplayWarning(message: String)
        fun onStreaming()
        fun onClipboardReceived(text: String)
        fun onError(message: String)
        fun onClosed()
    }

    private val adb: DroidAdbManager by lazy { DroidAdbManager.getInstance(context) }
    private val running = AtomicBoolean(false)
    private val controlExecutor = Executors.newSingleThreadExecutor()
    private val clipboardSeq = AtomicLong(1L)

    private var workerThread: Thread? = null
    private var audioThread: Thread? = null
    private var shellStream: AdbStream? = null
    private var videoStream: AdbStream? = null
    private var audioStream: AdbStream? = null
    private var controlStream: AdbStream? = null

    @Volatile
    private var controlOut: java.io.OutputStream? = null

    private val decoderLock = Any()
    private var codec: MediaCodec? = null
    private var videoMimeType: String = MediaFormat.MIMETYPE_VIDEO_AVC
    private var activeCodecLabel: String = "H.264"
    private var currentSurface: Surface? = null
    private var lastConfigPacket: ByteArray? = null
    private var waitingForKeyFrame = false

    @Volatile
    var audioMuted: Boolean = false

    @Volatile
    var audioActive: Boolean = false
        private set

    @Volatile
    var videoWidth: Int = 0
        private set

    @Volatile
    var videoHeight: Int = 0
        private set

    @Volatile
    private var serverExitMessage: String? = null

    fun start() {
        if (!running.compareAndSet(false, true)) return
        workerThread = Thread({ runSession() }, "ScrcpyClient").apply { start() }
    }

    fun attachSurface(surface: Surface) {
        synchronized(decoderLock) {
            currentSurface = surface
            if (videoWidth > 0 && videoHeight > 0 && lastConfigPacket != null) {
                initOrResetDecoderLocked(videoWidth, videoHeight, lastConfigPacket)
                waitingForKeyFrame = true
                sendControl(ScrcpyProtocol.encodeEmpty(ScrcpyProtocol.TYPE_RESET_VIDEO))
            }
        }
    }

    fun detachSurface() {
        synchronized(decoderLock) {
            currentSurface = null
            releaseDecoderLocked()
        }
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        controlExecutor.shutdownNow()
        try {
            videoStream?.close()
        } catch (_: Exception) {
        }
        try {
            audioStream?.close()
        } catch (_: Exception) {
        }
        try {
            controlStream?.close()
        } catch (_: Exception) {
        }
        try {
            shellStream?.close()
        } catch (_: Exception) {
        }
        try {
            adb.disconnect()
        } catch (_: Exception) {
        }
        synchronized(decoderLock) {
            releaseDecoderLocked()
        }
        audioThread?.interrupt()
        workerThread?.interrupt()
    }

    fun sendTouch(action: Int, pointerId: Long, x: Int, y: Int, pressure: Float) {
        val w = videoWidth
        val h = videoHeight
        if (w <= 0 || h <= 0) return
        val packet = ScrcpyProtocol.encodeTouchEvent(
            action = action,
            pointerId = pointerId,
            x = x,
            y = y,
            screenWidth = w,
            screenHeight = h,
            pressure = pressure
        )
        sendControl(packet)
    }

    fun sendKeyTap(keycode: Int) {
        sendControl(ScrcpyProtocol.encodeKeycode(KeyEvent.ACTION_DOWN, keycode))
        sendControl(ScrcpyProtocol.encodeKeycode(KeyEvent.ACTION_UP, keycode))
    }

    fun sendBackOrScreenOn() {
        sendControl(ScrcpyProtocol.encodeBackOrScreenOn(KeyEvent.ACTION_DOWN))
        sendControl(ScrcpyProtocol.encodeBackOrScreenOn(KeyEvent.ACTION_UP))
    }

    fun sendRotateDevice() {
        sendControl(ScrcpyProtocol.encodeEmpty(ScrcpyProtocol.TYPE_ROTATE_DEVICE))
    }

    fun sendExpandNotifications() {
        sendControl(ScrcpyProtocol.encodeEmpty(ScrcpyProtocol.TYPE_EXPAND_NOTIFICATION_PANEL))
    }

    fun sendText(text: String) {
        if (text.isEmpty()) return
        text.chunked(ScrcpyProtocol.INJECT_TEXT_MAX_LENGTH).forEach { chunk ->
            sendControl(ScrcpyProtocol.encodeInjectText(chunk))
        }
    }

    fun sendClipboard(text: String, paste: Boolean) {
        val seq = clipboardSeq.getAndIncrement()
        sendControl(ScrcpyProtocol.encodeSetClipboard(seq, text, paste))
    }

    fun requestClipboard() {
        sendControl(ScrcpyProtocol.encodeGetClipboard(ScrcpyProtocol.COPY_KEY_NONE))
    }

    fun setDisplayPower(on: Boolean) {
        sendControl(ScrcpyProtocol.encodeSetDisplayPower(on))
    }

    fun startApp(packageName: String) {
        if (packageName.isBlank()) return
        sendControl(ScrcpyProtocol.encodeStartApp(packageName))
    }

    fun listInstalledApps(): Result<List<RemoteAppInfo>> = runCatching {
        if (!adb.isConnected) throw IOException("Belum terhubung ke ADB target.")

        // 1. Try scrcpy-server list_apps=true cleanup=false for human-readable labels
        val scrcpyApps = runCatching {
            ensureServerPushed()
            val cmd = "CLASSPATH=${ScrcpyProtocol.REMOTE_SERVER_PATH} " +
                "app_process / com.genymobile.scrcpy.Server ${ScrcpyProtocol.SERVER_VERSION} " +
                "log_level=error cleanup=false list_apps=true"
            val out = runWithTimeout(20_000, "Timeout mengambil daftar aplikasi (20s)") {
                adb.shellExec(cmd)
            }
            parseAppList(out)
        }.getOrElse { err ->
            Log.w(TAG, "scrcpy list_apps failed, falling back to pm: ${err.message}")
            emptyList()
        }
        if (scrcpyApps.isNotEmpty()) return@runCatching scrcpyApps

        // 2. Reliable fallback using Android's built-in pm command (instant, no second JVM)
        val userPkgs = runWithTimeout(10_000, "Timeout membaca daftar aplikasi pengguna (10s)") {
            adb.shellExec("pm list packages -3")
        }
        val sysPkgs = runCatching {
            runWithTimeout(10_000, "Timeout membaca daftar aplikasi sistem (10s)") {
                adb.shellExec("pm list packages -s")
            }
        }.getOrDefault("")

        val apps = buildList {
            parsePmPackages(userPkgs, isSystem = false).forEach { add(it) }
            parsePmPackages(sysPkgs, isSystem = true).forEach { add(it) }
        }
        if (apps.isEmpty()) {
            throw IOException("Daftar aplikasi kosong atau koneksi ADB terputus. Coba sambungkan ulang.")
        }
        apps.sortedWith(compareBy<RemoteAppInfo> { it.isSystem }.thenBy { it.name.lowercase() })
    }

    private fun parsePmPackages(output: String, isSystem: Boolean): List<RemoteAppInfo> {
        return output.lines()
            .mapNotNull { line ->
                val trimmed = line.trim()
                if (!trimmed.startsWith("package:")) return@mapNotNull null
                val pkg = trimmed.removePrefix("package:").trim()
                if (pkg.isBlank()) return@mapNotNull null
                val label = pkg.substringAfterLast('.')
                    .replace(Regex("[_\\-]+"), " ")
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                    .ifBlank { pkg }
                RemoteAppInfo(name = label, packageName = pkg, isSystem = isSystem)
            }
    }

    /**
     * Pushes a file to `/sdcard/Download/<safeName>` (and notifies media scanner),
     * or installs an `.apk` directly via `pm install -r`.
     */
    fun sendFileOrInstallApk(
        input: InputStream,
        rawFileName: String,
        totalBytes: Long,
        onProgress: (String) -> Unit
    ): Result<String> = runCatching {
        if (!adb.isConnected) throw IOException("Belum terhubung ke ADB target.")
        val safeName = rawFileName
            .replace(Regex("[^a-zA-Z0-9._\\- ]"), "_")
            .trim()
            .ifEmpty { "file_${System.currentTimeMillis()}" }
        val isApk = safeName.endsWith(".apk", ignoreCase = true)
        val remotePath = if (isApk) {
            "/data/local/tmp/$safeName"
        } else {
            "/sdcard/Download/$safeName"
        }

        onProgress("Mengirim $safeName...")
        adb.pushStream(input, remotePath, totalBytes = totalBytes) { sent, total ->
            val pct = if (total > 0) ((sent * 100L) / total).toInt().coerceIn(0, 100) else 0
            onProgress("Mengirim $safeName... $pct%")
        }

        if (isApk) {
            onProgress("Memasang APK di HP target...")
            val quoted = "'${remotePath.replace("'", "'\\''")}'"
            val installOut = runWithTimeout(90_000, "Timeout memasang APK (90s)") {
                adb.shellExec("pm install -r $quoted; rc=\$?; rm -f $quoted; echo RC=\$rc")
            }
            if (installOut.contains("Success", ignoreCase = true)) {
                "APK berhasil dipasang: $safeName"
            } else {
                throw IOException("Gagal memasang APK: ${installOut.take(240)}")
            }
        } else {
            sendControl(ScrcpyProtocol.encodeScanFile(remotePath))
            "File tersimpan di Download: $safeName"
        }
    }

    private fun parseAppList(output: String): List<RemoteAppInfo> {
        val result = mutableListOf<RemoteAppInfo>()
        var pendingName: String? = null
        var pendingSystem = false

        for (rawLine in output.lines()) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()
            if (trimmed.startsWith("* ") || trimmed.startsWith("- ")) {
                val isSystem = trimmed.startsWith("* ")
                val body = trimmed.substring(2).trim()
                val match = Regex("^(.+?)\\s{2,}([a-zA-Z0-9._]+)$").find(body)
                if (match != null) {
                    result.add(
                        RemoteAppInfo(
                            name = match.groupValues[1].trim(),
                            packageName = match.groupValues[2].trim(),
                            isSystem = isSystem
                        )
                    )
                    pendingName = null
                } else {
                    pendingName = body
                    pendingSystem = isSystem
                }
            } else if (pendingName != null && Regex("^[a-zA-Z0-9._]+\\.[a-zA-Z0-9._]+$").matches(trimmed)) {
                result.add(
                    RemoteAppInfo(
                        name = pendingName,
                        packageName = trimmed,
                        isSystem = pendingSystem
                    )
                )
                pendingName = null
            }
        }
        return result.sortedWith(compareBy<RemoteAppInfo> { it.isSystem }.thenBy { it.name.lowercase() })
    }

    private fun sendControl(packet: ByteArray) {
        if (!running.get()) return
        try {
            controlExecutor.execute {
                try {
                    val out = controlOut ?: return@execute
                    out.write(packet)
                    out.flush()
                } catch (e: Exception) {
                    Log.w(TAG, "Control send error: ${e.message}")
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun hasDecoderFor(mimeType: String): Boolean {
        return try {
            val list = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            list.codecInfos.any { !it.isEncoder && it.supportedTypes.any { t -> t.equals(mimeType, ignoreCase = true) } }
        } catch (_: Exception) {
            true
        }
    }

    private fun runSession() {
        var notifiedError = false
        try {
            val hintMsg = if (port == 5555) " (cek popup Allow USB debugging di HP target)" else ""
            listener.onStatus("1/6 Menghubungkan ADB ke $host:$port$hintMsg...")
            val connected = try {
                runWithTimeout(30_000, "Timeout saat handshake ADB ke $host:$port (30s).$hintMsg") {
                    adb.connectFresh(host, port)
                }
            } catch (e: AdbPairingRequiredException) {
                throw IOException("Perangkat belum di-pair. Buka + → Pairing Wireless Debugging dengan kode 6 digit terlebih dahulu.", e)
            }
            if (!connected && !adb.isConnected) {
                throw IOException("Gagal terhubung ke ADB $host:$port. Pastikan Wireless Debugging aktif dan sudah di-pair.")
            }

            if (!running.get()) return
            ensureServerPushed()

            var useVirtualDisplay = settings.virtualDisplay
            if (useVirtualDisplay) {
                val targetSdk = try {
                    runWithTimeout(6_000, "Timeout cek versi Android target") {
                        adb.shellExec("getprop ro.build.version.sdk").lines().lastOrNull()?.trim()?.toIntOrNull() ?: 0
                    }
                } catch (_: Exception) {
                    0
                }
                if (targetSdk in 1..32) {
                    // Android <= 12 (API <= 32) lacks ALWAYS_UNLOCKED/TRUSTED flags in scrcpy NewDisplayCapture,
                    // leaving the virtual display stuck on a locked screen. Fall back cleanly to Main Display!
                    useVirtualDisplay = false
                    listener.onVirtualDisplayWarning(
                        "HP target Android API $targetSdk belum mendukung Virtual Display interaktif (minimal Android 13). Dialihkan otomatis ke Layar Utama."
                    )
                }
            }

            if (!running.get()) return
            val desiredCodec = if (
                settings.videoCodec == StreamSettings.CODEC_H265 &&
                hasDecoderFor(MediaFormat.MIMETYPE_VIDEO_HEVC)
            ) {
                StreamSettings.CODEC_H265
            } else {
                StreamSettings.CODEC_H264
            }

            val scid = SecureRandom().nextInt(Int.MAX_VALUE) and 0x7FFF_FFFF
            val socketName = String.format("scrcpy_%08x", scid)
            val cmd = ScrcpyProtocol.buildServerCommand(
                scid = scid,
                maxSize = settings.maxSize,
                bitRate = settings.bitRate,
                maxFps = settings.maxFps,
                videoCodec = desiredCodec,
                audio = settings.audioEnabled,
                clipboardAutosync = settings.clipboardAutosync,
                keepActive = settings.autoScreenOff,
                powerOffOnClose = settings.powerOffOnClose,
                virtualDisplay = useVirtualDisplay
            )

            listener.onStatus("4/6 Menjalankan scrcpy-server v${ScrcpyProtocol.SERVER_VERSION}...")
            val sh = runWithTimeout(10_000, "Timeout saat membuka shell ADB (10s)") {
                adb.openStream("shell:$cmd")
            }
            shellStream = sh
            startShellDrainThread(sh)

            // DesktopConnection.open order: video -> audio (if enabled) -> control
            listener.onStatus("5/6 Membuka stream video...")
            val vStream = connectVideoSocketWithRetry(socketName)
            videoStream = vStream

            val vIn = DataInputStream(BufferedInputStream(vStream.openInputStream(), 65536))
            val dummy = vIn.read()
            if (dummy < 0) {
                throw IOException(serverExitMessage ?: "Server menutup koneksi video sebelum mengirim data.")
            }

            var aStream: AdbStream? = null
            if (settings.audioEnabled) {
                listener.onStatus("5/6 Membuka stream audio...")
                aStream = runWithTimeout(8_000, "Timeout saat membuka stream audio (8s)") {
                    adb.openLocalAbstract(socketName)
                }
                audioStream = aStream
            }

            listener.onStatus("6/6 Membuka kanal kontrol...")
            val cStream = runWithTimeout(8_000, "Timeout saat membuka kanal kontrol (8s)") {
                adb.openLocalAbstract(socketName)
            }
            controlStream = cStream
            controlOut = cStream.openOutputStream()
            startControlReaderThread(cStream)

            // Read 64-byte device name from FIRST socket (video)
            val nameBuf = ByteArray(ScrcpyProtocol.DEVICE_NAME_LENGTH)
            vIn.readFully(nameBuf)
            val zeroIdx = nameBuf.indexOf(0)
            val deviceName = if (zeroIdx >= 0) {
                String(nameBuf, 0, zeroIdx, Charsets.UTF_8)
            } else {
                String(nameBuf, Charsets.UTF_8)
            }.trim().ifEmpty { host }
            listener.onDeviceMeta(deviceName)

            // Read 4-byte video codec ID
            val codecId = vIn.readInt()
            if (codecId == ScrcpyProtocol.CODEC_ID_CONFIG_ERROR || codecId == ScrcpyProtocol.CODEC_ID_DISABLED) {
                throw IOException(serverExitMessage ?: "scrcpy-server gagal mengonfigurasi encoder video ($desiredCodec).")
            }
            when (codecId) {
                ScrcpyProtocol.CODEC_ID_H264 -> {
                    videoMimeType = MediaFormat.MIMETYPE_VIDEO_AVC
                    activeCodecLabel = "H.264"
                }
                ScrcpyProtocol.CODEC_ID_H265 -> {
                    videoMimeType = MediaFormat.MIMETYPE_VIDEO_HEVC
                    activeCodecLabel = "H.265"
                }
                else -> throw IOException("Codec video tidak didukung: 0x${codecId.toString(16)}")
            }

            if (aStream != null) {
                startAudioThread(aStream)
            } else {
                listener.onAudioState(false)
            }

            listener.onStreaming()
            if (settings.autoScreenOff && !useVirtualDisplay) {
                setDisplayPower(false)
            }
            readVideoLoop(vIn)
        } catch (e: Exception) {
            if (running.get()) {
                notifiedError = true
                val detail = formatError(e, host, port)
                val extra = serverExitMessage?.takeIf { it.isNotBlank() && !detail.contains(it) }
                val finalMsg = if (extra != null) "$detail\n($extra)" else detail
                Log.e(TAG, "Session error: $finalMsg", e)
                listener.onError(finalMsg)
            }
        } finally {
            stop()
            if (!notifiedError) {
                listener.onClosed()
            }
        }
    }

    private fun startAudioThread(stream: AdbStream) {
        audioThread = Thread({
            var audioCodec: MediaCodec? = null
            var audioTrack: AudioTrack? = null
            try {
                val aIn = DataInputStream(BufferedInputStream(stream.openInputStream(), 16384))
                val codecId = aIn.readInt()
                if (codecId == ScrcpyProtocol.CODEC_ID_DISABLED) {
                    listener.onAudioState(false, "Audio tidak didukung oleh perangkat/Android target")
                    return@Thread
                }
                if (codecId == ScrcpyProtocol.CODEC_ID_CONFIG_ERROR || codecId != ScrcpyProtocol.CODEC_ID_AAC) {
                    listener.onAudioState(false, "Codec audio tidak didukung: 0x${codecId.toString(16)}")
                    return@Thread
                }

                val sampleRate = 48_000
                val channelCount = 2
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                audioTrack = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                audioTrack.play()

                val header = ByteArray(12)
                val headerBb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
                var packetBuf = ByteArray(16384)
                val bufferInfo = MediaCodec.BufferInfo()
                var pcmScratch = ByteArray(8192)

                audioActive = true
                listener.onAudioState(true)

                while (running.get()) {
                    aIn.readFully(header)
                    if ((header[0].toInt() and 0x80) != 0) {
                        continue // session meta
                    }
                    val ptsAndFlags = headerBb.getLong(0)
                    val packetSize = headerBb.getInt(8)
                    if (packetSize <= 0 || packetSize > 1024 * 1024) break
                    if (packetBuf.size < packetSize) packetBuf = ByteArray(packetSize)
                    aIn.readFully(packetBuf, 0, packetSize)

                    val isConfig = (ptsAndFlags and ScrcpyProtocol.PACKET_FLAG_CONFIG) != 0L
                    val ptsUs = if (isConfig) 0L else (ptsAndFlags and ScrcpyProtocol.PACKET_PTS_MASK)

                    if (isConfig) {
                        audioCodec?.run {
                            runCatching { stop() }
                            runCatching { release() }
                        }
                        val fmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount)
                        fmt.setByteBuffer("csd-0", ByteBuffer.wrap(packetBuf.copyOf(packetSize)))
                        audioCodec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).also {
                            it.configure(fmt, null, null, 0)
                            it.start()
                        }
                        continue
                    }

                    val dec = audioCodec ?: continue
                    val inIdx = dec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        dec.getInputBuffer(inIdx)?.let { buf ->
                            buf.clear()
                            buf.put(packetBuf, 0, packetSize)
                            dec.queueInputBuffer(inIdx, 0, packetSize, ptsUs, 0)
                        }
                    }

                    while (running.get()) {
                        val outIdx = dec.dequeueOutputBuffer(bufferInfo, 0)
                        if (outIdx < 0) break
                        val outBuf = dec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0 && !audioMuted) {
                            if (pcmScratch.size < bufferInfo.size) pcmScratch = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(pcmScratch, 0, bufferInfo.size)
                            audioTrack.write(pcmScratch, 0, bufferInfo.size)
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                    }
                }
            } catch (e: Exception) {
                if (running.get()) {
                    Log.w(TAG, "Audio stream ended: ${e.message}")
                }
            } finally {
                audioActive = false
                listener.onAudioState(false)
                audioCodec?.run {
                    runCatching { stop() }
                    runCatching { release() }
                }
                audioTrack?.run {
                    runCatching { stop() }
                    runCatching { release() }
                }
            }
        }, "ScrcpyAudio").apply { start() }
    }

    private fun ensureServerPushed() {
        val localSize = context.assets.open("scrcpy-server.jar").use { inp ->
            val buf = ByteArray(8192)
            var total = 0L
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                total += n
            }
            total
        }

        listener.onStatus("2/6 ADB terhubung! Memeriksa server di target...")
        val remoteSize = try {
            runWithTimeout(6_000, "Timeout cek stat server") {
                val out = adb.shellExec("stat -c%s ${ScrcpyProtocol.REMOTE_SERVER_PATH} 2>/dev/null || echo 0")
                out.lines().lastOrNull()?.trim()?.toLongOrNull() ?: 0L
            }
        } catch (e: Exception) {
            Log.w(TAG, "stat server skipped: ${e.message}")
            0L
        }

        if (remoteSize == localSize) {
            Log.i(TAG, "scrcpy-server.jar sudah ada di target ($localSize bytes), skip upload.")
            return
        }

        listener.onStatus("3/6 Mengirim scrcpy-server (${localSize / 1024} KB)...")
        runWithTimeout(30_000, "Timeout saat mengirim scrcpy-server ke HP target (30s)") {
            context.assets.open("scrcpy-server.jar").use { inp ->
                adb.pushStream(inp, ScrcpyProtocol.REMOTE_SERVER_PATH, totalBytes = localSize) { sent, total ->
                    val pct = ((sent * 100L) / total).toInt().coerceIn(0, 100)
                    listener.onStatus("3/6 Mengirim scrcpy-server... $pct%")
                }
            }
        }
    }

    private fun <T> runWithTimeout(timeoutMs: Long, timeoutMessage: String, block: () -> T): T {
        val exec = Executors.newSingleThreadExecutor()
        val future = exec.submit<T> { block() }
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: java.util.concurrent.TimeoutException) {
            future.cancel(true)
            throw IOException(timeoutMessage)
        } catch (e: java.util.concurrent.ExecutionException) {
            val cause = e.cause
            if (cause is Exception) throw cause
            throw IOException(cause?.message ?: timeoutMessage, cause)
        } finally {
            exec.shutdownNow()
        }
    }

    private fun startControlReaderThread(stream: AdbStream) {
        Thread({
            try {
                val inp = DataInputStream(BufferedInputStream(stream.openInputStream()))
                while (running.get()) {
                    val type = inp.readUnsignedByte()
                    when (type) {
                        ScrcpyProtocol.DEVICE_MSG_CLIPBOARD -> {
                            val len = inp.readInt()
                            if (len < 0 || len > 1 shl 20) break
                            val bytes = ByteArray(len)
                            if (len > 0) inp.readFully(bytes)
                            listener.onClipboardReceived(String(bytes, Charsets.UTF_8))
                        }
                        ScrcpyProtocol.DEVICE_MSG_ACK_CLIPBOARD -> {
                            inp.readLong()
                        }
                        ScrcpyProtocol.DEVICE_MSG_UHID_OUTPUT -> {
                            inp.readUnsignedShort()
                            val len = inp.readUnsignedShort()
                            if (len > 0) inp.skipBytes(len)
                        }
                        else -> break
                    }
                }
            } catch (_: Exception) {
            }
        }, "ScrcpyControlReader").start()
    }

    private fun startShellDrainThread(stream: AdbStream) {
        Thread({
            try {
                val inp = stream.openInputStream()
                val out = ByteArrayOutputStream()
                val buf = ByteArray(1024)
                while (running.get()) {
                    val n = inp.read(buf)
                    if (n <= 0) break
                    val chunk = String(buf, 0, n, Charsets.UTF_8)
                    Log.d(TAG, "[server] $chunk")
                    if (out.size() < 2048) {
                        out.write(buf, 0, n)
                    }
                    if (chunk.contains("ERROR") || chunk.contains("Exception")) {
                        serverExitMessage = out.toString(Charsets.UTF_8.name()).trim().takeLast(300)
                    }
                }
                val all = out.toString(Charsets.UTF_8.name()).trim()
                if (all.isNotEmpty() && serverExitMessage == null) {
                    serverExitMessage = all.takeLast(300)
                }
            } catch (_: Exception) {
            }
        }, "ScrcpyShellDrain").start()
    }

    private fun connectVideoSocketWithRetry(socketName: String): AdbStream {
        var lastError: Exception? = null
        repeat(40) { attempt ->
            if (!running.get()) throw IOException("Dibatalkan")
            try {
                return adb.openLocalAbstract(socketName)
            } catch (e: Exception) {
                lastError = e
                if (attempt > 4 && !serverExitMessage.isNullOrBlank()) {
                    throw IOException("scrcpy-server gagal berjalan: $serverExitMessage", e)
                }
                Thread.sleep(150)
            }
        }
        throw IOException(
            "Timeout menunggu scrcpy-server ($socketName): ${serverExitMessage ?: lastError?.message}",
            lastError
        )
    }

    private fun readVideoLoop(vIn: DataInputStream) {
        val header = ByteArray(12)
        val headerBb = ByteBuffer.wrap(header).order(ByteOrder.BIG_ENDIAN)
        var packetBuf = ByteArray(128 * 1024)
        val bufferInfo = MediaCodec.BufferInfo()

        var statsStartMs = System.currentTimeMillis()
        var frameCount = 0
        var byteCount = 0L

        while (running.get()) {
            vIn.readFully(header)

            if ((header[0].toInt() and 0x80) != 0) {
                val width = headerBb.getInt(4)
                val height = headerBb.getInt(8)
                if (width > 0 && height > 0) {
                    val sizeChanged = width != videoWidth || height != videoHeight
                    videoWidth = width
                    videoHeight = height
                    listener.onVideoSize(width, height)
                    if (sizeChanged) {
                        synchronized(decoderLock) {
                            releaseDecoderLocked()
                        }
                    }
                }
                continue
            }

            val ptsAndFlags = headerBb.getLong(0)
            val packetSize = headerBb.getInt(8)
            if (packetSize == 0) {
                continue
            }
            if (packetSize < 0 || packetSize > 16 * 1024 * 1024) {
                throw IOException("Ukuran paket video tidak valid: $packetSize")
            }

            if (packetBuf.size < packetSize) {
                packetBuf = ByteArray(packetSize)
            }
            vIn.readFully(packetBuf, 0, packetSize)
            byteCount += packetSize

            val isConfig = (ptsAndFlags and ScrcpyProtocol.PACKET_FLAG_CONFIG) != 0L
            val isKeyFrame = (ptsAndFlags and ScrcpyProtocol.PACKET_FLAG_KEY_FRAME) != 0L
            val ptsUs = if (isConfig) 0L else (ptsAndFlags and ScrcpyProtocol.PACKET_PTS_MASK)

            if (isConfig) {
                val copy = packetBuf.copyOf(packetSize)
                synchronized(decoderLock) {
                    lastConfigPacket = copy
                    if (currentSurface != null && videoWidth > 0 && videoHeight > 0) {
                        initOrResetDecoderLocked(videoWidth, videoHeight, copy)
                        waitingForKeyFrame = false
                    }
                }
            } else {
                frameCount++
                synchronized(decoderLock) {
                    if (currentSurface == null) return@synchronized
                    if (codec == null && videoWidth > 0 && videoHeight > 0) {
                        initOrResetDecoderLocked(videoWidth, videoHeight, lastConfigPacket)
                    }
                    if (waitingForKeyFrame) {
                        if (!isKeyFrame) return@synchronized
                        waitingForKeyFrame = false
                    }
                    val flags = if (isKeyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                    queuePacketLocked(packetBuf, packetSize, ptsUs, flags, bufferInfo)
                }

                val now = System.currentTimeMillis()
                val elapsed = now - statsStartMs
                if (elapsed >= 1000L) {
                    val fps = ((frameCount * 1000L) / elapsed).toInt()
                    val kbps = ((byteCount * 8L) / elapsed).toInt()
                    listener.onStats(
                        StreamStats(
                            fps = fps,
                            kbps = kbps,
                            width = videoWidth,
                            height = videoHeight,
                            codecLabel = activeCodecLabel
                        )
                    )
                    statsStartMs = now
                    frameCount = 0
                    byteCount = 0L
                }
            }
        }
    }

    private fun initOrResetDecoderLocked(width: Int, height: Int, configPacket: ByteArray?) {
        val surface = currentSurface ?: return
        releaseDecoderLocked()
        try {
            val format = MediaFormat.createVideoFormat(videoMimeType, width, height)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
            }
            format.setInteger(MediaFormat.KEY_PRIORITY, 0)
            if (configPacket != null && configPacket.isNotEmpty()) {
                format.setByteBuffer("csd-0", ByteBuffer.wrap(configPacket))
            }
            val dec = MediaCodec.createDecoderByType(videoMimeType)
            dec.configure(format, surface, null, 0)
            dec.start()
            codec = dec
            Log.i(TAG, "MediaCodec started ($activeCodecLabel ${width}x${height})")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init MediaCodec: ${e.message}", e)
            codec = null
        }
    }

    private fun queuePacketLocked(
        data: ByteArray,
        size: Int,
        ptsUs: Long,
        flags: Int,
        bufferInfo: MediaCodec.BufferInfo
    ) {
        val dec = codec ?: return
        try {
            drainOutputLocked(dec, bufferInfo)
            val inIdx = dec.dequeueInputBuffer(10_000)
            if (inIdx >= 0) {
                val buf = dec.getInputBuffer(inIdx)
                if (buf != null) {
                    buf.clear()
                    buf.put(data, 0, size)
                    dec.queueInputBuffer(inIdx, 0, size, ptsUs, flags)
                }
            }
            drainOutputLocked(dec, bufferInfo)
        } catch (e: Exception) {
            Log.w(TAG, "MediaCodec frame error: ${e.message}")
        }
    }

    private fun drainOutputLocked(dec: MediaCodec, bufferInfo: MediaCodec.BufferInfo) {
        while (true) {
            val outIdx = dec.dequeueOutputBuffer(bufferInfo, 0)
            if (outIdx >= 0) {
                dec.releaseOutputBuffer(outIdx, true)
            } else {
                break
            }
        }
    }

    private fun releaseDecoderLocked() {
        val dec = codec ?: return
        codec = null
        try {
            dec.stop()
        } catch (_: Exception) {
        }
        try {
            dec.release()
        } catch (_: Exception) {
        }
    }

    private fun formatError(e: Throwable, host: String, port: Int): String {
        val chain = generateSequence(e) { it.cause }.take(5).toList()
        val deepestMsg = chain.asReversed()
            .firstNotNullOfOrNull { t -> t.message?.takeIf { it.isNotBlank() }?.let { "${t.javaClass.simpleName}: $it" } }
            ?: chain.last().javaClass.simpleName

        val hint = when {
            deepestMsg.contains("ECONNREFUSED", ignoreCase = true) ||
                deepestMsg.contains("Connection refused", ignoreCase = true) ->
                "\n\nTips: Port $port menolak koneksi di $host.\nPastikan memakai Port utama Wireless Debugging (berbeda dari Port Pairing dan biasanya bukan 5555), dan Wireless Debugging masih ON."
            deepestMsg.contains("ETIMEDOUT", ignoreCase = true) ||
                deepestMsg.contains("timed out", ignoreCase = true) ->
                "\n\nTips: Koneksi ke $host:$port timeout. Cek IP (Wi-Fi lokal / Tailscale) dan pastikan tidak terblokir isolasi AP."
            deepestMsg.contains("EHOSTUNREACH", ignoreCase = true) ||
                deepestMsg.contains("ENETUNREACH", ignoreCase = true) ->
                "\n\nTips: Alamat $host tidak terjangkau dari jaringan ini. Pastikan satu Wi-Fi atau Tailscale aktif di kedua HP."
            else -> ""
        }
        return "$deepestMsg$hint"
    }

    companion object {
        private const val TAG = "ScrcpyClient"
    }
}
