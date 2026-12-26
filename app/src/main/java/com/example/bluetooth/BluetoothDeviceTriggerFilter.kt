package com.example.bluetooth

import com.example.data.model.DeviceProfile
import com.example.security.InputSanitizer

data class DeviceTriggerDecision(
    val matchedProfile: DeviceProfile?,
    val shouldTrackEvent: Boolean,
    val shouldTriggerPopup: Boolean
)

/**
 * Pure decision policy determining whether an incoming Bluetooth event for a device
 * should be tracked and/or trigger the auto-popup card.
 */
object BluetoothDeviceTriggerFilter {

    fun evaluate(
        macAddress: String,
        deviceName: String?,
        isLikelyAudioDevice: Boolean,
        savedDevices: List<DeviceProfile>,
        specificDevicesOnly: Boolean
    ): DeviceTriggerDecision {
        val validMac = InputSanitizer.sanitizeMacAddress(macAddress)
            ?: return DeviceTriggerDecision(null, shouldTrackEvent = false, shouldTriggerPopup = false)
        val cleanName = InputSanitizer.sanitizeLabel(deviceName, InputSanitizer.MAX_NAME_LENGTH)

        val matchedByMac = savedDevices.firstOrNull { profile ->
            profile.macAddress != null && profile.macAddress.equals(validMac, ignoreCase = true)
        }
        val matchedByName = if (matchedByMac == null && cleanName.isNotBlank()) {
            savedDevices.firstOrNull { profile ->
                profile.macAddress == null && profile.name.equals(cleanName, ignoreCase = true)
            }
        } else {
            null
        }
        val matched = matchedByMac ?: matchedByName

        if (matched != null) {
            return DeviceTriggerDecision(
                matchedProfile = matched,
                shouldTrackEvent = true,
                shouldTriggerPopup = matched.autoPopupEnabled
            )
        }

        if (!isLikelyAudioDevice) {
            return DeviceTriggerDecision(
                matchedProfile = null,
                shouldTrackEvent = false,
                shouldTriggerPopup = false
            )
        }

        if (specificDevicesOnly) {
            return DeviceTriggerDecision(
                matchedProfile = null,
                shouldTrackEvent = false,
                shouldTriggerPopup = false
            )
        }

        return DeviceTriggerDecision(
            matchedProfile = null,
            shouldTrackEvent = true,
            shouldTriggerPopup = true
        )
    }
}
