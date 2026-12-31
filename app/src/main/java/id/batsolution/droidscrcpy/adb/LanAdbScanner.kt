package id.batsolution.droidscrcpy.adb

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.ArrayDeque
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

data class DiscoveredAdbDevice(
    val serviceName: String,
    val host: String,
    val port: Int,
    val isTls: Boolean
) {
    val key: String get() = "$host:$port"
}

/**
 * Discovers ALL ADB daemons on the local Wi-Fi network via mDNS/DNS-SD.
 * - Acquires a WifiManager.MulticastLock (required on MIUI/Samsung/etc.)
 * - Uses NsdManager.registerServiceInfoCallback on Android 14+ (API 34+)
 * - Falls back to sequential resolveService() queue on Android 7-13
 * - Auto-stops after [SCAN_TIMEOUT_MS] with actionable Wi-Fi/VPN hint
 */
class LanAdbScanner(
    context: Context,
    private val onDevicesChanged: (List<DiscoveredAdbDevice>) -> Unit,
    private val onScanFinished: (message: String?) -> Unit
) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val wifiManager = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val callbackExecutor: Executor = Executors.newSingleThreadExecutor()

    private val running = AtomicBoolean(false)
    private val found = ConcurrentHashMap<String, DiscoveredAdbDevice>()
    private val listeners = mutableListOf<NsdManager.DiscoveryListener>()
    private val api34Callbacks = mutableListOf<NsdManager.ServiceInfoCallback>()
    private val resolveQueue = ArrayDeque<Pair<NsdServiceInfo, Boolean>>()
    private val resolveLock = Any()
    private var resolving = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private var failedCount = 0

    private val timeoutRunnable = Runnable {
        if (running.get()) {
            val empty = found.isEmpty()
            stop()
            val msg = if (empty) buildNotFoundMessage() else null
            mainHandler.post { onScanFinished(msg) }
        }
    }

    fun start() {
        if (!running.compareAndSet(false, true)) return
        found.clear()
        failedCount = 0
        synchronized(resolveLock) {
            resolveQueue.clear()
            resolving = false
        }
        mainHandler.post { onDevicesChanged(emptyList()) }

        try {
            val lock = wifiManager?.createMulticastLock("DroidScrcpyMdns")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        } catch (e: Exception) {
            Log.w(TAG, "MulticastLock unavailable: ${e.message}")
        }

        mainHandler.removeCallbacks(timeoutRunnable)
        mainHandler.postDelayed(timeoutRunnable, SCAN_TIMEOUT_MS)

        startDiscovery("_adb-tls-connect._tcp.", isTls = true)
        startDiscovery("_adb._tcp.", isTls = false)
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        mainHandler.removeCallbacks(timeoutRunnable)
        synchronized(resolveLock) {
            resolveQueue.clear()
            resolving = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            api34Callbacks.toList().forEach { cb ->
                try {
                    nsdManager.unregisterServiceInfoCallback(cb)
                } catch (_: Exception) {
                }
            }
            api34Callbacks.clear()
        }
        listeners.toList().forEach { listener ->
            try {
                nsdManager.stopServiceDiscovery(listener)
            } catch (_: Exception) {
            }
        }
        listeners.clear()
        try {
            multicastLock?.let { if (it.isHeld) it.release() }
        } catch (_: Exception) {
        }
        multicastLock = null
    }

    private fun startDiscovery(serviceType: String, isTls: Boolean) {
        val listener = object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(type: String, errorCode: Int) {
                Log.w(TAG, "Discovery failed for $type: $errorCode")
                failedCount++
                if (failedCount >= 2 && running.get()) {
                    stop()
                    mainHandler.post {
                        onScanFinished("Pemindaian Wi-Fi gagal dimulai (kode $errorCode). Coba tambah manual lewat tombol +.")
                    }
                }
            }

            override fun onStopDiscoveryFailed(type: String, errorCode: Int) {}
            override fun onDiscoveryStarted(type: String) {}
            override fun onDiscoveryStopped(type: String) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (!running.get()) return
                Log.d(TAG, "Service found: ${serviceInfo.serviceName} ($serviceType)")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    resolveApi34(serviceInfo, isTls)
                } else {
                    enqueueResolve(serviceInfo, isTls)
                }
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                found.values.removeAll { it.serviceName == serviceInfo.serviceName }
                notifyChanged()
            }
        }
        listeners.add(listener)
        try {
            nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start discovery for $serviceType: ${e.message}")
            failedCount++
            if (failedCount >= 2 && running.get()) {
                stop()
                mainHandler.post {
                    onScanFinished("Tidak dapat memindai jaringan: ${e.message}")
                }
            }
        }
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun resolveApi34(serviceInfo: NsdServiceInfo, isTls: Boolean) {
        val cb = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                Log.w(TAG, "ServiceInfoCallback registration failed: $errorCode")
            }

            override fun onServiceUpdated(info: NsdServiceInfo) {
                if (!running.get()) return
                val host = info.hostAddresses.firstOrNull { it is Inet4Address }?.hostAddress
                    ?: info.hostAddresses.firstOrNull()?.hostAddress
                    ?: return
                val port = info.port
                if (port !in 1..65535) return
                val device = DiscoveredAdbDevice(
                    serviceName = info.serviceName,
                    host = host,
                    port = port,
                    isTls = isTls
                )
                found[device.key] = device
                notifyChanged()
            }

            override fun onServiceLost() {}
            override fun onServiceInfoCallbackUnregistered() {}
        }
        api34Callbacks.add(cb)
        try {
            nsdManager.registerServiceInfoCallback(serviceInfo, callbackExecutor, cb)
        } catch (e: Exception) {
            Log.w(TAG, "registerServiceInfoCallback failed: ${e.message}")
        }
    }

    private fun enqueueResolve(serviceInfo: NsdServiceInfo, isTls: Boolean) {
        synchronized(resolveLock) {
            resolveQueue.addLast(serviceInfo to isTls)
            if (!resolving) {
                resolveNextLocked()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNextLocked() {
        if (!running.get()) {
            resolving = false
            return
        }
        val next = resolveQueue.pollFirst()
        if (next == null) {
            resolving = false
            return
        }
        resolving = true
        val (serviceInfo, isTls) = next
        try {
            nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "Resolve failed ${info.serviceName}: $errorCode")
                    synchronized(resolveLock) {
                        if (errorCode == NsdManager.FAILURE_ALREADY_ACTIVE && running.get()) {
                            resolveQueue.addLast(info to isTls)
                        }
                        mainHandler.postDelayed({
                            synchronized(resolveLock) { resolveNextLocked() }
                        }, 150)
                    }
                }

                override fun onServiceResolved(info: NsdServiceInfo) {
                    if (running.get()) {
                        val host = info.host?.hostAddress
                        val port = info.port
                        if (!host.isNullOrBlank() && port in 1..65535) {
                            val device = DiscoveredAdbDevice(
                                serviceName = info.serviceName,
                                host = host,
                                port = port,
                                isTls = isTls
                            )
                            found[device.key] = device
                            notifyChanged()
                        }
                    }
                    synchronized(resolveLock) { resolveNextLocked() }
                }
            })
        } catch (e: Exception) {
            Log.w(TAG, "resolveService exception: ${e.message}")
            synchronized(resolveLock) { resolveNextLocked() }
        }
    }

    private fun buildNotFoundMessage(): String {
        val vpnActive = isVpnActive()
        val wifiIp = getWifiIpv4()
        return buildString {
            append("Tidak ditemukan perangkat dalam 12 detik.")
            if (vpnActive) {
                append(" Terdeteksi VPN/Tailscale sedang aktif — mDNS hanya bekerja di Wi-Fi lokal (matikan VPN sementara atau masukkan IP 100.x.x.x manual).")
            } else if (wifiIp == null) {
                append(" Pastikan HP ini terhubung ke Wi-Fi yang sama dengan HP target.")
            } else {
                append(" IP Wi-Fi HP ini: $wifiIp. Beberapa router/MIUI memblokir broadcast mDNS — jika tetap tidak muncul, tambahkan IP dan port manual lewat tombol +.")
            }
        }
    }

    private fun isVpnActive(): Boolean {
        return try {
            val active = connectivityManager?.activeNetwork ?: return false
            val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        } catch (_: Exception) {
            false
        }
    }

    private fun getWifiIpv4(): String? {
        return try {
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp || ni.isLoopback || ni.name.startsWith("tun")) continue
                for (addr in Collections.list(ni.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun notifyChanged() {
        val snapshot = found.values.sortedWith(
            compareByDescending<DiscoveredAdbDevice> { it.isTls }.thenBy { it.host }.thenBy { it.port }
        )
        mainHandler.post { onDevicesChanged(snapshot) }
    }

    companion object {
        private const val TAG = "LanAdbScanner"
        private const val SCAN_TIMEOUT_MS = 12_000L
    }
}
