package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.BluetoothSearching
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bluetooth.DiscoveredAudioHardware
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceProfile
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.sensor.contrastOnAccent
import com.example.sensor.forLightSurfaceContrast
import com.example.ui.AuraPodUiState
import com.example.ui.components.AnimatedBatteryRing
import com.example.ui.components.DeviceBatteryMeterSection
import com.example.ui.components.HardwareMockupDisplay
import com.example.ui.components.StatusBadgePill
import com.example.ui.popup.PopupCardLookContainer
import com.example.ui.theme.ChargingEmerald
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.PairingAmber
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.enterStagger
import com.example.ui.theme.forDarkLabelContrast
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch

@Composable
fun DevicesScreen(
    uiState: AuraPodUiState,
    ambientLightState: AmbientLightState,
    onRequestPermissions: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onSyncBluetooth: () -> Unit,
    onImportHardware: (List<DiscoveredAudioHardware>) -> Unit,
    onDismissImportPicker: () -> Unit,
    onAddManual: () -> Unit,
    onSelectDevice: (Long) -> Unit,
    onLaunchPopup: (DeviceProfile) -> Unit,
    onLaunchPairingFx: (DeviceProfile) -> Unit,
    onEditDevice: (DeviceProfile) -> Unit,
    onRefreshBattery: (DeviceProfile) -> Unit,
    onDeleteDevice: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val themePrimary = MaterialTheme.colorScheme.primary
    val themeOnPrimary = MaterialTheme.colorScheme.onPrimary
    val spotlight = uiState.selectedDevice
    val otherDevices = remember(uiState.devices, spotlight?.id) {
        uiState.devices.filter { it.id != spotlight?.id }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimal single-row header
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_blynk_logo),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("blynk_header_logo")
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = StudioWhite
                    )
                }

                if (spotlight != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val syncInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = onSyncBluetooth,
                            enabled = !uiState.isSyncingBluetooth,
                            interactionSource = syncInteraction,
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale(syncInteraction, enabled = !uiState.isSyncingBluetooth, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .background(MatteCarbon)
                                .border(1.dp, MachinedBorder, CircleShape)
                                .testTag("sync_bluetooth_icon_button")
                        ) {
                            if (uiState.isSyncingBluetooth) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = themePrimary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.BluetoothSearching,
                                    contentDescription = stringResource(R.string.action_sync_bluetooth),
                                    tint = StudioWhite,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        val addInteraction = remember { MutableInteractionSource() }
                        IconButton(
                            onClick = onAddManual,
                            interactionSource = addInteraction,
                            modifier = Modifier
                                .size(48.dp)
                                .pressScale(addInteraction, pressedScale = 0.92f)
                                .clip(CircleShape)
                                .background(themePrimary)
                                .testTag("add_manual_icon_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = stringResource(R.string.action_add_manual),
                                tint = themeOnPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }

        // Compact permission action strip (only shown above populated devices, or for Overlay once BT is granted,
        // so first launch never displays two competing primary CTA buttons).
        val showBannerAbove = if (spotlight == null) {
            uiState.hasBluetoothPermission && !uiState.hasOverlayPermission
        } else {
            !uiState.hasBluetoothPermission || !uiState.hasOverlayPermission
        }
        if (showBannerAbove) {
            item(key = "permission_banner") {
                PermissionActionCard(
                    hasBluetooth = uiState.hasBluetoothPermission,
                    hasOverlay = uiState.hasOverlayPermission,
                    accentColor = themePrimary,
                    onGrantBluetooth = onRequestPermissions,
                    onGrantOverlay = onRequestOverlayPermission,
                    onOpenSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        }

        // Compact Bluetooth-off banner
        if (uiState.hasBluetoothPermission && !uiState.isBluetoothEnabled) {
            item(key = "bluetooth_off_banner") {
                BluetoothDisabledCard(
                    accentColor = themePrimary,
                    onOpenBluetoothSettings = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
        }

        if (spotlight == null) {
            item(key = "empty_hero") {
                EmptyStudioHeroCard(
                    hasBluetoothPermission = uiState.hasBluetoothPermission,
                    isSyncing = uiState.isSyncingBluetooth,
                    accentColor = themePrimary,
                    onRequestBluetooth = onRequestPermissions,
                    onSyncBluetooth = onSyncBluetooth,
                    onAddManual = onAddManual,
                    modifier = Modifier.enterStagger(0)
                )
            }
        } else {
            // Active Device Spotlight Card
            item(key = "spotlight_hero") {
                val reducedMotion = rememberReducedMotion()
                AnimatedContent(
                    targetState = spotlight,
                    contentKey = { it.id },
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(Motion.fastTween()) togetherWith fadeOut(Motion.fastTween())
                        } else {
                            (scaleIn(initialScale = 0.97f, animationSpec = Motion.expressiveSpring()) +
                                fadeIn(Motion.standardTween())) togetherWith
                                fadeOut(Motion.fastTween())
                        }
                    },
                    modifier = Modifier
                        .enterStagger(0)
                        .animateItem(
                            fadeInSpec = Motion.standardTween(),
                            fadeOutSpec = Motion.fastTween(),
                            placementSpec = Motion.snappySpring()
                        ),
                    label = "spotlight_switch"
                ) { activeDevice ->
                    SpotlightDeviceStage(
                        device = activeDevice,
                        ambientLightState = ambientLightState,
                        ambientAdaptationEnabled = uiState.ambientLightAdaptationEnabled,
                        onLaunchPopup = { onLaunchPopup(activeDevice) },
                        onLaunchPairingFx = { onLaunchPairingFx(activeDevice) },
                        onEdit = { onEditDevice(activeDevice) },
                        onRefreshBattery = { onRefreshBattery(activeDevice) },
                        onDelete = { onDeleteDevice(activeDevice.id) }
                    )
                }
            }

            if (otherDevices.isNotEmpty()) {
                item(key = "other_gear_label") {
                    Text(
                        text = stringResource(R.string.label_other_devices),
                        style = MaterialTheme.typography.titleSmall,
                        color = TechnicalSlate,
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .enterStagger(1, distanceDp = 8f)
                            .animateItem(placementSpec = Motion.snappySpring())
                    )
                }

                itemsIndexed(otherDevices, key = { _, device -> device.id }) { idx, device ->
                    CompactGearRowCard(
                        device = device,
                        ambientLightState = ambientLightState,
                        ambientAdaptationEnabled = uiState.ambientLightAdaptationEnabled,
                        onSelect = { onSelectDevice(device.id) },
                        onLaunchPopup = { onLaunchPopup(device) },
                        modifier = Modifier
                            .enterStagger(idx + 1, distanceDp = 12f)
                            .animateItem(
                                fadeInSpec = Motion.standardTween(),
                                fadeOutSpec = Motion.fastTween(),
                                placementSpec = Motion.snappySpring()
                            )
                    )
                }
            }
        }
    }

    if (uiState.showImportPicker && uiState.bondedHardware.isNotEmpty()) {
        PairedDeviceImportDialog(
            bondedHardware = uiState.bondedHardware,
            accentColor = themePrimary,
            onDismiss = onDismissImportPicker,
            onImport = onImportHardware
        )
    }
}

@Composable
private fun SpotlightDeviceStage(
    device: DeviceProfile,
    ambientLightState: AmbientLightState,
    ambientAdaptationEnabled: Boolean,
    onLaunchPopup: () -> Unit,
    onLaunchPairingFx: () -> Unit,
    onEdit: () -> Unit,
    onRefreshBattery: () -> Unit,
    onDelete: () -> Unit
) {
    val adapted = remember(
        device.accentColorArgb,
        device.glowIntensity,
        ambientLightState,
        ambientAdaptationEnabled
    ) {
        AmbientLightAdapter.adaptVisuals(
            baseAccent = Color(device.accentColorArgb),
            baseGlow = device.glowIntensity,
            ambientState = ambientLightState,
            isAdaptationEnabled = ambientAdaptationEnabled
        )
    }

    val isLightCard = device.cardLook.isLightSurface
    val targetCardAccent = if (isLightCard) adapted.accentColor.forLightSurfaceContrast() else adapted.accentColor
    val cardAccent by animateColorAsState(
        targetValue = targetCardAccent,
        animationSpec = Motion.standardTween(),
        label = "spotlight_accent"
    )
    val cardInk = if (isLightCard) Color(0xFF111318) else StudioWhite
    val cardMuted = if (isLightCard) Color(0xFF5A6170) else TechnicalSlate

    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val refreshSpin = remember(device.id) { Animatable(0f) }

    PopupCardLookContainer(
        cardLook = device.cardLook,
        accentColor = targetCardAccent,
        glowIntensity = adapted.glowIntensity,
        cornerRadius = 28.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("device_card_${device.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(Motion.gentleSpring())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Simple top row: Device Name + Status on left, clean utility icons on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = device.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cardInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    StatusBadgePill(
                        status = device.connectionStatus,
                        accentColor = cardAccent
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!device.macAddress.isNullOrBlank()) {
                        IconButton(
                            onClick = {
                                if (!reducedMotion) {
                                    scope.launch {
                                        refreshSpin.snapTo(0f)
                                        refreshSpin.animateTo(360f, Motion.emphasizedTween())
                                    }
                                }
                                onRefreshBattery()
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh Bluetooth battery",
                                tint = cardInk,
                                modifier = Modifier
                                    .size(19.dp)
                                    .graphicsLayer { rotationZ = refreshSpin.value }
                            )
                        }
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = "Edit device profile",
                            tint = cardMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = stringResource(R.string.action_delete_device),
                            tint = cardMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            // Uncluttered Product / GIF Showcase
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp),
                contentAlignment = Alignment.Center
            ) {
                HardwareMockupDisplay(
                    formFactor = device.formFactor,
                    accentColor = adapted.accentColor,
                    glowIntensity = adapted.glowIntensity,
                    customPhotoUri = device.customPhotoUri,
                    animateLevitation = true,
                    onLightSurface = isLightCard,
                    contentDescription = "${device.name} preview",
                    modifier = Modifier.size(168.dp)
                )
            }

            // Live Battery Section
            DeviceBatteryMeterSection(
                device = device,
                accentColor = cardAccent,
                onLightSurface = isLightCard
            )

            // Symmetrical Two-Button Action Row
            val secondaryBg = if (isLightCard) Color(0xFFEEF1F7) else MatteElevated.copy(alpha = 0.90f)
            val secondaryBorder = if (isLightCard) Color(0xFFE0E5F0) else MachinedBorder

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val popupBtnInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onLaunchPopup,
                    interactionSource = popupBtnInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .pressScale(popupBtnInteraction)
                        .testTag("launch_popup_button_${device.id}"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = cardAccent,
                        contentColor = cardAccent.contrastOnAccent()
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(R.string.action_launch_popup),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                val pairingInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .pressScale(pairingInteraction)
                        .clip(RoundedCornerShape(16.dp))
                        .background(secondaryBg)
                        .border(1.dp, secondaryBorder, RoundedCornerShape(16.dp))
                        .clickable(
                            interactionSource = pairingInteraction,
                            indication = ripple(bounded = true, color = cardAccent),
                            role = Role.Button,
                            onClick = onLaunchPairingFx
                        )
                        .testTag("pairing_fx_button_${device.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = cardAccent,
                            modifier = Modifier.size(17.dp)
                        )
                        Text(
                            text = stringResource(R.string.action_pair_animation),
                            style = MaterialTheme.typography.labelLarge,
                            color = cardInk,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactGearRowCard(
    device: DeviceProfile,
    ambientLightState: AmbientLightState,
    ambientAdaptationEnabled: Boolean,
    onSelect: () -> Unit,
    onLaunchPopup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val adapted = remember(
        device.accentColorArgb,
        device.glowIntensity,
        ambientLightState,
        ambientAdaptationEnabled
    ) {
        AmbientLightAdapter.adaptVisuals(
            baseAccent = Color(device.accentColorArgb),
            baseGlow = device.glowIntensity,
            ambientState = ambientLightState,
            isAdaptationEnabled = ambientAdaptationEnabled
        )
    }
    val accent = adapted.accentColor
    val interactionSource = remember { MutableInteractionSource() }
    val level = device.effectiveBattery
    val statusDotColor = when (device.connectionStatus) {
        ConnectionStatus.CONNECTED -> ChargingEmerald
        ConnectionStatus.PAIRING -> PairingAmber
        ConnectionStatus.DISCONNECTED -> TechnicalSlate.copy(alpha = 0.55f)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(20.dp))
            .background(MatteCarbon)
            .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = accent),
                role = Role.Button,
                onClick = onSelect
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("device_card_${device.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HardwareMockupDisplay(
            formFactor = device.formFactor,
            accentColor = accent,
            glowIntensity = adapted.glowIntensity,
            customPhotoUri = device.customPhotoUri,
            animateLevitation = false,
            contentDescription = "${device.name} icon",
            modifier = Modifier.size(48.dp)
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.titleMedium,
                color = StudioWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                val statusText = when (device.connectionStatus) {
                    ConnectionStatus.CONNECTED -> "Connected"
                    ConnectionStatus.PAIRING -> "Pairing"
                    ConnectionStatus.DISCONNECTED -> "Standby"
                }
                Text(
                    text = "${device.brand} · $statusText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AnimatedBatteryRing(
                label = "",
                percent = level,
                accentColor = accent,
                ringSize = 42.dp,
                isCharging = device.isCharging && device.connectionStatus != ConnectionStatus.DISCONNECTED,
                lowThreshold = device.lowBatteryThreshold,
                isStale = device.connectionStatus == ConnectionStatus.DISCONNECTED
            )
            val quickLaunchInteraction = remember { MutableInteractionSource() }
            IconButton(
                onClick = onLaunchPopup,
                interactionSource = quickLaunchInteraction,
                modifier = Modifier
                    .size(48.dp)
                    .pressScale(quickLaunchInteraction, pressedScale = 0.92f)
                    .clip(CircleShape)
                    .background(MatteElevated)
                    .testTag("launch_popup_button_${device.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = "Launch popup for ${device.name}",
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun PermissionActionCard(
    hasBluetooth: Boolean,
    hasOverlay: Boolean,
    accentColor: Color,
    onGrantBluetooth: () -> Unit,
    onGrantOverlay: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val labelAccent = accentColor.forDarkLabelContrast()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MatteCarbon)
            .border(1.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = if (!hasBluetooth) Icons.AutoMirrored.Filled.BluetoothSearching else Icons.Default.Layers,
                contentDescription = null,
                tint = labelAccent,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(
                        if (!hasBluetooth) R.string.label_bluetooth_access else R.string.label_display_over_apps
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioWhite
                )
                Text(
                    text = stringResource(
                        if (!hasBluetooth) R.string.desc_bluetooth_required else R.string.desc_overlay_required
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = if (!hasBluetooth) onGrantBluetooth else onGrantOverlay,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = accentColor.contrastOnAccent()
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("grant_permissions_button")
            ) {
                Text(
                    text = stringResource(
                        if (!hasBluetooth) R.string.action_allow_bluetooth else R.string.action_allow_popups
                    ),
                    fontWeight = FontWeight.Bold
                )
            }
            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MatteElevated)
                    .border(1.dp, MachinedBorder, RoundedCornerShape(14.dp))
                    .testTag("open_app_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Open app settings",
                    tint = TechnicalSlate,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun BluetoothDisabledCard(
    accentColor: Color,
    onOpenBluetoothSettings: () -> Unit
) {
    val labelAccent = accentColor.forDarkLabelContrast()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MatteCarbon)
            .border(1.dp, LowBatteryEmber.copy(alpha = 0.55f), RoundedCornerShape(22.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = Icons.Default.BluetoothDisabled,
            contentDescription = null,
            tint = LowBatteryEmber,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.label_bluetooth_is_off),
                style = MaterialTheme.typography.titleMedium,
                color = StudioWhite
            )
            Text(
                text = stringResource(R.string.desc_bluetooth_off),
                style = MaterialTheme.typography.bodyMedium,
                color = TechnicalSlate
            )
        }
        TextButton(
            onClick = onOpenBluetoothSettings,
            modifier = Modifier
                .height(48.dp)
                .testTag("open_bluetooth_settings_button")
        ) {
            Text(stringResource(R.string.action_enable), color = labelAccent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PairedDeviceImportDialog(
    bondedHardware: List<DiscoveredAudioHardware>,
    accentColor: Color,
    onDismiss: () -> Unit,
    onImport: (List<DiscoveredAudioHardware>) -> Unit
) {
    var selectedMacs by remember(bondedHardware) {
        val defaultSelection = bondedHardware.filter { it.isConnected }.map { it.macAddress }.toSet()
            .ifEmpty { bondedHardware.map { it.macAddress }.toSet() }
        mutableStateOf(defaultSelection)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteCarbon,
        titleContentColor = StudioWhite,
        textContentColor = TechnicalSlate,
        title = { Text("Sync Devices") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Select paired Bluetooth audio devices to track.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate
                )
                bondedHardware.forEach { hw ->
                    val checked = hw.macAddress in selectedMacs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MatteElevated)
                            .clickable(role = Role.Checkbox) {
                                selectedMacs = if (checked) {
                                    selectedMacs - hw.macAddress
                                } else {
                                    selectedMacs + hw.macAddress
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null,
                            colors = CheckboxDefaults.colors(
                                checkedColor = accentColor,
                                checkmarkColor = accentColor.contrastOnAccent()
                            )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = hw.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = buildString {
                                    append(if (hw.isConnected) "Connected" else "Paired")
                                    hw.batteryLevel?.let { append(" • $it%") }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hw.isConnected) accentColor.forDarkLabelContrast() else TechnicalSlate
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onImport(bondedHardware.filter { it.macAddress in selectedMacs })
                },
                enabled = selectedMacs.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = accentColor.contrastOnAccent()
                ),
                modifier = Modifier.testTag("confirm_import_devices_button")
            ) {
                Text("Sync (${selectedMacs.size})", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = StudioWhite)
            }
        }
    )
}

@Composable
private fun EmptyStudioHeroCard(
    hasBluetoothPermission: Boolean,
    isSyncing: Boolean,
    accentColor: Color,
    onRequestBluetooth: () -> Unit,
    onSyncBluetooth: () -> Unit,
    onAddManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val labelAccent = accentColor.forDarkLabelContrast()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(MatteCarbon)
            .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(28.dp))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(144.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.blynk_violet_hero_1796654581263),
                contentDescription = "Wireless headphones and earbuds",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, MatteCarbon.copy(alpha = 0.45f), MatteCarbon)
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.empty_title),
                style = MaterialTheme.typography.headlineSmall,
                color = StudioWhite
            )
            Text(
                text = if (!hasBluetoothPermission) {
                    stringResource(R.string.desc_bluetooth_required)
                } else {
                    stringResource(R.string.empty_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = TechnicalSlate
            )

            Spacer(Modifier.height(2.dp))

            val emptyPrimaryInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = if (!hasBluetoothPermission) onRequestBluetooth else onSyncBluetooth,
                enabled = hasBluetoothPermission.not() || !isSyncing,
                interactionSource = emptyPrimaryInteraction,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .pressScale(emptyPrimaryInteraction, enabled = hasBluetoothPermission.not() || !isSyncing)
                    .testTag(
                        if (!hasBluetoothPermission) "grant_permissions_button" else "empty_sync_bluetooth_button"
                    ),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = accentColor.contrastOnAccent()
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when {
                        !hasBluetoothPermission -> stringResource(R.string.action_allow_bluetooth)
                        isSyncing -> stringResource(R.string.syncing_bluetooth)
                        else -> stringResource(R.string.action_sync_bluetooth)
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            val emptyAddInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .pressScale(emptyAddInteraction)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MatteElevated)
                    .border(1.dp, MachinedBorder, RoundedCornerShape(16.dp))
                    .clickable(
                        interactionSource = emptyAddInteraction,
                        indication = ripple(bounded = true, color = accentColor),
                        role = Role.Button,
                        onClick = onAddManual
                    )
                    .testTag("empty_add_manual_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        tint = labelAccent,
                        modifier = Modifier.size(19.dp)
                    )
                    Text(
                        text = stringResource(R.string.action_add_manual),
                        style = MaterialTheme.typography.labelLarge,
                        color = StudioWhite,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
