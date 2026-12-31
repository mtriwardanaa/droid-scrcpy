package id.batsolution.droidscrcpy.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.batsolution.droidscrcpy.R
import id.batsolution.droidscrcpy.adb.DiscoveredAdbDevice
import id.batsolution.droidscrcpy.data.SavedDevice
import id.batsolution.droidscrcpy.data.StreamSettings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesScreen(
    devices: List<SavedDevice>,
    discoveredDevices: List<DiscoveredAdbDevice>,
    isScanning: Boolean,
    scanMessage: String?,
    streamSettings: StreamSettings,
    onToggleScan: () -> Unit,
    onSaveSettings: (StreamSettings) -> Unit,
    onConnect: (host: String, port: Int, name: String, customSettings: StreamSettings?, existingId: String?) -> Unit,
    onQuickConnectDiscovered: (DiscoveredAdbDevice) -> Unit,
    onDelete: (SavedDevice) -> Unit,
    onPair: suspend (host: String, pairingPort: Int, code: String) -> Result<Unit>
) {
    val haptics = LocalHapticFeedback.current
    var showAddSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var editingDevice by remember { mutableStateOf<SavedDevice?>(null) }
    var pendingDelete by remember { mutableStateOf<SavedDevice?>(null) }
    var showGuide by remember { mutableStateOf(devices.isEmpty()) }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = BgDark),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_brand_logo),
                            contentDescription = "Logo DroidScrcpy",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "DroidScrcpy",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = streamSettings.summary,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleScan,
                        modifier = Modifier.size(48.dp)
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = AccentGreen
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Radar,
                                contentDescription = "Pindai perangkat di Wi-Fi lokal",
                                tint = TextPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Pengaturan default",
                            tint = TextPrimary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingDevice = null
                    showAddSheet = true
                },
                containerColor = AccentBlue,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Tambah perangkat")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isScanning || discoveredDevices.isNotEmpty() || scanMessage != null) {
                item {
                    DiscoveredLanCard(
                        isScanning = isScanning,
                        discovered = discoveredDevices,
                        message = scanMessage,
                        onStop = onToggleScan,
                        onRescan = onToggleScan,
                        onSelect = onQuickConnectDiscovered
                    )
                }
            }

            if (devices.isEmpty()) {
                item {
                    EmptyDevicesBlock(
                        onScan = onToggleScan,
                        onAdd = {
                            editingDevice = null
                            showAddSheet = true
                        }
                    )
                }
            } else {
                item {
                    Text(
                        text = "Perangkat tersimpan",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextMuted,
                        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp, start = 4.dp)
                    )
                }

                items(devices, key = { it.id }) { device ->
                    DeviceRow(
                        device = device,
                        onConnect = {
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onConnect(device.host, device.port, device.name, device.customSettings, device.id)
                        },
                        onEdit = {
                            editingDevice = device
                            showAddSheet = true
                        },
                        onRequestDelete = {
                            pendingDelete = device
                        }
                    )
                }
            }

            item {
                Spacer(Modifier.height(6.dp))
                GuideDisclosure(
                    expanded = showGuide,
                    onToggle = { showGuide = !showGuide }
                )
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            containerColor = SurfaceCard,
            titleContentColor = TextPrimary,
            textContentColor = TextMuted,
            title = { Text("Hapus perangkat?") },
            text = {
                Text(
                    "\"${target.displayTitle}\" (${target.addressLabel}) akan dihapus dari daftar tersimpan. Kamu perlu menambahkannya lagi jika ingin menghubungkan ulang."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDelete(target)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentRed,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Batal", color = TextMuted)
                }
            }
        )
    }

    if (showAddSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAddSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            contentColor = TextPrimary
        ) {
            ConnectWizardSheet(
                initial = editingDevice,
                globalSettings = streamSettings,
                onDismiss = { showAddSheet = false },
                onPair = onPair,
                onConnect = { host, port, name, customSettings ->
                    showAddSheet = false
                    onConnect(host, port, name, customSettings, editingDevice?.id)
                }
            )
        }
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = SurfaceDark,
            contentColor = TextPrimary
        ) {
            StreamSettingsSheetContent(
                title = "Pengaturan default",
                initial = streamSettings,
                onDismiss = { showSettingsSheet = false },
                onSave = { updated ->
                    onSaveSettings(updated)
                    showSettingsSheet = false
                }
            )
        }
    }
}

