package id.batsolution.droidscrcpy

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import id.batsolution.droidscrcpy.adb.DiscoveredAdbDevice
import id.batsolution.droidscrcpy.adb.DroidAdbManager
import id.batsolution.droidscrcpy.adb.LanAdbScanner
import id.batsolution.droidscrcpy.data.DeviceStore
import id.batsolution.droidscrcpy.data.SavedDevice
import id.batsolution.droidscrcpy.data.SettingsStore
import id.batsolution.droidscrcpy.data.StreamSettings
import id.batsolution.droidscrcpy.ui.DevicesScreen
import id.batsolution.droidscrcpy.ui.DroidScrcpyTheme
import id.batsolution.droidscrcpy.ui.RemoteActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var deviceStore: DeviceStore
    private lateinit var settingsStore: SettingsStore
    private lateinit var lanScanner: LanAdbScanner

    private val devices = mutableStateListOf<SavedDevice>()
    private val discoveredDevices = mutableStateListOf<DiscoveredAdbDevice>()
    private var isScanning by mutableStateOf(false)
    private var scanMessage by mutableStateOf<String?>(null)
    private var streamSettings by mutableStateOf(StreamSettings())
    private var crashLogText by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        deviceStore = DeviceStore(this)
        settingsStore = SettingsStore(this)
        streamSettings = settingsStore.load()
        reloadDevices()
        checkLastCrash()

        lanScanner = LanAdbScanner(
            context = this,
            onDevicesChanged = { found ->
                discoveredDevices.clear()
                discoveredDevices.addAll(found)
            },
            onScanFinished = { msg ->
                isScanning = false
                scanMessage = msg
            }
        )

        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { DroidAdbManager.getInstance(applicationContext) }
        }

        setContent {
            DroidScrcpyTheme {
                DevicesScreen(
                    devices = devices,
                    discoveredDevices = discoveredDevices,
                    isScanning = isScanning,
                    scanMessage = scanMessage,
                    streamSettings = streamSettings,
                    onToggleScan = { toggleLanScan() },
                    onSaveSettings = { updated ->
                        streamSettings = updated
                        settingsStore.save(updated)
                    },
                    onConnect = { host, port, name, customSettings, existingId ->
                        val saved = if (existingId != null) {
                            val updated = SavedDevice(
                                id = existingId,
                                name = name,
                                host = host,
                                port = port,
                                customSettings = customSettings
                            )
                            deviceStore.updateById(updated)
                            updated
                        } else {
                            deviceStore.upsert(
                                SavedDevice(
                                    name = name,
                                    host = host,
                                    port = port,
                                    customSettings = customSettings
                                )
                            )
                        }
                        reloadDevices()
                        launchRemote(saved, saved.customSettings ?: streamSettings)
                    },
                    onQuickConnectDiscovered = { discovered ->
                        // Update existing device with same IP if found, keeping its custom profile & name
                        val match = devices.firstOrNull { it.host.equals(discovered.host, ignoreCase = true) }
                        val saved = if (match != null) {
                            val updated = match.copy(port = discovered.port, lastUsedMs = System.currentTimeMillis())
                            deviceStore.updateById(updated)
                            updated
                        } else {
                            deviceStore.upsert(
                                SavedDevice(
                                    name = discovered.serviceName.take(24),
                                    host = discovered.host,
                                    port = discovered.port
                                )
                            )
                        }
                        reloadDevices()
                        launchRemote(saved, saved.customSettings ?: streamSettings)
                    },
                    onDelete = { device ->
                        deviceStore.delete(device.id)
                        reloadDevices()
                    },
                    onPair = { host, pairingPort, code ->
                        withContext(Dispatchers.IO) {
                            runCatching {
                                val adbManager = DroidAdbManager.getInstance(applicationContext)
                                val ok = adbManager.pair(host, pairingPort, code)
                                if (!ok) throw IllegalStateException("Pairing ditolak oleh perangkat.")
                            }
                        }
                    }
                )

                crashLogText?.let { log ->
                    AlertDialog(
                        onDismissRequest = { dismissCrashLog() },
                        title = { Text("Log Crash Terakhir") },
                        text = {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                SelectionContainer {
                                    Text(
                                        text = log,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { dismissCrashLog() }) {
                                Text("Tutup")
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        reloadDevices()
    }

    override fun onPause() {
        if (isScanning) {
            lanScanner.stop()
            isScanning = false
        }
        super.onPause()
    }

    override fun onDestroy() {
        lanScanner.stop()
        super.onDestroy()
    }

    private fun toggleLanScan() {
        if (isScanning) {
            lanScanner.stop()
            isScanning = false
        } else {
            discoveredDevices.clear()
            scanMessage = null
            lanScanner.start()
            isScanning = true
        }
    }

    private fun launchRemote(device: SavedDevice, effectiveSettings: StreamSettings) {
        startActivity(
            Intent(this, RemoteActivity::class.java).apply {
                putExtra(RemoteActivity.EXTRA_HOST, device.host)
                putExtra(RemoteActivity.EXTRA_PORT, device.port)
                putExtra(RemoteActivity.EXTRA_NAME, device.name)
                putExtra(RemoteActivity.EXTRA_SETTINGS_JSON, effectiveSettings.toJson().toString())
            }
        )
    }

    private fun reloadDevices() {
        devices.clear()
        devices.addAll(deviceStore.list())
    }

    private fun checkLastCrash() {
        try {
            val file = File(filesDir, DroidScrcpyApp.CRASH_LOG_FILE)
            if (file.exists()) {
                crashLogText = file.readText().takeIf { it.isNotBlank() }
            }
        } catch (_: Exception) {
        }
    }

    private fun dismissCrashLog() {
        crashLogText = null
        runCatching { File(filesDir, DroidScrcpyApp.CRASH_LOG_FILE).delete() }
    }
}
