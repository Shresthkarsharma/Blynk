package com.example.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.annotation.VisibleForTesting
import com.example.data.db.DeviceRepository
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceProfile
import com.example.data.prefs.AppPreferences
import com.example.notifications.AuraPodNotifier
import com.example.security.CooldownLimiter
import com.example.security.InputSanitizer
import com.example.ui.popup.FloatingOverlayWindowManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class BluetoothEventReceiver : BroadcastReceiver() {

    companion object {
        private const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"
        const val ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED =
            "android.bluetooth.action.LE_AUDIO_CONNECTION_STATE_CHANGED"

        private const val ACL_DISCONNECT_SETTLE_MS = 180L
        private const val PROFILE_DISCONNECT_SETTLE_MS = 220L

        private val STANDARD_ACTIONS = setOf(
            BluetoothDevice.ACTION_ACL_CONNECTED,
            BluetoothDevice.ACTION_ACL_DISCONNECTED,
            BluetoothDevice.ACTION_BOND_STATE_CHANGED,
            ACTION_BATTERY_LEVEL_CHANGED,
            BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothAdapter.ACTION_STATE_CHANGED,
            BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
            BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
            ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED
        )

        private val ALLOWED_ACTIONS = STANDARD_ACTIONS + BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT

        fun createStandardIntentFilter(): IntentFilter = IntentFilter().apply {
            STANDARD_ACTIONS.forEach { addAction(it) }
        }

        fun createVendorHeadsetIntentFilter(): IntentFilter = IntentFilter().apply {
            addAction(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT)
            addCategory(BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY + ".76") // Apple
            addCategory(BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY + ".85") // Plantronics
        }

        fun createIntentFilter(): IntentFilter = createStandardIntentFilter()

        private val eventLimiter = CooldownLimiter(defaultCooldownMs = 1_200L)
        private val popupLimiter = CooldownLimiter(defaultCooldownMs = 4_500L)

        @VisibleForTesting
        internal var bondCheckRetryDelayMs: Long = 250L
    }

    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in ALLOWED_ACTIONS) return
        if (!BluetoothBatteryReader.hasBluetoothConnectPermission(context)) return

        val appContext = context.applicationContext

        if (action == BluetoothAdapter.ACTION_STATE_CHANGED) {
            val adapterState = runCatching {
                intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
            }.getOrDefault(BluetoothAdapter.ERROR)
            if (adapterState == BluetoothAdapter.STATE_TURNING_OFF || adapterState == BluetoothAdapter.STATE_OFF) {
                if (!eventLimiter.tryAcquire("adapter:off", cooldownMs = 1_500L)) return
                handleBluetoothAdapterTurnedOff(appContext)
            }
            return
        }

        val device: BluetoothDevice = extractBluetoothDeviceSafely(intent) ?: return
        val mac = InputSanitizer.sanitizeMacAddress(runCatching { device.address }.getOrNull()) ?: return

        val isBondStateChanged = action == BluetoothDevice.ACTION_BOND_STATE_CHANGED
        val bondState = if (isBondStateChanged) {
            runCatching {
                intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
            }.getOrDefault(BluetoothDevice.ERROR)
        } else {
            BluetoothDevice.ERROR
        }
        val isNewlyBonded = isBondStateChanged && bondState == BluetoothDevice.BOND_BONDED
        if (isBondStateChanged && !isNewlyBonded) return

        val isProfileStateAction = action == BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED ||
            action == BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED ||
            action == BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED ||
            action == ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED
        val profileState = if (isProfileStateAction) {
            runCatching {
                if (action == BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED) {
                    intent.getIntExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, -1)
                } else {
                    intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1)
                }
            }.getOrDefault(-1)
        } else {
            -1
        }
        if (isProfileStateAction) {
            val isConnectedEvent = profileState == BluetoothProfile.STATE_CONNECTED ||
                profileState == BluetoothAdapter.STATE_CONNECTED
            val isDisconnectedEvent = profileState == BluetoothProfile.STATE_DISCONNECTED ||
                profileState == BluetoothAdapter.STATE_DISCONNECTED
            // Ignore transitional CONNECTING / DISCONNECTING broadcasts so they never consume the cooldown slot.
            if (!isConnectedEvent && !isDisconnectedEvent) return
        }

        val eventStateKey = when {
            isBondStateChanged -> bondState.toString()
            isProfileStateAction -> profileState.toString()
            action == BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                runCatching {
                    intent.getStringExtra(BluetoothHeadset.EXTRA_VENDOR_SPECIFIC_HEADSET_EVENT_CMD)
                }.getOrNull().orEmpty()
            }
            else -> ""
        }
        val cooldownKey = if (eventStateKey.isNotEmpty()) "$mac:$action:$eventStateKey" else "$mac:$action"

        if (!isNewlyBonded && !BluetoothBatteryReader.isBondedDevice(context, mac)) return

        val isLikelyAudio = BluetoothBatteryReader.isLikelyAudioDevice(device)
        val rawName = runCatching { device.name }.getOrNull()
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(8_000L) {
                    if (!isBondedAfterEvent(appContext, mac)) return@withTimeoutOrNull
                    if (!eventLimiter.tryAcquire(cooldownKey)) return@withTimeoutOrNull
                    val repo = DeviceRepository.getInstance(appContext)
                    val savedSnapshot = repo.getSnapshot()
                    val decision = BluetoothDeviceTriggerFilter.evaluate(
                        macAddress = mac,
                        deviceName = rawName,
                        isLikelyAudioDevice = isLikelyAudio,
                        savedDevices = savedSnapshot,
                        specificDevicesOnly = AppPreferences.isAutoPopupSpecificDevicesOnly(appContext)
                    )
                    if (!decision.shouldTrackEvent) return@withTimeoutOrNull

                    val name = InputSanitizer.sanitizeLabel(rawName, InputSanitizer.MAX_NAME_LENGTH)
                        .ifBlank { decision.matchedProfile?.name ?: "Bluetooth Audio" }

                    when (action) {
                        BluetoothDevice.ACTION_BOND_STATE_CHANGED -> {
                            if (isNewlyBonded) {
                                BluetoothMonitorService.ensureRunning(appContext, fromExemptContext = false)
                                val cached = BluetoothBatteryReader.getCachedPublicTelemetry(mac)
                                val instantBattery = cached?.batteryLevel
                                    ?: BluetoothBatteryReader.readReflectiveBatteryLevel(device)
                                val saved = repo.upsertFromBluetooth(
                                    macAddress = mac,
                                    rawName = name,
                                    connectionStatus = ConnectionStatus.PAIRING,
                                    batteryLevel = instantBattery,
                                    isCharging = cached?.isCharging
                                )
                                if (decision.shouldTriggerPopup) {
                                    surfacePopup(appContext, saved, PopupTriggerReason.PAIRING)
                                }
                                if (instantBattery == null) {
                                    fetchLateBatteryAndUpdate(appContext, repo, device, mac, name, ConnectionStatus.PAIRING)
                                }
                            }
                        }

                        BluetoothDevice.ACTION_ACL_CONNECTED -> {
                            BluetoothMonitorService.ensureRunning(appContext, fromExemptContext = false)
                            val cached = BluetoothBatteryReader.getCachedPublicTelemetry(mac)
                            val initialBattery = cached?.batteryLevel
                                ?: BluetoothBatteryReader.readReflectiveBatteryLevel(device)
                            val saved = repo.upsertFromBluetooth(
                                macAddress = mac,
                                rawName = name,
                                connectionStatus = ConnectionStatus.CONNECTED,
                                batteryLevel = initialBattery,
                                isCharging = cached?.isCharging
                            )
                            val lowTriggered = AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repo, saved)
                            if (!lowTriggered && decision.shouldTriggerPopup) {
                                surfacePopup(appContext, saved, PopupTriggerReason.CONNECTED)
                            }
                            if (initialBattery == null) {
                                fetchLateBatteryAndUpdate(appContext, repo, device, mac, name, ConnectionStatus.CONNECTED)
                            }
                        }

                        BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED,
                        BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED,
                        BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED,
                        ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED -> {
                            val isConnectedEvent = profileState == BluetoothProfile.STATE_CONNECTED ||
                                profileState == BluetoothAdapter.STATE_CONNECTED
                            val isDisconnectedEvent = profileState == BluetoothProfile.STATE_DISCONNECTED ||
                                profileState == BluetoothAdapter.STATE_DISCONNECTED

                            if (isConnectedEvent) {
                                BluetoothMonitorService.ensureRunning(appContext, fromExemptContext = false)
                                val cached = BluetoothBatteryReader.getCachedPublicTelemetry(mac)
                                val instantBattery = cached?.batteryLevel
                                    ?: BluetoothBatteryReader.readReflectiveBatteryLevel(device)
                                val saved = repo.upsertFromBluetooth(
                                    macAddress = mac,
                                    rawName = name,
                                    connectionStatus = ConnectionStatus.CONNECTED,
                                    batteryLevel = instantBattery,
                                    isCharging = cached?.isCharging
                                )
                                val lowTriggered = AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repo, saved)
                                if (!lowTriggered && decision.shouldTriggerPopup) {
                                    surfacePopup(appContext, saved, PopupTriggerReason.CONNECTED)
                                }
                                if (instantBattery == null) {
                                    fetchLateBatteryAndUpdate(appContext, repo, device, mac, name, ConnectionStatus.CONNECTED)
                                }
                            } else if (isDisconnectedEvent) {
                                // Allow paired A2DP + HFP profile teardowns to finish before checking live proxies.
                                delay(PROFILE_DISCONNECT_SETTLE_MS)
                                val btOff = !BluetoothBatteryReader.isBluetoothEnabled(appContext)
                                val snapshot = if (btOff) {
                                    ProfileConnectionSnapshot(emptySet(), allProfilesCompleted = true)
                                } else {
                                    BluetoothBatteryReader.getConnectedProfileSnapshot(appContext)
                                }
                                val profilesReliable = btOff ||
                                    snapshot.coreAudioProfilesCompleted ||
                                    action == BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED ||
                                    action == ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED
                                val stillConnected = !btOff && (
                                    mac in snapshot.connectedMacs ||
                                        (!profilesReliable && BluetoothBatteryReader.isDeviceConnected(device))
                                    )
                                if (!stillConnected && profilesReliable) {
                                    handleConfirmedDisconnect(
                                        appContext = appContext,
                                        repo = repo,
                                        mac = mac,
                                        name = name,
                                        previousProfile = decision.matchedProfile,
                                        shouldTriggerPopup = decision.shouldTriggerPopup
                                    )
                                }
                            }
                        }

                        BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                            // Classic ACL link teardown precedes profile proxy updates by ~100-200ms on many OEMs.
                            delay(ACL_DISCONNECT_SETTLE_MS)
                            val btOff = !BluetoothBatteryReader.isBluetoothEnabled(appContext)
                            val snapshot = if (btOff) {
                                ProfileConnectionSnapshot(emptySet(), allProfilesCompleted = true)
                            } else {
                                BluetoothBatteryReader.getConnectedProfileSnapshot(appContext)
                            }
                            val profilesReliable = btOff || snapshot.coreAudioProfilesCompleted
                            val stillConnected = !btOff && (
                                mac in snapshot.connectedMacs ||
                                    (!profilesReliable && BluetoothBatteryReader.isDeviceConnected(device))
                                )
                            if (!stillConnected && profilesReliable) {
                                handleConfirmedDisconnect(
                                    appContext = appContext,
                                    repo = repo,
                                    mac = mac,
                                    name = name,
                                    previousProfile = decision.matchedProfile,
                                    shouldTriggerPopup = decision.shouldTriggerPopup
                                )
                            }
                        }

                        BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT -> {
                            val telemetry = BluetoothBatteryReader.parseHfpVendorTelemetryEvent(intent)
                            if (telemetry != null) {
                                BluetoothBatteryReader.recordPublicTelemetry(
                                    macAddress = mac,
                                    batteryLevel = telemetry.batteryLevel,
                                    isCharging = telemetry.isCharging
                                )
                                val saved = repo.upsertFromBluetooth(
                                    macAddress = mac,
                                    rawName = name,
                                    connectionStatus = ConnectionStatus.CONNECTED,
                                    batteryLevel = telemetry.batteryLevel,
                                    isCharging = telemetry.isCharging
                                )
                                AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repo, saved)
                            }
                        }

                        ACTION_BATTERY_LEVEL_CHANGED -> {
                            val extraLevel = runCatching {
                                intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                            }.getOrDefault(-1)
                            val level = extraLevel.takeIf { it in 0..100 }
                                ?: BluetoothBatteryReader.readReflectiveBatteryLevel(device)
                            if (level != null) {
                                BluetoothBatteryReader.recordPublicTelemetry(macAddress = mac, batteryLevel = level)
                                val snapshot = BluetoothBatteryReader.getConnectedProfileSnapshot(appContext)
                                val isConnected = mac in snapshot.connectedMacs ||
                                    (!snapshot.coreAudioProfilesCompleted && BluetoothBatteryReader.isDeviceConnected(device))
                                val saved = repo.upsertFromBluetooth(
                                    macAddress = mac,
                                    rawName = name,
                                    connectionStatus = if (isConnected) {
                                        ConnectionStatus.CONNECTED
                                    } else {
                                        ConnectionStatus.DISCONNECTED
                                    },
                                    batteryLevel = level,
                                    isCharging = if (isConnected) null else false
                                )
                                AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repo, saved)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Prevent background receiver crashes on malformed system state or transient DB errors.
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private fun handleBluetoothAdapterTurnedOff(appContext: Context) {
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(5_000L) {
                    val repo = DeviceRepository.getInstance(appContext)
                    val activeDevices = repo.getSnapshot()
                        .filter {
                            !it.macAddress.isNullOrBlank() &&
                                (it.connectionStatus == ConnectionStatus.CONNECTED ||
                                    it.connectionStatus == ConnectionStatus.PAIRING)
                        }
                    if (activeDevices.isEmpty()) return@withTimeoutOrNull

                    var primaryDisconnected: DeviceProfile? = null
                    activeDevices.forEach { device ->
                        val mac = device.macAddress ?: return@forEach
                        BluetoothBatteryReader.clearPublicChargingOnDisconnect(mac)
                        val updated = repo.upsertFromBluetooth(
                            macAddress = mac,
                            rawName = device.name,
                            connectionStatus = ConnectionStatus.DISCONNECTED,
                            isCharging = false
                        )
                        if (primaryDisconnected == null && updated.autoPopupEnabled) {
                            primaryDisconnected = updated
                        }
                    }
                    primaryDisconnected?.let { target ->
                        surfacePopup(appContext, target, PopupTriggerReason.DISCONNECTED)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Ignore transient errors when Bluetooth radio powers down.
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private suspend fun handleConfirmedDisconnect(
        appContext: Context,
        repo: DeviceRepository,
        mac: String,
        name: String,
        previousProfile: DeviceProfile?,
        shouldTriggerPopup: Boolean
    ) {
        val wasRecentlyDisconnected = previousProfile != null &&
            previousProfile.connectionStatus == ConnectionStatus.DISCONNECTED &&
            (System.currentTimeMillis() - previousProfile.lastSyncedAt) < 5_000L

        BluetoothBatteryReader.clearPublicChargingOnDisconnect(mac)
        val saved = repo.upsertFromBluetooth(
            macAddress = mac,
            rawName = name,
            connectionStatus = ConnectionStatus.DISCONNECTED,
            isCharging = false
        )
        if (shouldTriggerPopup && !wasRecentlyDisconnected) {
            surfacePopup(appContext, saved, PopupTriggerReason.DISCONNECTED)
        }
    }

    private suspend fun fetchLateBatteryAndUpdate(
        context: Context,
        repo: DeviceRepository,
        device: BluetoothDevice,
        mac: String,
        name: String,
        status: ConnectionStatus
    ) {
        val lateBattery = BluetoothBatteryReader.readBleGattBatteryLevel(context, mac)
            ?: BluetoothBatteryReader.getCachedPublicTelemetry(mac)?.batteryLevel
            ?: BluetoothBatteryReader.readReflectiveBatteryLevel(device)
        if (lateBattery != null) {
            // Re-check current stored status so a disconnect during async GATT polling is never overwritten.
            val currentStatus = repo.getByMac(mac)?.connectionStatus ?: status
            val effectiveStatus = if (!BluetoothBatteryReader.isBluetoothEnabled(context)) {
                ConnectionStatus.DISCONNECTED
            } else {
                currentStatus
            }
            val updated = repo.upsertFromBluetooth(
                macAddress = mac,
                rawName = name,
                connectionStatus = effectiveStatus,
                batteryLevel = lateBattery
            )
            AuraPodNotifier.evaluateLowBatteryAndNotify(context, repo, updated)
        }
    }

    private fun surfacePopup(
        context: Context,
        device: DeviceProfile,
        reason: PopupTriggerReason
    ) {
        if (!device.autoPopupEnabled) return
        if (!popupLimiter.tryAcquire("popup:${device.id}:${reason.name}")) return
        // Clear opposite-direction cooldown so rapid connect -> disconnect -> reconnect always pops up cleanly.
        when (reason) {
            PopupTriggerReason.CONNECTED,
            PopupTriggerReason.PAIRING -> {
                popupLimiter.clearKey("popup:${device.id}:${PopupTriggerReason.DISCONNECTED.name}")
            }
            PopupTriggerReason.DISCONNECTED -> {
                popupLimiter.clearKey("popup:${device.id}:${PopupTriggerReason.CONNECTED.name}")
                popupLimiter.clearKey("popup:${device.id}:${PopupTriggerReason.PAIRING.name}")
            }
            PopupTriggerReason.LOW_BATTERY -> Unit
        }
        FloatingOverlayWindowManager.surfacePopupCard(
            context = context,
            deviceId = device.id,
            reason = reason,
            initialDevice = device
        )
    }

    private fun extractBluetoothDeviceSafely(intent: Intent): BluetoothDevice? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }.getOrNull()

    internal suspend fun isBondedAfterEvent(
        context: Context,
        mac: String,
        retries: Int = 5,
        retryDelayMs: Long = bondCheckRetryDelayMs
    ): Boolean {
        repeat(retries) { attempt ->
            if (BluetoothBatteryReader.isBondedDevice(context, mac)) return true
            if (attempt < retries - 1 && retryDelayMs > 0L) {
                delay(retryDelayMs)
            }
        }
        return false
    }
}
