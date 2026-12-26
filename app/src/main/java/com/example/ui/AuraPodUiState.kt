package com.example.ui

import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.DiscoveredAudioHardware
import com.example.bluetooth.PopupTriggerReason
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset

enum class AppTab {
    DEVICES,
    STUDIO,
    ALERTS
}

sealed interface ActivePopupState {
    data object Hidden : ActivePopupState
    data class Visible(
        val deviceId: Long,
        val reason: PopupTriggerReason,
        val triggerNonce: Long = BluetoothEventBus.nextTriggerNonce()
    ) : ActivePopupState
}

data class AuraPodUiState(
    val devices: List<DeviceProfile> = emptyList(),
    val gifLibrary: List<GifAnimationAsset> = emptyList(),
    val selectedDeviceId: Long? = null,
    val activeTab: AppTab = AppTab.DEVICES,
    val popupState: ActivePopupState = ActivePopupState.Hidden,
    val bondedHardware: List<DiscoveredAudioHardware> = emptyList(),
    val showImportPicker: Boolean = false,
    val hasBluetoothPermission: Boolean = false,
    val hasOverlayPermission: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isSyncingBluetooth: Boolean = false,
    val statusBannerMessage: String? = null,
    val statusBannerNonce: Long = 0L,
    val canUndoDelete: Boolean = false,
    val showManualBuilder: Boolean = false,
    val editingDevice: DeviceProfile? = null,
    val showGifSheet: Boolean = false,
    val editingGifAsset: GifAnimationAsset? = null,
    val gifSheetError: String? = null,
    val ambientLightAdaptationEnabled: Boolean = true,
    val wakeScreenOnConnectEnabled: Boolean = false,
    val autoPopupSpecificDevicesOnly: Boolean = false
) {
    val selectedDevice: DeviceProfile?
        get() = devices.firstOrNull { it.id == selectedDeviceId } ?: devices.firstOrNull()

    val activePopupDevice: DeviceProfile?
        get() = (popupState as? ActivePopupState.Visible)?.let { state ->
            devices.firstOrNull { it.id == state.deviceId }
        }
}