@Composable
private fun EmptyDevicesBlock(
    onScan: () -> Unit,
    onAdd: () -> Unit
) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = "Belum ada HP target",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Hubungkan HP target dengan pairing 6 digit (untuk HP baru) atau pindai otomatis jika satu jaringan Wi-Fi.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextMuted
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onAdd,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.weight(1.2f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah perangkat")
                }
                OutlinedButton(
                    onClick = onScan,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Pindai Wi-Fi")
                }
            }
        }
    }
}

@Composable
private fun DiscoveredLanCard(
    isScanning: Boolean,
    discovered: List<DiscoveredAdbDevice>,
    message: String?,
    onStop: () -> Unit,
    onRescan: () -> Unit,
    onSelect: (DiscoveredAdbDevice) -> Unit
) {
    Surface(
        color = if (discovered.isNotEmpty() || isScanning) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        } else {
            SurfaceCard
        },
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Icon(
                    Icons.Outlined.Radar,
                    contentDescription = null,
                    tint = if (discovered.isNotEmpty() || isScanning) AccentGreen else TextMuted,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        isScanning -> "Memindai Wi-Fi lokal (maks 12 dtk)..."
                        discovered.isNotEmpty() -> "Ditemukan di Wi-Fi"
                        else -> "Hasil pindai Wi-Fi"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = if (discovered.isNotEmpty() || isScanning) AccentGreen else TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (isScanning) {
                    TextButton(onClick = onStop) {
                        Text("Berhenti", color = TextMuted)
                    }
                } else {
                    TextButton(onClick = onRescan) {
                        Text("Pindai lagi", color = AccentBlue)
                    }
                }
            }
            if (discovered.isEmpty()) {
                Text(
                    text = message ?: "Pastikan Wireless Debugging aktif di HP target dan berada di Wi-Fi yang sama.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextMuted
                )
            } else {
                discovered.forEach { d ->
                    Surface(
                        onClick = { onSelect(d) },
                        color = SurfaceCard,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${d.host}:${d.port}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (d.isTls) "Wireless Debugging (TLS)" else "ADB TCP klasik",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )
                            }
                            Icon(Icons.Outlined.PlayArrow, contentDescription = "Hubungkan", tint = AccentGreen)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRow(
    device: SavedDevice,
    onConnect: () -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit
) {
    Surface(
        onClick = onConnect,
        color = SurfaceCard,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = device.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = device.addressLabel,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = TextMuted
                )
                if (device.customSettings != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = device.customSettings.summary,
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentBlue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onEdit,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "Edit ${device.displayTitle}",
                    tint = TextMuted
                )
            }
            IconButton(
                onClick = onRequestDelete,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "Hapus ${device.displayTitle}",
                    tint = AccentRed.copy(alpha = 0.85f)
                )
            }
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onConnect,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = AccentBlue
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(40.dp)
                    .semantics { contentDescription = "Hubungkan ke ${device.displayTitle}" }
            ) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun GuideDisclosure(expanded: Boolean, onToggle: () -> Unit) {
    Surface(
        color = SurfaceDark,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cara menyalakan Wireless Debugging",
                    style = MaterialTheme.typography.labelLarge,
                    color = TextMuted,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = null,
                    tint = TextMuted
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. Di HP target, aktifkan Opsi Pengembang lalu nyalakan Wireless Debugging.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "2. Untuk HP baru (Android 11+), pilih tab \"HP baru\" saat menambah perangkat, lalu selesaikan langkah Pair 6 digit sebelum memasukkan port utama.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                    Text(
                        text = "3. Lewat Tailscale gunakan IP 100.x.x.x HP target. Di Wi-Fi lokal cukup tekan ikon Radar di kanan atas untuk deteksi port otomatis.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectWizardSheet(
    initial: SavedDevice?,
    globalSettings: StreamSettings,
    onDismiss: () -> Unit,
    onPair: suspend (host: String, pairingPort: Int, code: String) -> Result<Unit>,
    onConnect: (host: String, port: Int, name: String, customSettings: StreamSettings?) -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current

    // Mode 0 = HP Baru (2-step: Pair -> Connect), Mode 1 = Sudah Pair (direct connect / edit)
    var mode by remember { mutableIntStateOf(if (initial != null) 1 else 0) }
    var wizardStep by remember { mutableIntStateOf(1) } // 1 = Pair, 2 = Connect

    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var connectPort by remember { mutableStateOf(initial?.port?.toString() ?: "") }

    var pairPort by remember { mutableStateOf("") }
    var pairCode by remember { mutableStateOf("") }
    var pairingBusy by remember { mutableStateOf(false) }
    var pairFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }

    var useCustomProfile by remember { mutableStateOf(initial?.customSettings != null) }
    var customSettings by remember { mutableStateOf(initial?.customSettings ?: globalSettings) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = if (initial != null) "Edit perangkat" else "Tambah perangkat",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )

        if (initial == null) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = mode == 0,
                    onClick = {
                        mode = 0
                        pairFeedback = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    label = { Text("HP baru (Pair dulu)") }
                )
                SegmentedButton(
                    selected = mode == 1,
                    onClick = {
                        mode = 1
                        pairFeedback = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    label = { Text("Sudah pernah pair") }
                )
            }
        }

        AnimatedContent(targetState = if (mode == 0) wizardStep else 99, label = "wizard") { step ->
            when (step) {
                // Step 1: Pair new device
                1 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepHeader(step = 1, total = 2, title = "Pasangkan dengan kode 6 digit")
                    Text(
                        text = "Di HP target: buka Wireless Debugging, lalu ketuk \"Pair device with pairing code\". Salin IP, Port pairing, dan kode 6 digitnya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it.trim() },
                        label = { Text("IP HP target (Wi-Fi atau Tailscale)") },
                        placeholder = { Text("Contoh: 192.168.1.10 atau 100.x.x.x") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = pairPort,
                            onValueChange = { pairPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port pairing") },
                            placeholder = { Text("mis. 42515") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pairCode,
                            onValueChange = { pairCode = it.filter(Char::isDigit).take(6) },
                            label = { Text("Kode 6 digit") },
                            placeholder = { Text("000000") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    pairFeedback?.let { (ok, msg) ->
                        FeedbackBanner(ok = ok, message = msg)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Batal")
                        }
                        Button(
                            enabled = !pairingBusy && host.isNotBlank() && pairPort.isNotBlank() && pairCode.length == 6,
                            onClick = {
                                val pp = pairPort.toIntOrNull() ?: return@Button
                                pairingBusy = true
                                pairFeedback = null
                                scope.launch {
                                    val res = onPair(host, pp, pairCode)
                                    pairingBusy = false
                                    res.fold(
                                        onSuccess = {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            pairPort = ""
                                            pairCode = ""
                                            pairFeedback = true to "Pairing berhasil. Sekarang masukkan Port utama dari layar depan Wireless Debugging."
                                            wizardStep = 2
                                        },
                                        onFailure = {
                                            pairFeedback = false to "Pairing gagal: ${it.cause?.message ?: it.message ?: it.javaClass.simpleName}. Periksa kembali kode 6 digit dan pastikan dialog pairing masih terbuka di HP target."
                                        }
                                    )
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentBlue,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1.5f).heightIn(min = 48.dp)
                        ) {
                            if (pairingBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Memasangkan...")
                            } else {
                                Text("Pasangkan")
                                Spacer(Modifier.width(6.dp))
                                Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    TextButton(
                        onClick = { wizardStep = 2 },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text("Lewati jika sudah pair", color = TextMuted)
                    }
                }

                // Step 2: Connect after pairing
                2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    StepHeader(step = 2, total = 2, title = "Masukkan port koneksi")

                    pairFeedback?.let { (ok, msg) ->
                        FeedbackBanner(ok = ok, message = msg)
                    }

                    Text(
                        text = "Tutup dialog kode 6 digit di HP target, lalu lihat angka Port di samping IP pada halaman depan Wireless Debugging (berbeda dari Port pairing).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    OutlinedTextField(
                        value = host,
                        onValueChange = { host = it.trim() },
                        label = { Text("IP HP target") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = connectPort,
                            onValueChange = { connectPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port utama ADB") },
                            placeholder = { Text("mis. 41881") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Nama (opsional)") },
                            placeholder = { Text("HP Kedua") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = {
                                val p = connectPort.toIntOrNull()
                                if (host.isNotBlank() && p != null && p in 1..65535) {
                                    onConnect(host.trim(), p, name.trim(), if (useCustomProfile) customSettings else null)
                                }
                            }),
                            modifier = Modifier.weight(1.2f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                pairFeedback = null
                                wizardStep = 1
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Ulang pair")
                        }
                        Button(
                            enabled = host.isNotBlank() && (connectPort.toIntOrNull() ?: 0) in 1..65535,
                            onClick = {
                                val p = connectPort.toIntOrNull() ?: return@Button
                                onConnect(host.trim(), p, name.trim(), if (useCustomProfile) customSettings else null)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentBlue,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1.5f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan & hubungkan")
                        }
                    }
                }

                // Direct Connect / Edit mode
                else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nama perangkat (opsional)") },
                        placeholder = { Text("Contoh: HP Kedua") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = host,
                            onValueChange = { host = it.trim() },
                            label = { Text("IP LAN / Tailscale") },
                            placeholder = { Text("192.168.1.10 / 100.x") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                            modifier = Modifier.weight(1.6f)
                        )
                        OutlinedTextField(
                            value = connectPort,
                            onValueChange = { connectPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port ADB") },
                            placeholder = { Text("mis. 41881") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(
                        text = "Pakai port dari layar depan Wireless Debugging (atau 5555 jika adb tcpip aktif).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )

                    HorizontalDivider(color = BorderSubtle)

                    SettingsToggleRow(
                        title = "Profil khusus perangkat ini",
                        description = "Atur resolusi, codec, audio, atau layar mati khusus HP ini.",
                        checked = useCustomProfile,
                        onCheckedChange = { useCustomProfile = it }
                    )

                    AnimatedVisibility(visible = useCustomProfile) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(SurfaceCard, RoundedCornerShape(14.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            StreamSettingsEditor(
                                settings = customSettings,
                                onChange = { customSettings = it }
                            )
                        }
                    }

                    if (initial != null) {
                        TextButton(onClick = {
                            mode = 0
                            wizardStep = 1
                            pairFeedback = null
                        }) {
                            Text("Perlu pairing ulang perangkat ini?", color = AccentBlue)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Batal")
                        }
                        Button(
                            enabled = host.isNotBlank() && (connectPort.toIntOrNull() ?: 0) in 1..65535,
                            onClick = {
                                val p = connectPort.toIntOrNull() ?: return@Button
                                onConnect(host.trim(), p, name.trim(), if (useCustomProfile) customSettings else null)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AccentBlue,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.weight(1.5f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan & hubungkan")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepHeader(step: Int, total: Int, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(
                text = "Langkah $step/$total",
                style = MaterialTheme.typography.labelMedium,
                color = AccentBlue,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = TextPrimary
        )
    }
}

@Composable
private fun FeedbackBanner(ok: Boolean, message: String) {
    val bg = if (ok) MaterialTheme.colorScheme.secondaryContainer else AccentRed.copy(alpha = 0.14f)
    val fg = if (ok) AccentGreen else AccentRed
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (ok) {
                Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
            }
            Text(text = message, style = MaterialTheme.typography.bodySmall, color = fg)
        }
    }
}

@Composable
private fun StreamSettingsSheetContent(
    title: String,
    initial: StreamSettings,
    onDismiss: () -> Unit,
    onSave: (StreamSettings) -> Unit
) {
    var draft by remember { mutableStateOf(initial) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary
        )

        StreamSettingsEditor(
            settings = draft,
            onChange = { draft = it }
        )

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text("Batal")
            }
            Button(
                onClick = { onSave(draft) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentBlue,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.weight(1.4f).heightIn(min = 48.dp)
            ) {
                Text("Simpan")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StreamSettingsEditor(
    settings: StreamSettings,
    onChange: (StreamSettings) -> Unit
) {
    val chipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
        selectedLabelColor = AccentBlue,
        labelColor = TextMuted
    )

    Text("Preset kualitas", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = settings.maxSize == StreamSettings.PRESET_SAVER.maxSize &&
                settings.bitRate == StreamSettings.PRESET_SAVER.bitRate &&
                settings.maxFps == StreamSettings.PRESET_SAVER.maxFps,
            onClick = {
                onChange(
                    settings.copy(
                        maxSize = StreamSettings.PRESET_SAVER.maxSize,
                        bitRate = StreamSettings.PRESET_SAVER.bitRate,
                        maxFps = StreamSettings.PRESET_SAVER.maxFps
                    )
                )
            },
            label = { Text("Hemat kuota") },
            colors = chipColors
        )
        FilterChip(
            selected = settings.maxSize == StreamSettings.PRESET_BALANCED.maxSize &&
                settings.bitRate == StreamSettings.PRESET_BALANCED.bitRate &&
                settings.maxFps == StreamSettings.PRESET_BALANCED.maxFps,
            onClick = {
                onChange(
                    settings.copy(
                        maxSize = StreamSettings.PRESET_BALANCED.maxSize,
                        bitRate = StreamSettings.PRESET_BALANCED.bitRate,
                        maxFps = StreamSettings.PRESET_BALANCED.maxFps
                    )
                )
            },
            label = { Text("Seimbang") },
            colors = chipColors
        )
        FilterChip(
            selected = settings.maxSize == StreamSettings.PRESET_SHARP.maxSize &&
                settings.bitRate == StreamSettings.PRESET_SHARP.bitRate &&
                settings.maxFps == StreamSettings.PRESET_SHARP.maxFps,
            onClick = {
                onChange(
                    settings.copy(
                        maxSize = StreamSettings.PRESET_SHARP.maxSize,
                        bitRate = StreamSettings.PRESET_SHARP.bitRate,
                        maxFps = StreamSettings.PRESET_SHARP.maxFps
                    )
                )
            },
            label = { Text("Tajam") },
            colors = chipColors
        )
    }

    HorizontalDivider(color = BorderSubtle)

    Text("Resolusi maksimal", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StreamSettings.MAX_SIZE_OPTIONS.forEach { size ->
            FilterChip(
                selected = settings.maxSize == size,
                onClick = { onChange(settings.copy(maxSize = size)) },
                label = { Text(if (size == 0) "Asli" else "${size}p") },
                colors = chipColors
            )
        }
    }

    Text("Bitrate video", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StreamSettings.BIT_RATE_OPTIONS.forEach { br ->
            FilterChip(
                selected = settings.bitRate == br,
                onClick = { onChange(settings.copy(bitRate = br)) },
                label = { Text("${br / 1_000_000} Mbps") },
                colors = chipColors
            )
        }
    }

    Text("FPS dan codec", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StreamSettings.MAX_FPS_OPTIONS.forEach { fps ->
            FilterChip(
                selected = settings.maxFps == fps,
                onClick = { onChange(settings.copy(maxFps = fps)) },
                label = { Text("$fps fps") },
                colors = chipColors
            )
        }
        StreamSettings.CODEC_OPTIONS.forEach { codec ->
            FilterChip(
                selected = settings.videoCodec == codec,
                onClick = { onChange(settings.copy(videoCodec = codec)) },
                label = { Text(if (codec == StreamSettings.CODEC_H265) "H.265" else "H.264") },
                colors = chipColors
            )
        }
    }

    HorizontalDivider(color = BorderSubtle)

    Text("Audio dan layar", style = MaterialTheme.typography.labelLarge, color = TextPrimary)

    SettingsToggleRow(
        title = "Teruskan audio (AAC)",
        description = "Suara HP target terdengar di controller. Default mati.",
        checked = settings.audioEnabled,
        onCheckedChange = { onChange(settings.copy(audioEnabled = it)) }
    )
    SettingsToggleRow(
        title = "Otomatis matikan layar target",
        description = "Panel HP target gelap total saat remote, controller tetap normal.",
        checked = settings.autoScreenOff,
        onCheckedChange = { onChange(settings.copy(autoScreenOff = it)) }
    )
    SettingsToggleRow(
        title = "Kunci layar target saat selesai",
        description = "HP target otomatis terkunci begitu sesi remote ditutup.",
        checked = settings.powerOffOnClose,
        onCheckedChange = { onChange(settings.copy(powerOffOnClose = it)) }
    )
    SettingsToggleRow(
        title = "Sinkron clipboard otomatis",
        description = "Teks yang disalin langsung tersinkron antar kedua HP.",
        checked = settings.clipboardAutosync,
        onCheckedChange = { onChange(settings.copy(clipboardAutosync = it)) }
    )
    SettingsToggleRow(
        title = "Tampilkan info FPS dan bitrate",
        description = "Indikator ringkas di sudut kiri atas layar remote.",
        checked = settings.showStats,
        onCheckedChange = { onChange(settings.copy(showStats = it)) }
    )
    SettingsToggleRow(
        title = "Virtual Display (layar terpisah)",
        description = "Khusus Android 13 ke atas. Pada Android 10–12 (seperti MIUI 13/Android 12), layar virtual tampil terkunci dan tidak bisa dikontrol bebas.",
        checked = settings.virtualDisplay,
        onCheckedChange = { onChange(settings.copy(virtualDisplay = it)) }
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(text = description, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = AccentBlue
            )
        )
    }
}
