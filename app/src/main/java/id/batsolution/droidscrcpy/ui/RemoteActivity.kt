package id.batsolution.droidscrcpy.ui

import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Rational
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.automirrored.outlined.VolumeDown
import androidx.compose.material.icons.automirrored.outlined.VolumeMute
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.KeyboardHide
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import id.batsolution.droidscrcpy.data.DeviceStore
import id.batsolution.droidscrcpy.data.StreamSettings
import id.batsolution.droidscrcpy.scrcpy.RemoteAppInfo
import id.batsolution.droidscrcpy.scrcpy.ScrcpyClient
import id.batsolution.droidscrcpy.scrcpy.StreamStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

class RemoteActivity : ComponentActivity(), ScrcpyClient.Listener {

    private lateinit var client: ScrcpyClient
    private lateinit var deviceStore: DeviceStore
    private lateinit var clipboardManager: ClipboardManager
    private lateinit var settings: StreamSettings

    private var surfaceViewRef: SurfaceView? = null
    private var statusText by mutableStateOf("Menyiapkan koneksi...")
    private var deviceTitle by mutableStateOf("")
    private var errorMessage by mutableStateOf<String?>(null)
    private var vdWarning by mutableStateOf<String?>(null)
    private var isStreaming by mutableStateOf(false)
    private var targetScreenOff by mutableStateOf(false)
    private var audioActive by mutableStateOf(false)
    private var audioMuted by mutableStateOf(false)
    private var showStats by mutableStateOf(true)
    private var stats by mutableStateOf(StreamStats())
    private var inPipMode by mutableStateOf(false)
    private var transferStatus by mutableStateOf<String?>(null)
    private var cachedApps by mutableStateOf<List<RemoteAppInfo>?>(null)
    private var appsLoading by mutableStateOf(false)
    private var appsError by mutableStateOf<String?>(null)
    private var videoWidth by mutableIntStateOf(9)
    private var videoHeight by mutableIntStateOf(16)
    private var hasVideoSize by mutableStateOf(false)

    @Volatile
    private var lastSyncedClipboard: String? = null
    private var host: String = ""
    private var port: Int = 5555

    private val clipChangedListener = ClipboardManager.OnPrimaryClipChangedListener {
        if (!settings.clipboardAutosync || !isStreaming) return@OnPrimaryClipChangedListener
        val text = readLocalClipboard() ?: return@OnPrimaryClipChangedListener
        if (text.isEmpty() || text == lastSyncedClipboard) return@OnPrimaryClipChangedListener
        lastSyncedClipboard = text
        client.sendClipboard(text, paste = false)
    }

    private val filePickerLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            handleFileSelected(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        hideSystemBars()

        host = intent.getStringExtra(EXTRA_HOST).orEmpty()
        port = intent.getIntExtra(EXTRA_PORT, 5555)
        deviceTitle = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "$host:$port" }

        settings = intent.getStringExtra(EXTRA_SETTINGS_JSON)?.let { raw ->
            runCatching { StreamSettings.fromJson(JSONObject(raw)) }.getOrNull()
        } ?: StreamSettings()

        targetScreenOff = settings.autoScreenOff && !settings.virtualDisplay
        showStats = settings.showStats

        deviceStore = DeviceStore(this)
        clipboardManager = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboardManager.addPrimaryClipChangedListener(clipChangedListener)

        client = createAndBindClient()

