package id.batsolution.droidscrcpy.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class SavedDevice(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val host: String,
    val port: Int,
    val lastUsedMs: Long = System.currentTimeMillis(),
    val customSettings: StreamSettings? = null
) {
    val displayTitle: String
        get() = name.ifBlank { host }

    val addressLabel: String
        get() = "$host:$port"
}

class DeviceStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun list(): List<SavedDevice> {
        val raw = prefs.getString(KEY_DEVICES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val customObj = obj.optJSONObject("customSettings")
                    add(
                        SavedDevice(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            name = obj.optString("name", ""),
                            host = obj.getString("host"),
                            port = obj.optInt("port", 5555),
                            lastUsedMs = obj.optLong("lastUsedMs", 0L),
                            customSettings = customObj?.let { StreamSettings.fromJson(it) }
                        )
                    )
                }
            }.sortedByDescending { it.lastUsedMs }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun upsert(device: SavedDevice): SavedDevice {
        val current = list().toMutableList()
        val existingIndex = current.indexOfFirst {
            it.id == device.id || (it.host.equals(device.host, ignoreCase = true) && it.port == device.port)
        }
        val updated = if (existingIndex >= 0) {
            val prev = current[existingIndex]
            current[existingIndex] = device.copy(
                id = prev.id,
                name = device.name.ifBlank { prev.name },
                lastUsedMs = System.currentTimeMillis()
            )
            current[existingIndex]
        } else {
            val fresh = device.copy(lastUsedMs = System.currentTimeMillis())
            current.add(0, fresh)
            fresh
        }
        save(current)
        return updated
    }

    fun updateById(device: SavedDevice) {
        val current = list().toMutableList()
        val idx = current.indexOfFirst { it.id == device.id }
        if (idx >= 0) {
            current[idx] = device.copy(lastUsedMs = System.currentTimeMillis())
        } else {
            current.add(0, device.copy(lastUsedMs = System.currentTimeMillis()))
        }
        save(current)
    }

    fun delete(id: String) {
        save(list().filterNot { it.id == id })
    }

    fun markUsed(host: String, port: Int, resolvedName: String? = null) {
        val current = list().toMutableList()
        val idx = current.indexOfFirst { it.host.equals(host, ignoreCase = true) && it.port == port }
        if (idx >= 0) {
            val prev = current[idx]
            current[idx] = prev.copy(
                name = if (prev.name.isBlank() && !resolvedName.isNullOrBlank()) resolvedName else prev.name,
                lastUsedMs = System.currentTimeMillis()
            )
            save(current)
        }
    }

    private fun save(devices: List<SavedDevice>) {
        val arr = JSONArray()
        for (d in devices.sortedByDescending { it.lastUsedMs }) {
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("host", d.host)
                    put("port", d.port)
                    put("lastUsedMs", d.lastUsedMs)
                    if (d.customSettings != null) {
                        put("customSettings", d.customSettings.toJson())
                    }
                }
            )
        }
        prefs.edit().putString(KEY_DEVICES, arr.toString()).apply()
    }

    companion object {
        private const val PREFS_NAME = "droid_scrcpy_devices"
        private const val KEY_DEVICES = "devices_json"
    }
}
