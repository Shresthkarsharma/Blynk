package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.bluetooth.BluetoothBatteryReader
import com.example.bluetooth.BluetoothDeviceTriggerFilter
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.BluetoothEventReceiver
import com.example.bluetooth.BluetoothMonitorService
import com.example.bluetooth.DiscoveredAudioHardware
import com.example.bluetooth.PopupTriggerReason
import com.example.data.catalog.BrandIdentifierCatalog
import com.example.data.db.DeviceRepository
import com.example.data.db.GifImportResult
import com.example.data.db.GifLibraryStorage
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.data.model.PopupCardLook
import com.example.data.prefs.AppPreferences
import com.example.notifications.AuraPodNotifier
import com.example.security.CooldownLimiter
import com.example.security.InputSanitizer
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.ui.popup.FloatingOverlayWindowManager
import com.example.widget.AuraPodWidgetProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class AuraPodViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val repository = DeviceRepository.getInstance(appContext)

    private val _uiState = MutableStateFlow(
        AuraPodUiState(
            ambientLightAdaptationEnabled = AppPreferences.isAmbientLightEnabled(appContext),
            wakeScreenOnConnectEnabled = AppPreferences.isWakeScreenOnConnectEnabled(appContext),
            autoPopupSpecificDevicesOnly = AppPreferences.isAutoPopupSpecificDevicesOnly(appContext)
        )
    )
    val uiState: StateFlow<AuraPodUiState> = _uiState.asStateFlow()

    // Lifecycle-scoped ambient light flow: automatically unregisters hardware sensor when UI is backgrounded.
    val ambientLightState: StateFlow<AmbientLightState> = AmbientLightAdapter
        .observeAmbientLight(appContext)
        .catch { emit(AmbientLightAdapter.computeState(80f, isSensorAvailable = false)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = AmbientLightState()
        )

    private val actionLimiter = CooldownLimiter(defaultCooldownMs = 900L)
    private val isSavingDevice = AtomicBoolean(false)
    private val isSyncingFlag = AtomicBoolean(false)
    private val isRefreshingStatus = AtomicBoolean(false)
    private val bannerNonceCounter = AtomicLong(0L)
    private val themeWriteJobs = ConcurrentHashMap<Long, Job>()
    private val alertWriteJobs = ConcurrentHashMap<Long, Job>()

    private val liveStandardBluetoothReceiver = BluetoothEventReceiver()
    private val liveVendorBluetoothReceiver = BluetoothEventReceiver()
    private var isStandardReceiverRegistered = false
    private var isVendorReceiverRegistered = false
    private val knownConnectedMacs = mutableSetOf<String>()
    @Volatile
    private var lastDeletedDevice: DeviceProfile? = null

    private fun setBannerMessage(message: String, canUndoDelete: Boolean = false) {
        if (!canUndoDelete) {
            val stale = lastDeletedDevice
            lastDeletedDevice = null
            if (stale != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    DevicePhotoStorage.cleanupPrivatePhoto(appContext, stale.customPhotoUri)
                }
            }
        }
        val nonce = bannerNonceCounter.incrementAndGet()
        _uiState.update {
            it.copy(
                statusBannerMessage = message,
                statusBannerNonce = nonce,
                canUndoDelete = canUndoDelete
            )
        }
    }

    private fun scheduleLateBatteryRead(macAddress: String, rawName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val lateBattery = BluetoothBatteryReader.readBleGattBatteryLevel(appContext, macAddress)
                ?: return@launch
            if (!BluetoothBatteryReader.isBluetoothEnabled(appContext)) return@launch
            val current = repository.getByMac(macAddress) ?: return@launch
            if (current.connectionStatus != ConnectionStatus.CONNECTED) return@launch
            val updated = repository.upsertFromBluetooth(
                macAddress = macAddress,
                rawName = rawName,
                connectionStatus = ConnectionStatus.CONNECTED,
                batteryLevel = lateBattery
            )
            AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repository, updated)
        }
    }

    init {
        AppPreferences.init(appContext)
        registerLiveBluetoothReceiver()
        refreshSystemStatus()
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { repository.migrateExternalMediaToLocalVault() }
        }

        viewModelScope.launch {
            repository.devices
                .catch { emit(emptyList()) }
                .collect { list ->
                    _uiState.update { current ->
                        val nextSelected = current.selectedDeviceId
                            ?.takeIf { id -> list.any { it.id == id } }
                            ?: list.firstOrNull()?.id
                        current.copy(
                            devices = list,
                            selectedDeviceId = nextSelected
                        )
                    }
                }
        }

        viewModelScope.launch {
            repository.gifLibrary
                .catch { emit(emptyList()) }
                .collect { gifs ->
                    _uiState.update { it.copy(gifLibrary = gifs) }
                }
        }

        viewModelScope.launch {
            BluetoothEventBus.popupEvents.collect { event ->
                _uiState.update {
                    it.copy(
                        selectedDeviceId = event.deviceId,
                        popupState = ActivePopupState.Visible(
                            deviceId = event.deviceId,
                            reason = event.reason,
                            triggerNonce = event.triggerNonce
                        )
                    )
                }
            }
        }
    }

    private fun registerLiveBluetoothReceiver() {
        // Bluetooth system broadcasts come from com.android.bluetooth (UID 1002), requiring
        // RECEIVER_EXPORTED on Android 13–16 for dynamic receivers.
        if (!isStandardReceiverRegistered) {
            isStandardReceiverRegistered = runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    liveStandardBluetoothReceiver,
                    BluetoothEventReceiver.createStandardIntentFilter(),
                    ContextCompat.RECEIVER_EXPORTED
                )
                true
            }.getOrDefault(false)
        }
        if (!isVendorReceiverRegistered) {
            isVendorReceiverRegistered = runCatching {
                ContextCompat.registerReceiver(
                    appContext,
                    liveVendorBluetoothReceiver,
                    BluetoothEventReceiver.createVendorHeadsetIntentFilter(),
                    ContextCompat.RECEIVER_EXPORTED
                )
                true
            }.getOrDefault(false)
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (isStandardReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(liveStandardBluetoothReceiver) }
            isStandardReceiverRegistered = false
        }
        if (isVendorReceiverRegistered) {
            runCatching { appContext.unregisterReceiver(liveVendorBluetoothReceiver) }
            isVendorReceiverRegistered = false
        }
    }

    fun toggleAmbientLightAdaptation(enabled: Boolean) {
        AppPreferences.setAmbientLightEnabled(appContext, enabled)
        _uiState.update { it.copy(ambientLightAdaptationEnabled = enabled) }
    }

    fun toggleWakeScreenOnConnect(enabled: Boolean) {
        AppPreferences.setWakeScreenOnConnectEnabled(appContext, enabled)
        _uiState.update { it.copy(wakeScreenOnConnectEnabled = enabled) }
    }

    fun toggleAutoPopupSpecificDevicesOnly(enabled: Boolean) {
        AppPreferences.setAutoPopupSpecificDevicesOnly(appContext, enabled)
        _uiState.update { it.copy(autoPopupSpecificDevicesOnly = enabled) }
    }

    fun updateDeviceAutoPopup(deviceId: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateAutoPopupEnabled(deviceId, enabled)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep UI responsive on transient storage issues.
            }
        }
    }

    fun refreshSystemStatus() {
        val pendingEvent = BluetoothEventBus.consumePendingPopup()
        if (pendingEvent != null) {
            _uiState.update { current ->
                current.copy(
                    selectedDeviceId = pendingEvent.deviceId,
                    popupState = ActivePopupState.Visible(
                        deviceId = pendingEvent.deviceId,
                        reason = pendingEvent.reason,
                        triggerNonce = pendingEvent.triggerNonce
                    )
                )
            }
        }

        if (!isRefreshingStatus.compareAndSet(false, true)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val btPerm = BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)
                if (btPerm) {
                    BluetoothMonitorService.ensureRunning(appContext, fromExemptContext = true)
                }
                val overlayPerm = FloatingOverlayWindowManager.canDrawOverlays(appContext)
                val btOn = BluetoothBatteryReader.isBluetoothEnabled(appContext)
                val profileSnapshot = if (btPerm && btOn) {
                    BluetoothBatteryReader.getConnectedProfileSnapshot(appContext)
                } else {
                    null
                }
                val bonded = if (btPerm && btOn) {
                    BluetoothBatteryReader.getBondedAudioDevices(appContext, preloadedSnapshot = profileSnapshot)
                } else {
                    emptyList()
                }

                // Reconcile stored device statuses against live system connection truth only when core audio queries completed cleanly.
                val connectedMacs = bonded.filter { it.isConnected }.map { it.macAddress }.toSet()
                val canMarkDisconnected = !btOn || profileSnapshot?.coreAudioProfilesCompleted == true
                if (btPerm) {
                    val stored = repository.getSnapshot()
                    stored.forEach { device ->
                        val mac = device.macAddress ?: return@forEach
                        val shouldBeConnected = mac in connectedMacs
                        if (shouldBeConnected && device.connectionStatus == ConnectionStatus.DISCONNECTED) {
                            val match = bonded.firstOrNull { it.macAddress == mac }
                            repository.upsertFromBluetooth(
                                macAddress = mac,
                                rawName = device.name,
                                connectionStatus = ConnectionStatus.CONNECTED,
                                batteryLevel = match?.batteryLevel,
                                isCharging = match?.isCharging
                            )
                        } else if (!shouldBeConnected && canMarkDisconnected && device.connectionStatus == ConnectionStatus.CONNECTED) {
                            repository.updateConnectionStatus(device.id, ConnectionStatus.DISCONNECTED)
                        }
                    }
                }

                _uiState.update { current ->
                    current.copy(
                        hasBluetoothPermission = btPerm,
                        hasOverlayPermission = overlayPerm,
                        isBluetoothEnabled = btOn,
                        bondedHardware = bonded
                    )
                }

                // Auto-surface newly connected hardware that wasn't already tracked
                val newlyConnected = synchronized(knownConnectedMacs) {
                    val found = bonded.firstOrNull { it.isConnected && it.macAddress !in knownConnectedMacs }
                    knownConnectedMacs.retainAll(connectedMacs)
                    if (found != null && pendingEvent == null) {
                        knownConnectedMacs.add(found.macAddress)
                    } else {
                        knownConnectedMacs.addAll(connectedMacs)
                    }
                    found
                }
                if (newlyConnected != null && pendingEvent == null) {
                    autoPopupConnectedHardware(newlyConnected)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep UI unaffected on transient binder issues.
            } finally {
                isRefreshingStatus.set(false)
            }
        }
    }

    private suspend fun autoPopupConnectedHardware(hardware: DiscoveredAudioHardware) {
        val decision = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = hardware.macAddress,
            deviceName = hardware.name,
            isLikelyAudioDevice = true,
            savedDevices = repository.getSnapshot(),
            specificDevicesOnly = AppPreferences.isAutoPopupSpecificDevicesOnly(appContext)
        )
        if (!decision.shouldTrackEvent) return

        val saved = repository.upsertFromBluetooth(
            macAddress = hardware.macAddress,
            rawName = hardware.name,
            connectionStatus = ConnectionStatus.CONNECTED,
            batteryLevel = hardware.batteryLevel,
            isCharging = hardware.isCharging
        )
        val lowTriggered = AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repository, saved)
        if (!lowTriggered && decision.shouldTriggerPopup && saved.autoPopupEnabled) {
            _uiState.update {
                it.copy(
                    selectedDeviceId = saved.id,
                    popupState = ActivePopupState.Visible(
                        deviceId = saved.id,
                        reason = PopupTriggerReason.CONNECTED
                    )
                )
            }
        }
        // Populate late BLE GATT battery asynchronously after popup is already visible.
        if (hardware.batteryLevel == null) {
            scheduleLateBatteryRead(hardware.macAddress, hardware.name)
        }
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectDevice(deviceId: Long) {
        _uiState.update { it.copy(selectedDeviceId = deviceId) }
    }

    fun openThemeStudioFor(deviceId: Long) {
        if (deviceId <= 0L) return
        _uiState.update {
            it.copy(
                selectedDeviceId = deviceId,
                activeTab = AppTab.STUDIO,
                popupState = ActivePopupState.Hidden
            )
        }
    }

    fun openLowBatteryPopupFor(deviceId: Long) {
        if (deviceId <= 0L) return
        _uiState.update {
            it.copy(
                selectedDeviceId = deviceId,
                activeTab = AppTab.DEVICES,
                popupState = ActivePopupState.Visible(
                    deviceId = deviceId,
                    reason = PopupTriggerReason.LOW_BATTERY
                )
            )
        }
    }

    fun openAlertsFor(deviceId: Long) {
        if (deviceId <= 0L) return
        _uiState.update {
            it.copy(
                selectedDeviceId = deviceId,
                activeTab = AppTab.ALERTS,
                popupState = ActivePopupState.Hidden
            )
        }
    }

    fun openManualBuilder(editing: DeviceProfile? = null) {
        refreshSystemStatus()
        _uiState.update {
            it.copy(
                showManualBuilder = true,
                editingDevice = editing
            )
        }
    }

    fun closeManualBuilder() {
        _uiState.update {
            it.copy(
                showManualBuilder = false,
                editingDevice = null
            )
        }
    }

    fun openGifUploadSheet(editing: GifAnimationAsset? = null) {
        _uiState.update {
            it.copy(
                showGifSheet = true,
                editingGifAsset = editing,
                gifSheetError = null
            )
        }
    }

    fun closeGifUploadSheet() {
        _uiState.update {
            it.copy(
                showGifSheet = false,
                editingGifAsset = null,
                gifSheetError = null
            )
        }
    }

    fun clearGifSheetError() {
        _uiState.update { it.copy(gifSheetError = null) }
    }

    fun uploadGifToLibrary(
        sourceUri: Uri,
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor,
        applyToSelectedDevice: Boolean
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.getGifLibrarySnapshot().size >= InputSanitizer.MAX_STORED_GIFS) {
                    _uiState.update {
                        it.copy(
                            gifSheetError = "GIF library limit (${InputSanitizer.MAX_STORED_GIFS}) reached. Delete an unused GIF first."
                        )
                    }
                    return@launch
                }

                when (val imported = GifLibraryStorage.importGifToLibrary(appContext, sourceUri)) {
                    is GifImportResult.Failure -> {
                        _uiState.update { it.copy(gifSheetError = imported.reason) }
                    }

                    is GifImportResult.Success -> {
                        val saved = repository.saveGifAsset(
                            title = title,
                            modelKeyword = modelKeyword,
                            formFactor = formFactor,
                            fileUri = imported.fileUri,
                            fileSizeBytes = imported.sizeBytes
                        )
                        val targetDevice = _uiState.value.selectedDevice
                        if (applyToSelectedDevice && targetDevice != null) {
                            repository.updateDeviceMedia(targetDevice.id, saved.fileUri)
                        }
                        _uiState.update {
                            it.copy(
                                showGifSheet = false,
                                editingGifAsset = null,
                                gifSheetError = null
                            )
                        }
                        setBannerMessage(
                            if (applyToSelectedDevice && targetDevice != null) {
                                "Saved \"${saved.title}\" and applied to ${targetDevice.name}."
                            } else {
                                "Saved \"${saved.title}\" to your GIF library."
                            }
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(gifSheetError = "Could not import GIF right now. Try selecting a different file.") }
            }
        }
    }

    fun quickImportGifForBuilder(
        sourceUri: Uri,
        modelHint: String,
        formFactor: DeviceFormFactor,
        onImported: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (repository.getGifLibrarySnapshot().size >= InputSanitizer.MAX_STORED_GIFS) {
                    setBannerMessage("GIF library limit (${InputSanitizer.MAX_STORED_GIFS}) reached.")
                    return@launch
                }
                when (val imported = GifLibraryStorage.importGifToLibrary(appContext, sourceUri)) {
                    is GifImportResult.Failure -> {
                        setBannerMessage(imported.reason)
                    }

                    is GifImportResult.Success -> {
                        val fallbackTitle = GifLibraryStorage.resolveDisplayName(appContext, sourceUri)
                            .ifBlank { modelHint.ifBlank { "${formFactor.displayName} GIF" } }
                        val saved = repository.saveGifAsset(
                            title = fallbackTitle,
                            modelKeyword = modelHint,
                            formFactor = formFactor,
                            fileUri = imported.fileUri,
                            fileSizeBytes = imported.sizeBytes
                        )
                        withContext(Dispatchers.Main) {
                            if (_uiState.value.showManualBuilder) {
                                onImported(saved.fileUri)
                            }
                        }
                        setBannerMessage("Added \"${saved.title}\" to your GIF library.")
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not import GIF right now.")
            }
        }
    }

    fun updateGifMetadata(
        id: Long,
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateGifAssetMetadata(id, title, modelKeyword, formFactor)
                _uiState.update {
                    it.copy(
                        showGifSheet = false,
                        editingGifAsset = null,
                        gifSheetError = null
                    )
                }
                setBannerMessage("Updated GIF details.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(gifSheetError = "Could not update GIF right now.") }
            }
        }
    }

    fun applyGifToSelectedDevice(asset: GifAnimationAsset) {
        val target = _uiState.value.selectedDevice ?: return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateDeviceMedia(target.id, asset.fileUri)
                setBannerMessage("Applied \"${asset.title}\" to ${target.name}.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not apply GIF right now.")
            }
        }
    }

    fun resetDeviceCustomMedia(deviceId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val existing = repository.getById(deviceId)
                repository.updateDeviceMedia(deviceId, null)
                // Only clean up per-device static photos; never delete reusable gif_library files here.
                DevicePhotoStorage.cleanupPrivatePhoto(appContext, existing?.customPhotoUri)
                setBannerMessage("Restored 3D hardware mockup.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not reset device artwork.")
            }
        }
    }

    fun deleteGifFromLibrary(asset: GifAnimationAsset) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.deleteGifAsset(asset.id)
                setBannerMessage("Removed \"${asset.title}\" from GIF library.")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not remove GIF right now.")
            }
        }
    }

    fun dismissImportPicker() {
        _uiState.update { it.copy(showImportPicker = false) }
    }

    fun clearBannerMessage(commitPendingDelete: Boolean = true) {
        if (commitPendingDelete) {
            val stale = lastDeletedDevice
            lastDeletedDevice = null
            if (stale != null) {
                viewModelScope.launch(Dispatchers.IO) {
                    DevicePhotoStorage.cleanupPrivatePhoto(appContext, stale.customPhotoUri)
                }
            }
        }
        _uiState.update { it.copy(statusBannerMessage = null, canUndoDelete = false) }
    }

    fun syncPairedBluetoothDevices() {
        if (!BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)) {
            setBannerMessage("Grant Bluetooth permission to sync paired headphones.")
            return
        }
        if (!isSyncingFlag.compareAndSet(false, true)) return
        if (!actionLimiter.tryAcquire("bt_sync", cooldownMs = 900L)) {
            isSyncingFlag.set(false)
            setBannerMessage("Bluetooth scan recently ran. Try again in a moment.")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isSyncingBluetooth = true) }
            try {
                val btOn = BluetoothBatteryReader.isBluetoothEnabled(appContext)
                if (!btOn) {
                    _uiState.update {
                        it.copy(
                            isBluetoothEnabled = false,
                            bondedHardware = emptyList()
                        )
                    }
                    setBannerMessage("Bluetooth is turned off. Enable Bluetooth or add your headphones manually.")
                    return@launch
                }

                val bonded = BluetoothBatteryReader.getBondedAudioDevices(appContext)
                if (bonded.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isBluetoothEnabled = true,
                            bondedHardware = emptyList()
                        )
                    }
                    setBannerMessage("No paired Bluetooth audio devices found. Pair headphones in Android Settings or add them manually.")
                    return@launch
                }

                if (bonded.size == 1) {
                    importHardwareInternal(bonded)
                } else {
                    // Let the user choose which paired audio devices to import (skips unwanted car kits/speakers)
                    _uiState.update {
                        it.copy(
                            isBluetoothEnabled = true,
                            bondedHardware = bonded,
                            showImportPicker = true
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not complete Bluetooth sync right now.")
            } finally {
                isSyncingFlag.set(false)
                _uiState.update { it.copy(isSyncingBluetooth = false) }
            }
        }
    }

    fun importSelectedHardware(selected: List<DiscoveredAudioHardware>) {
        if (selected.isEmpty()) {
            _uiState.update { it.copy(showImportPicker = false) }
            return
        }
        _uiState.update { it.copy(showImportPicker = false, isSyncingBluetooth = true) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                importHardwareInternal(selected)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not import selected devices right now.")
            } finally {
                _uiState.update { it.copy(isSyncingBluetooth = false) }
            }
        }
    }

    private suspend fun importHardwareInternal(selected: List<DiscoveredAudioHardware>) {
        var importedCount = 0
        selected.forEach { hw ->
            val saved = repository.upsertFromBluetooth(
                macAddress = hw.macAddress,
                rawName = hw.name,
                connectionStatus = if (hw.isConnected) ConnectionStatus.CONNECTED else ConnectionStatus.DISCONNECTED,
                batteryLevel = hw.batteryLevel,
                isCharging = hw.isCharging
            )
            AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repository, saved)
            if (hw.batteryLevel == null && hw.isConnected) {
                scheduleLateBatteryRead(hw.macAddress, hw.name)
            }
            importedCount++
        }
        setBannerMessage("Synced $importedCount Bluetooth audio ${if (importedCount == 1) "device" else "devices"}.")
    }

    fun refreshLiveBattery(device: DeviceProfile) {
        val mac = InputSanitizer.sanitizeMacAddress(device.macAddress)
        if (mac == null) {
            setBannerMessage("Link ${device.name} to a paired Bluetooth device to poll hardware battery.")
            return
        }
        if (!BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)) {
            setBannerMessage("Bluetooth permission required to read battery.")
            return
        }
        if (!actionLimiter.tryAcquire("poll:$mac", cooldownMs = 1_500L)) {
            setBannerMessage("Battery refresh throttled briefly. Try again in a moment.")
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                val result = repository.refreshLiveBattery(device)
                val level = result.batteryLevel
                setBannerMessage(
                    if (level != null) {
                        "${result.updatedDevice?.name ?: device.name} battery updated: $level%"
                    } else {
                        "${device.name} battery is currently unavailable from Bluetooth."
                    }
                )
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Unable to read battery from ${device.name} right now.")
            }
        }
    }

    fun saveManualDevice(
        existingId: Long,
        name: String,
        brand: String,
        modelTag: String,
        formFactor: DeviceFormFactor,
        supportsDualBuds: Boolean,
        accentColorArgb: Long,
        glowIntensity: Float,
        macAddress: String?,
        customPhotoUri: String?
    ) {
        if (!isSavingDevice.compareAndSet(false, true)) return

        val sanitizedBrand = InputSanitizer.sanitizeLabel(brand, InputSanitizer.MAX_BRAND_LENGTH)
        val cleanName = InputSanitizer.sanitizeLabel(name, InputSanitizer.MAX_NAME_LENGTH)
            .ifBlank { "${sanitizedBrand.ifBlank { "Audio" }} ${formFactor.displayName}".take(InputSanitizer.MAX_NAME_LENGTH) }
        val sanitizedMacInput = InputSanitizer.sanitizeMacAddress(macAddress)
        val sanitizedPhotoUri = InputSanitizer.sanitizePhotoUri(customPhotoUri, appContext.filesDir)
        val identified = BrandIdentifierCatalog.identify(cleanName)
        val resolvedBrand = sanitizedBrand.ifBlank { identified.brand }
        val sanitizedModelTag = InputSanitizer.sanitizeLabel(modelTag, InputSanitizer.MAX_MODEL_TAG_LENGTH)
            .ifBlank { identified.modelTag }

        viewModelScope.launch(Dispatchers.IO) {
            try {
                if (existingId == 0L && repository.getSnapshot().size >= InputSanitizer.MAX_STORED_DEVICES) {
                    _uiState.update {
                        it.copy(
                            showManualBuilder = false,
                            editingDevice = null
                        )
                    }
                    setBannerMessage("Maximum limit of ${InputSanitizer.MAX_STORED_DEVICES} saved device profiles reached.")
                    return@launch
                }

                val existing = if (existingId > 0L) repository.getById(existingId) else null
                val persistedPhoto = DevicePhotoStorage.copyPhotoIfNeeded(appContext, sanitizedPhotoUri) ?: sanitizedPhotoUri

                // If a user selected an animated GIF through Photo Picker, register its local vault copy
                // in the GIF library so it remains reusable and protected inside app storage.
                if (persistedPhoto != null &&
                    GifLibraryStorage.isStoredLocallyInApp(appContext, persistedPhoto) &&
                    repository.getGifLibrarySnapshot().none { it.fileUri == persistedPhoto }
                ) {
                    val vaultedFile = InputSanitizer.resolveConfinedInternalFile(
                        raw = persistedPhoto,
                        filesDir = appContext.filesDir,
                        allowedSubdir = InputSanitizer.DIR_GIF_LIBRARY
                    )
                    if (vaultedFile != null) {
                        runCatching {
                            repository.saveGifAsset(
                                title = "$cleanName GIF",
                                modelKeyword = cleanName,
                                formFactor = formFactor,
                                fileUri = persistedPhoto,
                                fileSizeBytes = vaultedFile.length()
                            )
                        }
                    }
                }

                val bonded = if (BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)) {
                    BluetoothBatteryReader.getBondedAudioDevices(appContext)
                } else {
                    emptyList()
                }
                val matchedHardware = bonded.firstOrNull { hw ->
                    sanitizedMacInput != null && hw.macAddress.equals(sanitizedMacInput, ignoreCase = true)
                } ?: bonded.firstOrNull { hw ->
                    hw.name.equals(cleanName, ignoreCase = true)
                }

                val resolvedMac = sanitizedMacInput ?: matchedHardware?.macAddress
                val sameDeviceMac = existing != null &&
                    resolvedMac != null &&
                    existing.macAddress.equals(resolvedMac, ignoreCase = true)
                val freshlyDetected = matchedHardware?.batteryLevel
                val autoDetectedBattery = freshlyDetected ?: if (sameDeviceMac) existing?.primaryBattery else null
                val now = System.currentTimeMillis()

                val resolvedStatus = when {
                    matchedHardware?.isConnected == true -> ConnectionStatus.CONNECTED
                    matchedHardware != null -> ConnectionStatus.DISCONNECTED
                    resolvedMac == null -> ConnectionStatus.DISCONNECTED
                    sameDeviceMac -> existing!!.connectionStatus
                    else -> ConnectionStatus.DISCONNECTED
                }
                val resolvedCharging = if (resolvedStatus == ConnectionStatus.CONNECTED) {
                    matchedHardware?.isCharging ?: if (sameDeviceMac) existing?.isCharging ?: false else false
                } else {
                    false
                }

                val profile = DeviceProfile(
                    id = existingId,
                    macAddress = resolvedMac,
                    name = cleanName,
                    brand = resolvedBrand,
                    modelTag = sanitizedModelTag,
                    formFactorName = formFactor.name,
                    customPhotoUri = persistedPhoto,
                    accentColorArgb = accentColorArgb,
                    glowIntensity = InputSanitizer.clampGlow(glowIntensity),
                    cardLookName = existing?.cardLookName ?: PopupCardLook.CLEAN_SHEET.name,
                    supportsDualBuds = supportsDualBuds,
                    primaryBattery = autoDetectedBattery,
                    leftBattery = if (supportsDualBuds && sameDeviceMac) existing?.leftBattery else null,
                    rightBattery = if (supportsDualBuds && sameDeviceMac) existing?.rightBattery else null,
                    caseBattery = if (supportsDualBuds && sameDeviceMac) existing?.caseBattery else null,
                    isCharging = resolvedCharging,
                    connectionStatusName = resolvedStatus.name,
                    lowBatteryAlertsEnabled = existing?.lowBatteryAlertsEnabled ?: true,
                    lowBatteryThreshold = InputSanitizer.clampThreshold(existing?.lowBatteryThreshold ?: 20),
                    lowBatteryAlertDispatched = if (sameDeviceMac) existing?.lowBatteryAlertDispatched ?: false else false,
                    autoPopupEnabled = existing?.autoPopupEnabled ?: true,
                    isManualEntry = true,
                    lastSyncedAt = now,
                    batteryUpdatedAt = if (freshlyDetected != null) now else if (sameDeviceMac) existing?.batteryUpdatedAt else null
                )
                val savedId = repository.saveDevice(profile)
                val previousPhoto = existing?.customPhotoUri
                if (previousPhoto != null && previousPhoto != persistedPhoto) {
                    DevicePhotoStorage.cleanupPrivatePhoto(appContext, previousPhoto)
                }
                val savedProfile = profile.copy(id = savedId)
                AuraPodNotifier.evaluateLowBatteryAndNotify(appContext, repository, savedProfile)

                _uiState.update {
                    it.copy(
                        showManualBuilder = false,
                        editingDevice = null,
                        selectedDeviceId = savedId,
                        popupState = ActivePopupState.Visible(
                            deviceId = savedId,
                            reason = if (existingId == 0L) PopupTriggerReason.PAIRING else PopupTriggerReason.CONNECTED
                        )
                    )
                }

                // Fetch late BLE GATT battery in background only when connected so saving closes instantaneously.
                if (freshlyDetected == null && resolvedMac != null && resolvedStatus == ConnectionStatus.CONNECTED) {
                    scheduleLateBatteryRead(resolvedMac, cleanName)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not save device profile. Please try again.")
            } finally {
                isSavingDevice.set(false)
            }
        }
    }

    fun updateDeviceTheme(
        deviceId: Long,
        accentArgb: Long,
        glowIntensity: Float,
        cardLook: PopupCardLook
    ) {
        themeWriteJobs.remove(deviceId)?.cancel()
        themeWriteJobs[deviceId] = viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateTheme(deviceId, accentArgb, InputSanitizer.clampGlow(glowIntensity), cardLook.name)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep UI responsive if a transient storage write fails.
            }
        }
    }

    fun updateAlertSettings(deviceId: Long, enabled: Boolean, threshold: Int) {
        alertWriteJobs.remove(deviceId)?.cancel()
        alertWriteJobs[deviceId] = viewModelScope.launch(Dispatchers.IO) {
            try {
                repository.updateAlertSettings(deviceId, enabled, InputSanitizer.clampThreshold(threshold))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Keep UI responsive if a transient storage write fails.
            }
        }
    }

    fun deleteDevice(deviceId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                // Permanently discard any previously un-undone photo before replacing it.
                lastDeletedDevice?.let { previous ->
                    DevicePhotoStorage.cleanupPrivatePhoto(appContext, previous.customPhotoUri)
                }
                val existing = repository.getById(deviceId) ?: return@launch
                lastDeletedDevice = existing
                repository.deleteDevice(deviceId)
                _uiState.update { current ->
                    val hidePopup = (current.popupState as? ActivePopupState.Visible)?.deviceId == deviceId
                    current.copy(
                        popupState = if (hidePopup) ActivePopupState.Hidden else current.popupState
                    )
                }
                setBannerMessage("Removed ${existing.name}", canUndoDelete = true)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Unable to remove device right now.", canUndoDelete = false)
            }
        }
    }

    fun undoDeleteDevice() {
        val restore = lastDeletedDevice ?: return
        lastDeletedDevice = null
        _uiState.update { it.copy(statusBannerMessage = null, canUndoDelete = false) }
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val restoredId = repository.restoreDevice(restore)
                _uiState.update { it.copy(selectedDeviceId = restoredId) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                setBannerMessage("Could not restore ${restore.name}.")
            }
        }
    }

    fun showPopupFor(device: DeviceProfile, reason: PopupTriggerReason) {
        _uiState.update {
            it.copy(
                selectedDeviceId = device.id,
                popupState = ActivePopupState.Visible(
                    deviceId = device.id,
                    reason = reason
                )
            )
        }
    }

    fun replayPairingCelebration() {
        val current = _uiState.value.popupState as? ActivePopupState.Visible ?: return
        _uiState.update {
            it.copy(
                popupState = current.copy(
                    reason = PopupTriggerReason.PAIRING,
                    triggerNonce = BluetoothEventBus.nextTriggerNonce()
                )
            )
        }
    }

    fun dismissPopup() {
        _uiState.update { it.copy(popupState = ActivePopupState.Hidden) }
    }

    fun previewLowBatteryPopup(device: DeviceProfile) {
        _uiState.update {
            it.copy(
                selectedDeviceId = device.id,
                popupState = ActivePopupState.Visible(
                    deviceId = device.id,
                    reason = PopupTriggerReason.LOW_BATTERY
                )
            )
        }
    }

    fun previewPopupOnHomeScreen(
        device: DeviceProfile,
        reason: PopupTriggerReason = PopupTriggerReason.CONNECTED
    ) {
        val launched = FloatingOverlayWindowManager.previewOverHomeScreen(
            context = appContext,
            deviceId = device.id,
            reason = reason,
            initialDevice = device
        )
        if (!launched) {
            setBannerMessage("Enable Display over other apps first to float cards on your Home Screen.")
        }
    }

    fun notifyPinWidgetResult(succeeded: Boolean) {
        if (!succeeded) {
            setBannerMessage("Widget pinning isn't supported by your launcher. Add Blynk from your Home Screen widgets menu.")
        }
    }

    fun refreshWidgetNow() {
        if (!actionLimiter.tryAcquire("widget_manual", cooldownMs = 1_500L)) return
        AuraPodWidgetProvider.requestWidgetUpdate(appContext, force = true)
        setBannerMessage("Home screen widget synced with latest device status.")
    }
}
