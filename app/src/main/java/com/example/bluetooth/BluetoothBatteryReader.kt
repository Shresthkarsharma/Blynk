package com.example.bluetooth

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.catalog.BrandIdentifierCatalog
import com.example.security.InputSanitizer
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

data class DiscoveredAudioHardware(
    val macAddress: String,
    val name: String,
    val isConnected: Boolean,
    val batteryLevel: Int?,
    val isCharging: Boolean? = null
)

data class HfpVendorTelemetry(
    val batteryLevel: Int? = null,
    val isCharging: Boolean? = null
)

data class ProfileConnectionSnapshot(
    val connectedMacs: Set<String>,
    val allProfilesCompleted: Boolean,
    val coreAudioProfilesCompleted: Boolean = allProfilesCompleted
)

data class CachedPublicTelemetry(
    val batteryLevel: Int? = null,
    val isCharging: Boolean? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

object BluetoothBatteryReader {

    private val BATTERY_SERVICE_UUID: UUID =
        UUID.fromString("0000180F-0000-1000-8000-00805F9B34FB")
    private val BATTERY_LEVEL_CHAR_UUID: UUID =
        UUID.fromString("00002A19-0000-1000-8000-00805F9B34FB")

    private const val PROFILE_PROXY_TIMEOUT_MS = 1_200L
    private const val PUBLIC_CACHE_TTL_MS = 15L * 60_000L

    private val AUDIO_NAME_WORD_REGEX =
        Regex("\\b(buds?|pods?|earbuds?|earphones?|headphones?|headsets?|audio|speaker|soundbar|neckband)\\b", RegexOption.IGNORE_CASE)

    // Limits concurrent BLE GATT connections to avoid exhausting Android's system GATT client pool.
    private val gattSemaphore = Semaphore(permits = 2)

    // Public broadcast telemetry cache (HFP vendor events + BATTERY_LEVEL_CHANGED), preferred over hidden reflection.
    private val publicTelemetryCache = ConcurrentHashMap<String, CachedPublicTelemetry>()

    fun recordPublicTelemetry(
        macAddress: String,
        batteryLevel: Int? = null,
        isCharging: Boolean? = null,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress) ?: return
        val safeBattery = InputSanitizer.clampBattery(batteryLevel)
        if (safeBattery == null && isCharging == null) return
        publicTelemetryCache.compute(validMac) { _, prev ->
            CachedPublicTelemetry(
                batteryLevel = safeBattery ?: prev?.batteryLevel,
                isCharging = isCharging ?: prev?.isCharging,
                updatedAtMs = nowMs
            )
        }
    }

    fun getCachedPublicTelemetry(
        macAddress: String,
        nowMs: Long = System.currentTimeMillis()
    ): CachedPublicTelemetry? {
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress) ?: return null
        val entry = publicTelemetryCache[validMac] ?: return null
        return if ((nowMs - entry.updatedAtMs) <= PUBLIC_CACHE_TTL_MS) entry else null
    }

    fun clearPublicChargingOnDisconnect(macAddress: String) {
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress) ?: return
        publicTelemetryCache.computeIfPresent(validMac) { _, prev ->
            prev.copy(isCharging = false)
        }
    }

    fun hasBluetoothConnectPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun getAdapter(context: Context): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    fun isBluetoothEnabled(context: Context): Boolean =
        runCatching { getAdapter(context)?.isEnabled == true }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun isBondedDevice(context: Context, macAddress: String): Boolean {
        if (!hasBluetoothConnectPermission(context)) return false
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress) ?: return false
        val adapter = getAdapter(context) ?: return false
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        return bonded.any { it.address.equals(validMac, ignoreCase = true) }
    }

    /**
     * Queries public A2DP, HEADSET, and (on Android 13+) LE_AUDIO profile proxies for connected MACs.
     * Tracks whether every profile query completed so callers never mistake a slow proxy timeout
     * for a real disconnect.
     */
    @SuppressLint("MissingPermission")
    suspend fun getConnectedProfileSnapshot(context: Context): ProfileConnectionSnapshot {
        if (!hasBluetoothConnectPermission(context)) {
            return ProfileConnectionSnapshot(emptySet(), allProfilesCompleted = false)
        }
        val adapter = getAdapter(context)
            ?: return ProfileConnectionSnapshot(emptySet(), allProfilesCompleted = false)
        if (!isBluetoothEnabled(context)) {
            return ProfileConnectionSnapshot(emptySet(), allProfilesCompleted = true)
        }

        val includeLeAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            runCatching {
                adapter.isLeAudioSupported == BluetoothStatusCodes.FEATURE_SUPPORTED
            }.getOrDefault(false)

        val profiles = buildList {
            add(BluetoothProfile.A2DP)
            add(BluetoothProfile.HEADSET)
            if (includeLeAudio) {
                add(BluetoothProfile.LE_AUDIO)
            }
        }
        val appContext = context.applicationContext
        return coroutineScope {
            val pairedResults = profiles
                .map { profile -> profile to async { queryProfileConnectedMacs(appContext, adapter, profile) } }
                .map { (profile, deferred) -> profile to deferred.await() }
            val coreCompleted = pairedResults
                .filter { (profile, _) -> profile == BluetoothProfile.A2DP || profile == BluetoothProfile.HEADSET }
                .all { (_, macs) -> macs != null }
            val allCompleted = pairedResults.all { (_, macs) -> macs != null }
            val connected = pairedResults.mapNotNull { (_, macs) -> macs }.flatten().toSet()
            ProfileConnectionSnapshot(
                connectedMacs = connected,
                allProfilesCompleted = allCompleted,
                coreAudioProfilesCompleted = coreCompleted
            )
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getConnectedProfileMacs(context: Context): Set<String> =
        getConnectedProfileSnapshot(context).connectedMacs

    /**
     * Returns connected MACs for [profile], or null if the proxy timed out / failed to bind.
     */
    @SuppressLint("MissingPermission")
    private suspend fun queryProfileConnectedMacs(
        appContext: Context,
        adapter: BluetoothAdapter,
        profile: Int
    ): Set<String>? = withTimeoutOrNull(PROFILE_PROXY_TIMEOUT_MS) {
        suspendCancellableCoroutine { cont ->
            val resumed = AtomicBoolean(false)
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(prof: Int, proxy: BluetoothProfile) {
                    val macs = runCatching {
                        proxy.connectedDevices
                            .mapNotNull { InputSanitizer.sanitizeMacAddress(it.address) }
                            .toSet()
                    }.getOrDefault(emptySet())
                    runCatching { adapter.closeProfileProxy(prof, proxy) }
                    if (resumed.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(macs)
                    }
                }

                override fun onServiceDisconnected(prof: Int) {
                    if (resumed.compareAndSet(false, true) && cont.isActive) {
                        cont.resume(null)
                    }
                }
            }
            val started = runCatching { adapter.getProfileProxy(appContext, listener, profile) }.getOrDefault(false)
            if (!started && resumed.compareAndSet(false, true) && cont.isActive) {
                // Unsupported profile (e.g. LE_AUDIO on older chipsets) should not mark the whole snapshot incomplete.
                cont.resume(emptySet())
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getBondedAudioDevices(
        context: Context,
        preloadedSnapshot: ProfileConnectionSnapshot? = null
    ): List<DiscoveredAudioHardware> {
        if (!hasBluetoothConnectPermission(context)) return emptyList()
        val adapter = getAdapter(context) ?: return emptyList()
        val bonded = runCatching { adapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val snapshot = preloadedSnapshot ?: getConnectedProfileSnapshot(context)

        return bonded
            .filter { device -> isLikelyAudioDevice(device) }
            .mapNotNull { device ->
                val address = InputSanitizer.sanitizeMacAddress(device.address) ?: return@mapNotNull null
                val rawName = runCatching { device.name }.getOrNull()
                val safeName = InputSanitizer.sanitizeLabel(rawName, InputSanitizer.MAX_NAME_LENGTH)
                    .ifBlank { "Bluetooth Audio" }
                val connected = address in snapshot.connectedMacs ||
                    (!snapshot.allProfilesCompleted && isDeviceConnectedFallback(device))
                val cachedPublic = getCachedPublicTelemetry(address)
                val battery = cachedPublic?.batteryLevel ?: readReflectiveBatteryLevel(device)
                DiscoveredAudioHardware(
                    macAddress = address,
                    name = safeName,
                    isConnected = connected,
                    batteryLevel = battery,
                    isCharging = if (connected) cachedPublic?.isCharging else false
                )
            }
            .sortedByDescending { it.isConnected }
    }

    @SuppressLint("MissingPermission")
    fun isLikelyAudioDevice(device: BluetoothDevice): Boolean {
        val btClass = runCatching { device.bluetoothClass }.getOrNull()
        val majorClass = btClass?.majorDeviceClass
        if (btClass != null) {
            if (majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO) return true
            if (btClass.hasService(BluetoothClass.Service.AUDIO)) return true
            if (btClass.hasService(BluetoothClass.Service.RENDER)) return true
            if (majorClass != BluetoothClass.Device.Major.UNCATEGORIZED &&
                majorClass != BluetoothClass.Device.Major.MISC
            ) {
                return false
            }
        }
        val name = runCatching { device.name }.getOrNull().orEmpty()
        if (name.isNotBlank()) {
            val match = BrandIdentifierCatalog.identify(name)
            if (match.isExactCatalogMatch) return true
            if (AUDIO_NAME_WORD_REGEX.containsMatchIn(name)) return true
        }
        return false
    }

    /**
     * Parses HFP vendor-specific headset AT events (Apple +IPHONEACCEV and Plantronics +XEVENT)
     * for both public battery percentage and real dock/charging status.
     */
    fun parseHfpVendorTelemetryEvent(intent: Intent): HfpVendorTelemetry? {
        val command = runCatching {
            intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
        }.getOrNull() ?: return null
        val args = runCatching {
            @Suppress("DEPRECATION")
            intent.getExtras()?.get(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_ARGS) as? Array<*>
        }.getOrNull() ?: return null
        return parseHfpVendorTelemetryArgs(command, args)
    }

    fun parseHfpVendorBatteryEvent(intent: Intent): Int? =
        parseHfpVendorTelemetryEvent(intent)?.batteryLevel

    fun parseHfpVendorBatteryArgs(command: String, args: Array<*>): Int? =
        parseHfpVendorTelemetryArgs(command, args)?.batteryLevel

    fun parseHfpVendorTelemetryArgs(command: String, args: Array<*>): HfpVendorTelemetry? {
        if (command.equals("+IPHONEACCEV", ignoreCase = true)) {
            val ints = args.mapNotNull { arg ->
                when (arg) {
                    is Int -> arg
                    is Number -> arg.toInt()
                    is String -> arg.trim().toIntOrNull()
                    else -> null
                }
            }
            if (ints.size >= 3) {
                val pairCount = ints[0].coerceAtMost((ints.size - 1) / 2)
                var battery: Int? = null
                var charging: Boolean? = null
                for (i in 0 until pairCount) {
                    val key = ints[1 + i * 2]
                    val value = ints[2 + i * 2]
                    when {
                        // Key 1 = battery level (0..9 -> 10%..100%)
                        key == 1 && value in 0..9 -> battery = ((value + 1) * 10).coerceIn(10, 100)
                        // Key 2 = dock / charging state (0 = undocked, 1 = docked/charging)
                        key == 2 && (value == 0 || value == 1) -> charging = (value == 1)
                    }
                }
                if (battery != null || charging != null) {
                    return HfpVendorTelemetry(batteryLevel = battery, isCharging = charging)
                }
            }
        } else if (command.equals("+XEVENT", ignoreCase = true)) {
            // Plantronics / HFP AT+XEVENT=BATTERY,<Level>,<NumberOfLevel>,<MinutesOfTalk>,<IsCharging>
            if (args.size >= 3 && args[0].toString().equals("BATTERY", ignoreCase = true)) {
                val level = args[1].toString().trim().toIntOrNull()
                val numLevels = args[2].toString().trim().toIntOrNull()
                val battery = if (level != null && numLevels != null && numLevels > 1 && level in 0 until numLevels) {
                    ((level * 100) / (numLevels - 1)).coerceIn(0, 100)
                } else {
                    return null
                }
                // args[3] is MinutesOfTalk (not charging); IsCharging is args[4].
                val charging = args.getOrNull(4)?.toString()?.trim()?.lowercase()?.let { flag ->
                    when (flag) {
                        "1", "true", "charging" -> true
                        "0", "false", "discharging" -> false
                        else -> null
                    }
                }
                return HfpVendorTelemetry(batteryLevel = battery, isCharging = charging)
            }
        }
        return null
    }

    /**
     * Best-effort secondary fallback only; callers must prioritize public HFP/BLE GATT/broadcast
     * telemetry because newer Android releases may restrict hidden BluetoothDevice APIs.
     */
    fun readReflectiveBatteryLevel(device: BluetoothDevice): Int? {
        return runCatching {
            val method = device.javaClass.getMethod("getBatteryLevel")
            val level = method.invoke(device) as? Int ?: -1
            level.takeIf { it in 0..100 }
        }.getOrNull()
    }

    fun isDeviceConnected(device: BluetoothDevice): Boolean = isDeviceConnectedFallback(device)

    private fun isDeviceConnectedFallback(device: BluetoothDevice): Boolean {
        return runCatching {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) == true
        }.getOrDefault(false)
    }

    @SuppressLint("MissingPermission")
    suspend fun readBleGattBatteryLevel(context: Context, macAddress: String): Int? {
        if (!hasBluetoothConnectPermission(context)) return null
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress) ?: return null
        val adapter = getAdapter(context) ?: return null
        if (!isBluetoothEnabled(context)) return null
        val remote = runCatching { adapter.getRemoteDevice(validMac) }.getOrNull() ?: return null
        val deviceType = runCatching { remote.type }.getOrDefault(BluetoothDevice.DEVICE_TYPE_UNKNOWN)
        if (deviceType == BluetoothDevice.DEVICE_TYPE_CLASSIC) return null

        return withTimeoutOrNull(4_500L) {
            gattSemaphore.withPermit {
                suspendCancellableCoroutine { continuation ->
                    val gattRef = AtomicReference<BluetoothGatt?>(null)
                    val completed = AtomicBoolean(false)

                    fun closeGattSafely() {
                        val gatt = gattRef.getAndSet(null) ?: return
                        runCatching { gatt.disconnect() }
                        runCatching { gatt.close() }
                    }

                    fun finish(value: Int?) {
                        if (!completed.compareAndSet(false, true)) return
                        closeGattSafely()
                        if (value != null) {
                            recordPublicTelemetry(validMac, batteryLevel = value)
                        }
                        if (continuation.isActive) continuation.resume(value)
                    }

                    val callback = object : BluetoothGattCallback() {
                        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                            if (status != BluetoothGatt.GATT_SUCCESS) {
                                finish(null)
                                return
                            }
                            if (newState == BluetoothProfile.STATE_CONNECTED) {
                                val started = runCatching { gatt.discoverServices() }.getOrDefault(false)
                                if (!started) finish(null)
                            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                                finish(null)
                            }
                        }

                        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                            if (status != BluetoothGatt.GATT_SUCCESS) {
                                finish(null)
                                return
                            }
                            val batteryChar = runCatching {
                                gatt.getService(BATTERY_SERVICE_UUID)
                                    ?.getCharacteristic(BATTERY_LEVEL_CHAR_UUID)
                            }.getOrNull()
                            if (batteryChar == null) {
                                finish(null)
                                return
                            }
                            val initiated = runCatching { gatt.readCharacteristic(batteryChar) }.getOrDefault(false)
                            if (!initiated) finish(null)
                        }

                        override fun onCharacteristicRead(
                            gatt: BluetoothGatt,
                            characteristic: BluetoothGattCharacteristic,
                            value: ByteArray,
                            status: Int
                        ) {
                            val level = if (status == BluetoothGatt.GATT_SUCCESS && value.isNotEmpty()) {
                                (value[0].toInt() and 0xFF).takeIf { it in 0..100 }
                            } else {
                                null
                            }
                            finish(level)
                        }

                        @Deprecated("Deprecated in API 33")
                        override fun onCharacteristicRead(
                            gatt: BluetoothGatt,
                            characteristic: BluetoothGattCharacteristic,
                            status: Int
                        ) {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                @Suppress("DEPRECATION")
                                val raw = characteristic.value
                                val level = if (status == BluetoothGatt.GATT_SUCCESS && raw != null && raw.isNotEmpty()) {
                                    (raw[0].toInt() and 0xFF).takeIf { it in 0..100 }
                                } else {
                                    null
                                }
                                finish(level)
                            }
                        }
                    }

                    val connectedGatt = runCatching {
                        remote.connectGatt(context.applicationContext, false, callback, BluetoothDevice.TRANSPORT_LE)
                    }.getOrNull()

                    if (connectedGatt == null) {
                        finish(null)
                    } else {
                        gattRef.set(connectedGatt)
                        if (completed.get()) {
                            closeGattSafely()
                        }
                    }

                    continuation.invokeOnCancellation {
                        completed.set(true)
                        closeGattSafely()
                    }
                }
            }
        }
    }
}
