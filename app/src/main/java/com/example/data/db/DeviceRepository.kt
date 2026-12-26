package com.example.data.db

import android.content.Context
import com.example.bluetooth.BluetoothBatteryReader
import com.example.data.catalog.BrandIdentifierCatalog
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.data.model.PopupCardLook
import com.example.notifications.AuraPodNotifier
import com.example.security.InputSanitizer
import com.example.ui.DevicePhotoStorage
import com.example.widget.AuraPodWidgetProvider
import kotlinx.coroutines.flow.Flow

data class BatteryRefreshResult(
    val updatedDevice: DeviceProfile?,
    val batteryLevel: Int?
)

class DeviceRepository(
    context: Context,
    private val deviceDao: DeviceDao,
    private val gifAnimationDao: GifAnimationDao
) {
    private val appContext = context.applicationContext

    val devices: Flow<List<DeviceProfile>> = deviceDao.observeAllDevices()
    val gifLibrary: Flow<List<GifAnimationAsset>> = gifAnimationDao.observeAll()

    fun observeById(id: Long): Flow<DeviceProfile?> = deviceDao.observeDeviceById(id)

    suspend fun getSnapshot(): List<DeviceProfile> = deviceDao.getAllDevicesSnapshot()

    suspend fun getGifLibrarySnapshot(): List<GifAnimationAsset> = gifAnimationDao.getAllSnapshot()

    suspend fun getById(id: Long): DeviceProfile? = deviceDao.getDeviceById(id)

    suspend fun getByMac(mac: String): DeviceProfile? {
        val validMac = InputSanitizer.sanitizeMacAddress(mac) ?: return null
        return deviceDao.getDeviceByMac(validMac)
    }

    suspend fun saveDevice(device: DeviceProfile): Long {
        val validMac = InputSanitizer.sanitizeMacAddress(device.macAddress)
        val sanitized = device.copy(
            macAddress = validMac,
            name = InputSanitizer.sanitizeLabel(device.name, InputSanitizer.MAX_NAME_LENGTH)
                .ifBlank { "Headphones" },
            brand = InputSanitizer.sanitizeLabel(device.brand, InputSanitizer.MAX_BRAND_LENGTH)
                .ifBlank { "Audio" },
            modelTag = InputSanitizer.sanitizeLabel(device.modelTag, InputSanitizer.MAX_MODEL_TAG_LENGTH),
            customPhotoUri = InputSanitizer.sanitizePhotoUri(device.customPhotoUri, appContext.filesDir),
            glowIntensity = InputSanitizer.clampGlow(device.glowIntensity),
            cardLookName = PopupCardLook.entries.firstOrNull { it.name == device.cardLookName }?.name
                ?: PopupCardLook.CLEAN_SHEET.name,
            primaryBattery = InputSanitizer.clampBattery(device.primaryBattery),
            leftBattery = InputSanitizer.clampBattery(device.leftBattery),
            rightBattery = InputSanitizer.clampBattery(device.rightBattery),
            caseBattery = InputSanitizer.clampBattery(device.caseBattery),
            lowBatteryThreshold = InputSanitizer.clampThreshold(device.lowBatteryThreshold)
        )

        val savedId = deviceDao.saveDeviceSafely(sanitized)
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
        return savedId
    }

    suspend fun upsertFromBluetooth(
        macAddress: String,
        rawName: String,
        connectionStatus: ConnectionStatus,
        batteryLevel: Int? = null,
        leftBattery: Int? = null,
        rightBattery: Int? = null,
        caseBattery: Int? = null,
        isCharging: Boolean? = null,
        batteryUpdatedAtMs: Long? = null
    ): DeviceProfile {
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress)
            ?: throw IllegalArgumentException("Invalid Bluetooth MAC address")
        val safeName = InputSanitizer.sanitizeLabel(rawName, InputSanitizer.MAX_NAME_LENGTH)
        val safePrimary = InputSanitizer.clampBattery(batteryLevel)
        val safeLeft = InputSanitizer.clampBattery(leftBattery)
        val safeRight = InputSanitizer.clampBattery(rightBattery)
        val safeCase = InputSanitizer.clampBattery(caseBattery)
        val now = System.currentTimeMillis()
        val hasFreshBattery = safePrimary != null || safeLeft != null || safeRight != null || safeCase != null

        // Link an unbound manually-created device profile by name if this MAC isn't stored yet.
        val existingByMac = deviceDao.getDeviceByMac(validMac)
        if (existingByMac == null && safeName.isNotBlank()) {
            val unboundMatch = deviceDao.findUnboundDeviceByName(safeName)
            if (unboundMatch != null) {
                runCatching { deviceDao.bindMacToDevice(unboundMatch.id, validMac) }
            }
        }

        // Pre-query matching library GIF outside the transaction for new Bluetooth model discovery.
        val matchedGifUri = if (deviceDao.getDeviceByMac(validMac) == null && safeName.isNotBlank()) {
            gifAnimationDao.getAllSnapshot()
                .firstOrNull { it.matchesModel(safeName) }
                ?.fileUri
                ?.let { InputSanitizer.sanitizePhotoUri(it, appContext.filesDir) }
        } else {
            null
        }

        val resolvedNewCharging = if (connectionStatus == ConnectionStatus.DISCONNECTED) {
            false
        } else {
            isCharging ?: false
        }

        val result = deviceDao.upsertBluetoothDevice(
            macAddress = validMac,
            newProfileBuilder = {
                val match = BrandIdentifierCatalog.identify(safeName)
                DeviceProfile(
                    macAddress = validMac,
                    name = safeName.ifBlank { "${match.brand} ${match.modelTag}" }.take(InputSanitizer.MAX_NAME_LENGTH),
                    brand = InputSanitizer.sanitizeLabel(match.brand, InputSanitizer.MAX_BRAND_LENGTH),
                    modelTag = InputSanitizer.sanitizeLabel(match.modelTag, InputSanitizer.MAX_MODEL_TAG_LENGTH),
                    formFactorName = match.formFactor.name,
                    customPhotoUri = matchedGifUri,
                    accentColorArgb = match.suggestedAccentArgb,
                    supportsDualBuds = match.supportsDualBuds,
                    primaryBattery = safePrimary,
                    leftBattery = safeLeft,
                    rightBattery = safeRight,
                    caseBattery = safeCase,
                    isCharging = resolvedNewCharging,
                    connectionStatusName = connectionStatus.name,
                    isManualEntry = false,
                    lastSyncedAt = now,
                    batteryUpdatedAt = if (hasFreshBattery) (batteryUpdatedAtMs ?: now) else null
                )
            },
            resolvedNameFor = { existing ->
                if (existing.isManualEntry) existing.name else safeName.ifBlank { existing.name }
            },
            connectionStatusName = connectionStatus.name,
            primaryBattery = safePrimary,
            leftBattery = safeLeft,
            rightBattery = safeRight,
            caseBattery = safeCase,
            isCharging = isCharging,
            batteryUpdatedAtMs = batteryUpdatedAtMs,
            nowMs = now
        )
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
        return result
    }

    /**
     * Shared battery refresh path used by both ViewModel and PopupCardActivity.
     * Queries public Bluetooth profile state, cached HFP/broadcast telemetry, and BLE GATT Battery Service.
     */
    suspend fun refreshLiveBattery(device: DeviceProfile): BatteryRefreshResult {
        val mac = InputSanitizer.sanitizeMacAddress(device.macAddress)
            ?: return BatteryRefreshResult(null, null)
        if (!BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)) {
            return BatteryRefreshResult(null, null)
        }

        val bondedMatch = BluetoothBatteryReader.getBondedAudioDevices(appContext)
            .firstOrNull { it.macAddress.equals(mac, ignoreCase = true) }
        val connected = bondedMatch?.isConnected == true
        val publicCached = if (connected) BluetoothBatteryReader.getCachedPublicTelemetry(mac) else null
        val freshBattery = if (connected) {
            bondedMatch.batteryLevel
                ?: BluetoothBatteryReader.readBleGattBatteryLevel(appContext, mac)
        } else {
            null
        }
        val battery = freshBattery ?: publicCached?.batteryLevel
        val batteryTimestampMs = when {
            freshBattery != null -> System.currentTimeMillis()
            publicCached?.batteryLevel != null -> publicCached.updatedAtMs
            else -> null
        }
        val charging = if (connected) (publicCached?.isCharging ?: bondedMatch.isCharging) else false

        val status = if (bondedMatch != null) {
            if (connected) ConnectionStatus.CONNECTED else ConnectionStatus.DISCONNECTED
        } else {
            device.connectionStatus
        }

        val hasNewerBatteryTimestamp = batteryTimestampMs != null &&
            (device.batteryUpdatedAt == null || batteryTimestampMs > device.batteryUpdatedAt)
        val shouldPersist = freshBattery != null ||
            status != device.connectionStatus ||
            (charging != null && charging != device.isCharging) ||
            (publicCached?.batteryLevel != null && hasNewerBatteryTimestamp)

        val updated = if (shouldPersist) {
            upsertFromBluetooth(
                macAddress = mac,
                rawName = device.name,
                connectionStatus = status,
                batteryLevel = if (freshBattery != null || hasNewerBatteryTimestamp) battery else null,
                isCharging = charging,
                batteryUpdatedAtMs = batteryTimestampMs
            ).also { saved ->
                if (freshBattery != null || hasNewerBatteryTimestamp) {
                    AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, this, saved)
                }
            }
        } else {
            device
        }

        return BatteryRefreshResult(updatedDevice = updated, batteryLevel = battery)
    }

    suspend fun markLowBatteryAlertDispatched(deviceId: Long, dispatched: Boolean) {
        deviceDao.updateLowBatteryAlertDispatched(deviceId, dispatched)
    }

    suspend fun updateConnectionStatus(deviceId: Long, status: ConnectionStatus) {
        deviceDao.updateConnectionStatus(deviceId, status.name, System.currentTimeMillis())
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
    }

    suspend fun updateTheme(
        deviceId: Long,
        accentArgb: Long,
        glowIntensity: Float,
        cardLookName: String
    ) {
        val safeLook = PopupCardLook.entries.firstOrNull { it.name == cardLookName }?.name
            ?: PopupCardLook.CLEAN_SHEET.name
        deviceDao.updateDeviceTheme(
            id = deviceId,
            accentArgb = accentArgb,
            glowIntensity = InputSanitizer.clampGlow(glowIntensity),
            cardLookName = safeLook
        )
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
    }

    suspend fun updateDeviceMedia(deviceId: Long, mediaUri: String?) {
        val sanitized = mediaUri?.let { InputSanitizer.sanitizePhotoUri(it, appContext.filesDir) }
        deviceDao.updateDeviceMedia(deviceId, sanitized)
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
    }

    suspend fun saveGifAsset(
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor,
        fileUri: String,
        fileSizeBytes: Long
    ): GifAnimationAsset {
        val safeUri = InputSanitizer.sanitizePhotoUri(fileUri, appContext.filesDir)
            ?: throw IllegalArgumentException("Invalid GIF file URI")
        val asset = GifAnimationAsset(
            title = InputSanitizer.sanitizeLabel(title, InputSanitizer.MAX_NAME_LENGTH).ifBlank { "Model Animation" },
            modelKeyword = InputSanitizer.sanitizeLabel(modelKeyword, InputSanitizer.MAX_MODEL_TAG_LENGTH),
            formFactorName = formFactor.name,
            fileUri = safeUri,
            fileSizeBytes = fileSizeBytes.coerceAtLeast(0L),
            createdAt = System.currentTimeMillis()
        )
        val id = gifAnimationDao.insert(asset)
        return asset.copy(id = id)
    }

    suspend fun updateGifAssetMetadata(
        id: Long,
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor
    ) {
        gifAnimationDao.updateMetadata(
            id = id,
            title = InputSanitizer.sanitizeLabel(title, InputSanitizer.MAX_NAME_LENGTH).ifBlank { "Model Animation" },
            modelKeyword = InputSanitizer.sanitizeLabel(modelKeyword, InputSanitizer.MAX_MODEL_TAG_LENGTH),
            formFactorName = formFactor.name
        )
    }

    suspend fun deleteGifAsset(id: Long): GifAnimationAsset? {
        val existing = gifAnimationDao.getById(id) ?: return null
        deviceDao.clearMediaUriReferences(existing.fileUri)
        gifAnimationDao.deleteById(id)
        // Only remove the underlying local vault file once no other GIF library entry references it.
        if (gifAnimationDao.countByFileUri(existing.fileUri) == 0) {
            GifLibraryStorage.deleteInternalGif(appContext, existing.fileUri)
        }
        AuraPodWidgetProvider.requestWidgetUpdate(appContext)
        return existing
    }

    /**
     * Automatically copies any legacy external `content://` GIFs or photos into app-private
     * local storage (`filesDir/gif_library` or `filesDir/device_photos`) so deleting files from
     * device storage never removes them from Blynk.
     */
    suspend fun migrateExternalMediaToLocalVault(): Int {
        var migratedCount = 0
        gifAnimationDao.getAllSnapshot().forEach { asset ->
            if (!GifLibraryStorage.isStoredLocallyInApp(appContext, asset.fileUri)) {
                val vaulted = GifLibraryStorage.ensureStoredLocally(appContext, asset.fileUri)
                if (vaulted != null && vaulted.fileUri != asset.fileUri) {
                    gifAnimationDao.updateStorageLocation(asset.id, vaulted.fileUri, vaulted.sizeBytes)
                    migratedCount++
                }
            }
        }
        deviceDao.getAllDevicesSnapshot().forEach { device ->
            val currentUri = device.customPhotoUri ?: return@forEach
            if (currentUri.startsWith("content://", ignoreCase = true)) {
                val localCopy = DevicePhotoStorage.copyPhotoIfNeeded(appContext, currentUri)
                if (localCopy != null && localCopy != currentUri) {
                    deviceDao.updateDeviceMedia(device.id, localCopy)
                    migratedCount++
                }
            }
        }
        if (migratedCount > 0) {
            AuraPodWidgetProvider.requestWidgetUpdate(appContext)
        }
        return migratedCount
    }

    suspend fun updateAlertSettings(deviceId: Long, enabled: Boolean, threshold: Int) {
        deviceDao.updateAlertSettings(deviceId, enabled, InputSanitizer.clampThreshold(threshold))
    }

    suspend fun updateAutoPopupEnabled(deviceId: Long, enabled: Boolean) {
        deviceDao.updateAutoPopupEnabled(deviceId, enabled)
    }

    suspend fun deleteDevice(deviceId: Long) {
        deviceDao.deleteDeviceById(deviceId)
        AuraPodWidgetProvider.requestWidgetUpdate(appContext, force = true)
    }

    suspend fun restoreDevice(device: DeviceProfile): Long {
        val insertedId = deviceDao.insertDevice(device)
        AuraPodWidgetProvider.requestWidgetUpdate(appContext, force = true)
        return insertedId
    }

    companion object {
        @Volatile
        private var instance: DeviceRepository? = null

        fun getInstance(context: Context): DeviceRepository {
            return instance ?: synchronized(this) {
                val db = AuraPodDatabase.getInstance(context.applicationContext)
                instance ?: DeviceRepository(
                    context = context.applicationContext,
                    deviceDao = db.deviceDao(),
                    gifAnimationDao = db.gifAnimationDao()
                ).also { instance = it }
            }
        }
    }
}