        setContent {
            DroidScrcpyTheme {
                RemoteScreen(
                    title = deviceTitle,
                    status = statusText,
                    error = errorMessage,
                    vdWarning = vdWarning,
                    isVirtualDisplay = settings.virtualDisplay,
                    streaming = isStreaming,
                    targetScreenOff = targetScreenOff,
                    audioAvailable = audioActive,
                    audioMuted = audioMuted,
                    showStats = showStats && !inPipMode,
                    stats = stats,
                    inPipMode = inPipMode,
                    transferStatus = transferStatus,
                    apps = cachedApps,
                    appsLoading = appsLoading,
                    appsError = appsError,
                    videoAspectRatio = if (hasVideoSize && videoHeight > 0) {
                        videoWidth.toFloat() / videoHeight.toFloat()
                    } else {
                        9f / 16f
                    },
                    onSurfaceCreated = { view ->
                        surfaceViewRef = view
                        client.attachSurface(view.holder.surface)
                    },
                    onSurfaceDestroyed = {
                        client.detachSurface()
                        surfaceViewRef = null
                    },
                    onTouch = { w, h, ev -> handleTouchEvent(w, h, ev, client) },
                    onKeyTap = { code -> client.sendKeyTap(code) },
                    onBack = { client.sendBackOrScreenOn() },
                    onSendText = { text ->
                        if (text.all { it.code in 32..126 }) {
                            client.sendText(text)
                        } else {
                            client.sendClipboard(text, paste = true)
                        }
                    },
                    onToggleAudioMute = {
                        val next = !audioMuted
                        audioMuted = next
                        client.audioMuted = next
                    },
                    onToggleTargetScreen = {
                        val nextOff = !targetScreenOff
                        targetScreenOff = nextOff
                        client.setDisplayPower(!nextOff)
                        Toast.makeText(
                            this,
                            if (nextOff) "Layar HP target dimatikan" else "Layar HP target dinyalakan",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    onSendLocalClipboard = { paste ->
                        val text = readLocalClipboard()
                        if (text.isNullOrEmpty()) {
                            Toast.makeText(this, "Clipboard HP ini kosong", Toast.LENGTH_SHORT).show()
                        } else {
                            lastSyncedClipboard = text
                            client.sendClipboard(text, paste = paste)
                            Toast.makeText(
                                this,
                                if (paste) "Clipboard dikirim & di-paste" else "Clipboard dikirim ke target",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    onRequestRemoteClipboard = {
                        client.requestClipboard()
                        Toast.makeText(this, "Mengambil clipboard dari HP target...", Toast.LENGTH_SHORT).show()
                    },
                    onNotifications = { client.sendExpandNotifications() },
                    onRotate = { client.sendRotateDevice() },
                    onScreenshot = { captureScreenshot() },
                    onPickFile = { filePickerLauncher.launch(arrayOf("*/*")) },
                    onOpenApps = { loadRemoteAppsIfNeeded() },
                    onRefreshApps = { loadRemoteApps() },
                    onStartApp = { app ->
                        client.startApp(app.packageName)
                        Toast.makeText(this, "Membuka ${app.name}", Toast.LENGTH_SHORT).show()
                    },
                    onToggleStats = { showStats = !showStats },
                    onSwitchToMainDisplay = {
                        settings = settings.copy(virtualDisplay = false)
                        vdWarning = null
                        retrySession()
                    },
                    onDismissVdWarning = { vdWarning = null },
                    onEnterPip = { enterPip() },
                    onRetry = { retrySession() },
                    onClose = { finish() }
                )
            }
        }

        if (host.isBlank()) {
            errorMessage = "Alamat IP target kosong."
        } else {
            client.start()
        }
    }

    override fun onDestroy() {
        clipboardManager.removePrimaryClipChangedListener(clipChangedListener)
        client.stop()
        super.onDestroy()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPipMode = isInPictureInPictureMode
    }

    override fun onStatus(message: String) {
        runOnUiThread { statusText = message }
    }

    override fun onDeviceMeta(deviceName: String) {
        runOnUiThread {
            if (intent.getStringExtra(EXTRA_NAME).isNullOrBlank()) {
                deviceTitle = deviceName
            }
            deviceStore.markUsed(host, port, deviceName)
        }
    }

    override fun onVideoSize(width: Int, height: Int) {
        runOnUiThread {
            videoWidth = width
            videoHeight = height
            hasVideoSize = true
        }
    }

    override fun onStats(stats: StreamStats) {
        runOnUiThread { this.stats = stats }
    }

    override fun onAudioState(active: Boolean, message: String?) {
        runOnUiThread {
            audioActive = active
            if (!message.isNullOrBlank()) {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onVirtualDisplayWarning(message: String) {
        runOnUiThread { vdWarning = message }
    }

    override fun onStreaming() {
        runOnUiThread {
            isStreaming = true
            errorMessage = null
        }
    }

    override fun onClipboardReceived(text: String) {
        runOnUiThread {
            if (text.isEmpty()) {
                if (!settings.clipboardAutosync) {
                    Toast.makeText(this, "Clipboard HP target kosong", Toast.LENGTH_SHORT).show()
                }
            } else {
                lastSyncedClipboard = text
                clipboardManager.setPrimaryClip(ClipData.newPlainText("DroidScrcpy", text))
                if (!settings.clipboardAutosync) {
                    val preview = if (text.length > 40) text.take(40) + "…" else text
                    Toast.makeText(this, "Disalin dari target: $preview", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onError(message: String) {
        runOnUiThread {
            errorMessage = message
            isStreaming = false
            audioActive = false
        }
    }

    override fun onClosed() {
        runOnUiThread {
            if (!isFinishing && errorMessage == null) {
                finish()
            }
        }
    }

    private fun createAndBindClient(): ScrcpyClient {
        return ScrcpyClient(this, host, port, settings, this).also { c ->
            surfaceViewRef?.holder?.surface?.let { s ->
                if (s.isValid) c.attachSurface(s)
            }
        }
    }

    private fun retrySession() {
        errorMessage = null
        isStreaming = false
        audioActive = false
        statusText = "Menghubungkan ulang..."
        targetScreenOff = settings.autoScreenOff && !settings.virtualDisplay
        cachedApps = null
        client.stop()
        client = createAndBindClient()
        client.start()
    }

    private fun enterPip() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "PiP butuh Android 8+", Toast.LENGTH_SHORT).show()
            return
        }
        val aspect = if (hasVideoSize && videoWidth > 0 && videoHeight > 0) {
            val ratio = (videoWidth.toFloat() / videoHeight.toFloat()).coerceIn(0.42f, 2.38f)
            Rational((ratio * 1000).roundToInt(), 1000)
        } else {
            Rational(9, 16)
        }
        runCatching {
            enterPictureInPictureMode(
                PictureInPictureParams.Builder().setAspectRatio(aspect).build()
            )
        }.onFailure {
            Toast.makeText(this, "PiP tidak tersedia: ${it.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun captureScreenshot() {
        val view = surfaceViewRef ?: return
        if (view.width <= 0 || view.height <= 0 || !isStreaming) {
            Toast.makeText(this, "Stream belum aktif", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(this, "Screenshot butuh Android 8+", Toast.LENGTH_SHORT).show()
            return
        }
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(view, bitmap, { copyResult ->
            if (copyResult != PixelCopy.SUCCESS) {
                Toast.makeText(this, "Gagal mengambil screenshot ($copyResult)", Toast.LENGTH_SHORT).show()
                return@request
            }
            lifecycleScope.launch(Dispatchers.IO) {
                val savedOk = saveBitmapToGallery(bitmap)
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@RemoteActivity,
                        if (savedOk) "Tersimpan di Pictures/DroidScrcpy" else "Gagal menyimpan screenshot",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }, Handler(Looper.getMainLooper()))
    }

    private fun saveBitmapToGallery(bitmap: Bitmap): Boolean {
        val fileName = "DroidScrcpy_${System.currentTimeMillis()}.png"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DroidScrcpy")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return false
                contentResolver.openOutputStream(uri)?.use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                true
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    "DroidScrcpy"
                ).apply { mkdirs() }
                FileOutputStream(File(dir, fileName)).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun handleFileSelected(uri: Uri) {
        val (displayName, fileSize) = queryUriMeta(uri)
        lifecycleScope.launch(Dispatchers.IO) {
            val res = runCatching {
                contentResolver.openInputStream(uri)?.use { input ->
                    client.sendFileOrInstallApk(input, displayName, fileSize) { progress ->
                        runOnUiThread { transferStatus = progress }
                    }.getOrThrow()
                } ?: throw IllegalStateException("Tidak bisa membaca file yang dipilih")
            }
            withContext(Dispatchers.Main) {
                transferStatus = null
                res.onSuccess { msg ->
                    Toast.makeText(this@RemoteActivity, msg, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(this@RemoteActivity, err.message ?: "Gagal mengirim file", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun queryUriMeta(uri: Uri): Pair<String, Long> {
        var name = "file_${System.currentTimeMillis()}"
        var size = 0L
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                }
            }
        return name to size
    }

    private fun loadRemoteAppsIfNeeded() {
        if (cachedApps == null && !appsLoading) {
            loadRemoteApps()
        }
    }

    private fun loadRemoteApps() {
        appsLoading = true
        appsError = null
        lifecycleScope.launch(Dispatchers.IO) {
            val res = client.listInstalledApps()
            withContext(Dispatchers.Main) {
                appsLoading = false
                res.onSuccess { cachedApps = it }
                    .onFailure { appsError = it.message ?: "Gagal memuat aplikasi" }
            }
        }
    }

    private fun readLocalClipboard(): String? {
        val clip = clipboardManager.primaryClip ?: return null
        if (clip.itemCount <= 0) return null
        return clip.getItemAt(0).coerceToText(this)?.toString()
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    companion object {
        const val EXTRA_HOST = "extra_host"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_NAME = "extra_name"
        const val EXTRA_SETTINGS_JSON = "extra_settings_json"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("ClickableViewAccessibility")
@Composable
private fun RemoteScreen(
    title: String,
    status: String,
    error: String?,
    vdWarning: String?,
    isVirtualDisplay: Boolean,
    streaming: Boolean,
    targetScreenOff: Boolean,
    audioAvailable: Boolean,
    audioMuted: Boolean,
    showStats: Boolean,
    stats: StreamStats,
    inPipMode: Boolean,
    transferStatus: String?,
    apps: List<RemoteAppInfo>?,
    appsLoading: Boolean,
    appsError: String?,
    videoAspectRatio: Float,
    onSurfaceCreated: (SurfaceView) -> Unit,
    onSurfaceDestroyed: () -> Unit,
    onTouch: (viewW: Int, viewH: Int, event: MotionEvent) -> Unit,
    onKeyTap: (Int) -> Unit,
    onBack: () -> Unit,
    onSendText: (String) -> Unit,
    onToggleAudioMute: () -> Unit,
    onToggleTargetScreen: () -> Unit,
    onSendLocalClipboard: (paste: Boolean) -> Unit,
    onRequestRemoteClipboard: () -> Unit,
    onNotifications: () -> Unit,
    onRotate: () -> Unit,
    onScreenshot: () -> Unit,
    onPickFile: () -> Unit,
    onOpenApps: () -> Unit,
    onRefreshApps: () -> Unit,
    onStartApp: (RemoteAppInfo) -> Unit,
    onToggleStats: () -> Unit,
    onSwitchToMainDisplay: () -> Unit,
    onDismissVdWarning: () -> Unit,
    onEnterPip: () -> Unit,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var showKeyboardBar by remember { mutableStateOf(false) }
    var dockCollapsed by remember { mutableStateOf(false) }
    var showToolsDrawer by remember { mutableStateOf(false) }
    var showAppsSheet by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .imePadding()
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (inPipMode) Modifier else Modifier.statusBarsPadding().navigationBarsPadding()),
            contentAlignment = Alignment.Center
        ) {
            // Mirrored display — full available height, the bright spot of this screen
            AndroidView(
                modifier = Modifier
                    .aspectRatio(videoAspectRatio.coerceIn(0.3f, 3.0f)),
                factory = { ctx ->
                    SurfaceView(ctx).apply {
                        holder.addCallback(object : SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: SurfaceHolder) {
                                onSurfaceCreated(this@apply)
                            }

                            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}

                            override fun surfaceDestroyed(holder: SurfaceHolder) {
                                onSurfaceDestroyed()
                            }
                        })
                        setOnTouchListener { v, event ->
                            if (showToolsDrawer) showToolsDrawer = false
                            onTouch(v.width, v.height, event)
                            true
                        }
                    }
                }
            )

            // Top-left safe-inset live stats badge
            if (streaming && showStats && stats.width > 0) {
                Surface(
                    color = BgDark.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 12.dp, top = 12.dp)
                        .clickable(onClick = onToggleStats)
                ) {
                    val bw = if (stats.kbps >= 1000) {
                        String.format("%.1f Mbps", stats.kbps / 1000f)
                    } else {
                        "${stats.kbps} kbps"
                    }
                    Text(
                        text = "${stats.fps} fps  $bw  ${stats.width}×${stats.height}  ${stats.codecLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = TextPrimary.copy(alpha = 0.92f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Virtual Display warning banner (e.g. Android 12 lockscreen issue)
            if (vdWarning != null && !inPipMode && error == null) {
                Surface(
                    color = SurfaceDark.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(start = 12.dp, end = 72.dp, top = 48.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AccentAmber, modifier = Modifier.size(18.dp))
                            Text(
                                text = vdWarning,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (vdWarning.contains("Dialihkan otomatis", ignoreCase = true)) {
                                Button(
                                    onClick = onDismissVdWarning,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentBlue,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Text("Mengerti")
                                }
                            } else {
                                Button(
                                    onClick = onSwitchToMainDisplay,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AccentBlue,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.heightIn(min = 38.dp)
                                ) {
                                    Text("Pakai Layar Utama")
                                }
                                TextButton(onClick = onDismissVdWarning) {
                                    Text("Tutup", color = TextMuted)
                                }
                            }
                        }
                    }
                }
            }

            // File transfer progress badge
            if (transferStatus != null && !inPipMode) {
                Surface(
                    color = SurfaceDark.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 48.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AccentBlue)
                        Spacer(Modifier.width(8.dp))
                        Text(text = transferStatus, style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                    }
                }
            }

            // Dismiss backdrop tap area when tool drawer is open
            if (showToolsDrawer && !inPipMode) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable { showToolsDrawer = false }
                )
            }

            // Floating right-side labeled Tools Panel
            androidx.compose.animation.AnimatedVisibility(
                visible = showToolsDrawer && !dockCollapsed && !inPipMode,
                enter = fadeIn() + slideInHorizontally { it / 2 },
                exit = fadeOut() + slideOutHorizontally { it / 2 },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 68.dp)
            ) {
                ToolsPanel(
                    targetScreenOff = targetScreenOff,
                    isVirtualDisplay = isVirtualDisplay,
                    audioAvailable = audioAvailable,
                    audioMuted = audioMuted,
                    showStats = showStats,
                    onApps = {
                        showToolsDrawer = false
                        showAppsSheet = true
                        onOpenApps()
                    },
                    onPickFile = {
                        showToolsDrawer = false
                        onPickFile()
                    },
                    onScreenshot = {
                        showToolsDrawer = false
                        onScreenshot()
                    },
                    onVolumeUp = { onKeyTap(KeyEvent.KEYCODE_VOLUME_UP) },
                    onVolumeDown = { onKeyTap(KeyEvent.KEYCODE_VOLUME_DOWN) },
                    onToggleAudio = onToggleAudioMute,
                    onToggleScreenOff = onToggleTargetScreen,
                    onSwitchMainDisplay = {
                        showToolsDrawer = false
                        onSwitchToMainDisplay()
                    },
                    onNotifications = {
                        showToolsDrawer = false
                        onNotifications()
                    },
                    onRotate = onRotate,
                    onToggleStats = onToggleStats,
                    onEnterPip = {
                        showToolsDrawer = false
                        onEnterPip()
                    },
                    onPower = { onKeyTap(KeyEvent.KEYCODE_POWER) },
                    onClose = onClose
                )
            }

            // Floating slim right-side Dock (easy thumb reach, maximizes screen height)
            if (!inPipMode && error == null) {
                if (dockCollapsed) {
                    Surface(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            dockCollapsed = false
                        },
                        color = SurfaceDark.copy(alpha = 0.78f),
                        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(34.dp)
                            .height(72.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.ChevronLeft,
                                contentDescription = "Tampilkan panel kontrol",
                                tint = AccentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        color = SurfaceDark.copy(alpha = 0.86f),
                        shape = RoundedCornerShape(26.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 3.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            DockIconButton(
                                icon = Icons.AutoMirrored.Outlined.ArrowBack,
                                description = "Kembali",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onBack()
                                }
                            )
                            DockIconButton(
                                icon = Icons.Outlined.RadioButtonUnchecked,
                                description = "Beranda",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onKeyTap(KeyEvent.KEYCODE_HOME)
                                }
                            )
                            DockIconButton(
                                icon = Icons.Outlined.CropSquare,
                                description = "Aplikasi terbaru",
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onKeyTap(KeyEvent.KEYCODE_APP_SWITCH)
                                }
                            )
                            HorizontalDivider(
                                color = BorderSubtle,
                                modifier = Modifier.width(26.dp).padding(vertical = 2.dp)
                            )
                            DockIconButton(
                                icon = if (showKeyboardBar) Icons.Outlined.KeyboardHide else Icons.Outlined.Keyboard,
                                description = if (showKeyboardBar) "Tutup keyboard" else "Buka keyboard",
                                tint = if (showKeyboardBar) AccentGreen else AccentBlue,
                                active = showKeyboardBar,
                                onClick = {
                                    showToolsDrawer = false
                                    if (showKeyboardBar) {
                                        keyboardController?.hide()
                                        showKeyboardBar = false
                                    } else {
                                        showKeyboardBar = true
                                    }
                                }
                            )
                            DockIconButton(
                                icon = Icons.Outlined.GridView,
                                description = "Menu alat",
                                tint = if (showToolsDrawer) AccentBlue else TextPrimary,
                                active = showToolsDrawer,
                                onClick = { showToolsDrawer = !showToolsDrawer }
                            )
                            DockIconButton(
                                icon = Icons.Outlined.ChevronRight,
                                description = "Sembunyikan kontrol",
                                tint = TextMuted,
                                onClick = {
                                    showToolsDrawer = false
                                    if (showKeyboardBar) {
                                        keyboardController?.hide()
                                        showKeyboardBar = false
                                    }
                                    dockCollapsed = true
                                }
                            )
                        }
                    }
                }
            }

            // Connecting overlay
            if (!streaming && error == null && !inPipMode) {
                Surface(
                    color = SurfaceDark.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp)
                    ) {
                        CircularProgressIndicator(color = AccentBlue, strokeWidth = 3.dp)
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = status,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Error overlay with Retry
            if (error != null && !inPipMode) {
                Surface(
                    color = SurfaceCard,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Text(
                            text = "Koneksi gagal",
                            style = MaterialTheme.typography.titleMedium,
                            color = AccentRed
                        )
                        Spacer(Modifier.height(8.dp))
                        SelectionContainer {
                            Text(
                                text = error,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                                Text("Kembali")
                            }
                            Button(
                                onClick = onRetry,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentBlue,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Coba lagi")
                            }
                        }
                    }
                }
            }
        }

        // Compact live keyboard typing bar directly above soft keyboard when toggled
        if (!inPipMode && showKeyboardBar) {
            LiveKeyboardBar(
                onSendText = onSendText,
                onBackspace = { onKeyTap(KeyEvent.KEYCODE_DEL) },
                onEnter = { onKeyTap(KeyEvent.KEYCODE_ENTER) },
                onSendLocalClipboard = { onSendLocalClipboard(true) },
                onPullRemoteClipboard = onRequestRemoteClipboard,
                onHide = {
                    keyboardController?.hide()
                    showKeyboardBar = false
                }
            )
        }
    }

    if (showAppsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAppsSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            contentColor = TextPrimary
        ) {
            AppLauncherSheet(
                apps = apps,
                loading = appsLoading,
                error = appsError,
                onRefresh = onRefreshApps,
                onLaunch = { app ->
                    onStartApp(app)
                    showAppsSheet = false
                }
            )
        }
    }
}

@Composable
private fun DockIconButton(
    icon: ImageVector,
    description: String,
    tint: Color = TextPrimary,
    active: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        color = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.size(46.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun ToolsPanel(
    targetScreenOff: Boolean,
    isVirtualDisplay: Boolean,
    audioAvailable: Boolean,
    audioMuted: Boolean,
    showStats: Boolean,
    onApps: () -> Unit,
    onPickFile: () -> Unit,
    onScreenshot: () -> Unit,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleScreenOff: () -> Unit,
    onSwitchMainDisplay: () -> Unit,
    onNotifications: () -> Unit,
    onRotate: () -> Unit,
    onToggleStats: () -> Unit,
    onEnterPip: () -> Unit,
    onPower: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = SurfaceDark.copy(alpha = 0.96f),
        shape = RoundedCornerShape(20.dp),
        shadowElevation = 10.dp,
        modifier = Modifier.widthIn(min = 236.dp, max = 264.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Alat kontrol",
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.Outlined.Apps, "Aplikasi", Modifier.weight(1f), onClick = onApps)
                ToolTile(Icons.Outlined.UploadFile, "Kirim file", Modifier.weight(1f), onClick = onPickFile)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.Outlined.CameraAlt, "Screenshot", Modifier.weight(1f), onClick = onScreenshot)
                ToolTile(Icons.Outlined.Notifications, "Notifikasi", Modifier.weight(1f), onClick = onNotifications)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.AutoMirrored.Outlined.VolumeDown, "Volume −", Modifier.weight(1f), onClick = onVolumeDown)
                ToolTile(Icons.AutoMirrored.Outlined.VolumeUp, "Volume +", Modifier.weight(1f), onClick = onVolumeUp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(
                    icon = if (targetScreenOff) Icons.Outlined.Smartphone else Icons.Outlined.VisibilityOff,
                    label = if (targetScreenOff) "Nyalakan" else "Layar mati",
                    modifier = Modifier.weight(1f),
                    highlight = targetScreenOff,
                    onClick = onToggleScreenOff
                )
                ToolTile(Icons.Outlined.ScreenRotation, "Putar", Modifier.weight(1f), onClick = onRotate)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(Icons.Outlined.PictureInPictureAlt, "PiP", Modifier.weight(1f), onClick = onEnterPip)
                ToolTile(
                    icon = Icons.Outlined.Speed,
                    label = if (showStats) "Sembunyi FPS" else "Tampil FPS",
                    modifier = Modifier.weight(1f),
                    highlight = showStats,
                    onClick = onToggleStats
                )
            }

            if (audioAvailable) {
                ToolTile(
                    icon = if (audioMuted) Icons.AutoMirrored.Outlined.VolumeMute else Icons.AutoMirrored.Outlined.VolumeUp,
                    label = if (audioMuted) "Bunyikan audio" else "Bisukan audio",
                    modifier = Modifier.fillMaxWidth(),
                    highlight = !audioMuted,
                    onClick = onToggleAudio
                )
            }

            if (isVirtualDisplay) {
                ToolTile(
                    icon = Icons.Outlined.Smartphone,
                    label = "Pindah ke Layar Utama",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onSwitchMainDisplay
                )
            }

            HorizontalDivider(color = BorderSubtle, modifier = Modifier.padding(vertical = 2.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToolTile(
                    icon = Icons.Outlined.PowerSettingsNew,
                    label = "Power",
                    modifier = Modifier.weight(1f),
                    onClick = onPower
                )
                ToolTile(
                    icon = Icons.Outlined.Close,
                    label = "Tutup sesi",
                    modifier = Modifier.weight(1f),
                    destructive = true,
                    onClick = onClose
                )
            }
        }
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val bg = when {
        destructive -> AccentRed.copy(alpha = 0.14f)
        highlight -> MaterialTheme.colorScheme.primaryContainer
        else -> SurfaceCard
    }
    val fg = when {
        destructive -> AccentRed
        highlight -> AccentBlue
        else -> TextPrimary
    }
    Surface(
        onClick = onClick,
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AppLauncherSheet(
    apps: List<RemoteAppInfo>?,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onLaunch: (RemoteAppInfo) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Aplikasi di HP target",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefresh, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Muat ulang daftar aplikasi", tint = AccentBlue)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cari nama atau package") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !showSystem,
                onClick = { showSystem = false },
                label = { Text("Pengguna") }
            )
            FilterChip(
                selected = showSystem,
                onClick = { showSystem = true },
                label = { Text("Termasuk sistem") }
            )
        }

        when {
            loading -> {
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = AccentBlue)
                        Spacer(Modifier.height(10.dp))
                        Text("Memuat daftar aplikasi...", style = MaterialTheme.typography.bodySmall, color = TextMuted)
                    }
                }
            }
            error != null -> {
                Text(text = error, color = AccentRed, style = MaterialTheme.typography.bodySmall)
            }
            else -> {
                val filtered = (apps ?: emptyList()).filter { app ->
                    (showSystem || !app.isSystem) &&
                        (query.isBlank() ||
                            app.name.contains(query, ignoreCase = true) ||
                            app.packageName.contains(query, ignoreCase = true))
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        Surface(
                            onClick = { onLaunch(app) },
                            color = SurfaceCard,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                                Text(
                                    text = app.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextPrimary
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveKeyboardBar(
    onSendText: (String) -> Unit,
    onBackspace: () -> Unit,
    onEnter: () -> Unit,
    onSendLocalClipboard: () -> Unit,
    onPullRemoteClipboard: () -> Unit,
    onHide: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) {
        delay(80)
        focusRequester.requestFocus()
        keyboardController?.show()
    }

    val sendAction = {
        if (inputText.isNotEmpty()) {
            onSendText(inputText)
            inputText = ""
        } else {
            onEnter()
        }
    }

    Surface(color = SurfaceDark, modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Ketik ke HP target...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { sendAction() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        cursorColor = AccentBlue
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focusRequester)
                )
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = sendAction, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Send,
                        contentDescription = "Kirim teks atau Enter",
                        tint = AccentBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBackspace, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = "Backspace", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onSendLocalClipboard, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste clipboard HP ini ke target", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onPullRemoteClipboard, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = "Salin clipboard target ke HP ini", tint = TextPrimary, modifier = Modifier.size(20.dp))
                    }
                    Text(
                        text = "Kosong + Kirim = Enter",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
                IconButton(onClick = onHide, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup keyboard", tint = TextMuted, modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

private fun handleTouchEvent(viewW: Int, viewH: Int, event: MotionEvent, client: ScrcpyClient) {
    val rw = client.videoWidth
    val rh = client.videoHeight
    if (viewW <= 0 || viewH <= 0 || rw <= 0 || rh <= 0) return

    when (event.actionMasked) {
        MotionEvent.ACTION_DOWN,
        MotionEvent.ACTION_POINTER_DOWN -> {
            val idx = event.actionIndex
            val pointerId = event.getPointerId(idx).toLong()
            val rx = (event.getX(idx) * rw / viewW).roundToInt()
            val ry = (event.getY(idx) * rh / viewH).roundToInt()
            client.sendTouch(MotionEvent.ACTION_DOWN, pointerId, rx, ry, event.getPressure(idx).coerceIn(0.1f, 1f))
        }

        MotionEvent.ACTION_MOVE -> {
            for (idx in 0 until event.pointerCount) {
                val pointerId = event.getPointerId(idx).toLong()
                val rx = (event.getX(idx) * rw / viewW).roundToInt()
                val ry = (event.getY(idx) * rh / viewH).roundToInt()
                client.sendTouch(MotionEvent.ACTION_MOVE, pointerId, rx, ry, event.getPressure(idx).coerceIn(0.1f, 1f))
            }
        }

        MotionEvent.ACTION_UP,
        MotionEvent.ACTION_POINTER_UP -> {
            val idx = event.actionIndex
            val pointerId = event.getPointerId(idx).toLong()
            val rx = (event.getX(idx) * rw / viewW).roundToInt()
            val ry = (event.getY(idx) * rh / viewH).roundToInt()
            client.sendTouch(MotionEvent.ACTION_UP, pointerId, rx, ry, 0f)
        }

        MotionEvent.ACTION_CANCEL -> {
            for (idx in 0 until event.pointerCount) {
                val pointerId = event.getPointerId(idx).toLong()
                val rx = (event.getX(idx) * rw / viewW).roundToInt()
                val ry = (event.getY(idx) * rh / viewH).roundToInt()
                client.sendTouch(MotionEvent.ACTION_UP, pointerId, rx, ry, 0f)
            }
        }
    }
}
