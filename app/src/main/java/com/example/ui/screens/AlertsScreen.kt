package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceProfile
import com.example.sensor.contrastOnAccent
import com.example.ui.theme.ChargingEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.PairingAmber
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.enterStagger
import com.example.ui.theme.forDarkLabelContrast
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberReducedMotion
import com.example.widget.AuraPodWidgetProvider
import kotlinx.coroutines.launch

@Composable
fun AlertsScreen(
    devices: List<DeviceProfile>,
    hasOverlayPermission: Boolean,
    wakeScreenOnConnect: Boolean,
    autoPopupSpecificDevicesOnly: Boolean,
    onToggleWakeScreen: (Boolean) -> Unit,
    onToggleSpecificDevicesOnly: (Boolean) -> Unit,
    onToggleDeviceAutoPopup: (deviceId: Long, enabled: Boolean) -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit = {},
    onTestHomeOverlay: (DeviceProfile) -> Unit,
    onUpdateAlertSettings: (deviceId: Long, enabled: Boolean, threshold: Int) -> Unit,
    onPreviewLowBatteryPopup: (DeviceProfile) -> Unit,
    onRefreshWidget: () -> Unit,
    onPinWidgetResult: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val themePrimary = MaterialTheme.colorScheme.primary
    val previewDevice = devices.firstOrNull { it.connectionStatus == ConnectionStatus.CONNECTED }
        ?: devices.firstOrNull()
    val canPinWidget = remember(context) { AuraPodWidgetProvider.canPinWidget(context) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        Text(
            text = stringResource(R.string.alerts_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = StudioWhite
        )

        // Section 1: Floating Popups (Clean Grouped Settings Card)
        Column(
            modifier = Modifier.enterStagger(0),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.label_popups),
                style = MaterialTheme.typography.titleSmall,
                color = TechnicalSlate
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MatteCarbon)
                    .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(22.dp))
            ) {
                // Overlay permission status + Test / Allow action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (hasOverlayPermission) ChargingEmerald else LowBatteryEmber)
                            )
                            Text(
                                text = if (hasOverlayPermission) "Floating Popups Active" else "Display Over Other Apps",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioWhite
                            )
                        }
                        Text(
                            text = when {
                                hasOverlayPermission && previewDevice == null ->
                                    "Add a device first to test floating popups over your Home Screen"
                                hasOverlayPermission ->
                                    "Floats cards over your Home Screen and other apps"
                                else ->
                                    "Required to float cards outside Blynk; without it, popups stay in-app and low-battery alerts use notifications"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = TechnicalSlate
                        )
                    }

                    if (!hasOverlayPermission) {
                        Button(
                            onClick = onRequestOverlayPermission,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LowBatteryEmber,
                                contentColor = LowBatteryEmber.contrastOnAccent()
                            ),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(stringResource(R.string.action_allow), fontWeight = FontWeight.Bold)
                        }
                    } else if (previewDevice != null) {
                        TextButton(
                            onClick = { onTestHomeOverlay(previewDevice) },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("test_home_overlay_button")
                        ) {
                            Text(
                                stringResource(R.string.action_test),
                                color = themePrimary.forDarkLabelContrast(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                HorizontalDivider(
                    color = MachinedBorder.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                SettingsToggleRow(
                    title = "Wake Screen",
                    subtitle = "Show popup over lock screen",
                    checked = wakeScreenOnConnect,
                    accent = themePrimary,
                    onCheckedChange = onToggleWakeScreen,
                    switchTag = "wake_screen_switch"
                )

                HorizontalDivider(
                    color = MachinedBorder.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 16.dp)
                )

                SettingsToggleRow(
                    title = "Saved Devices Only",
                    subtitle = if (autoPopupSpecificDevicesOnly) {
                        "Only trigger for enabled devices below"
                    } else {
                        "Trigger for saved and new Bluetooth audio"
                    },
                    checked = autoPopupSpecificDevicesOnly,
                    accent = themePrimary,
                    onCheckedChange = onToggleSpecificDevicesOnly,
                    switchTag = "specific_devices_only_switch"
                )
            }
        }

        // Section 2: Per-Device Rules
        Column(
            modifier = Modifier.enterStagger(1),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = stringResource(R.string.label_device_rules),
                style = MaterialTheme.typography.titleSmall,
                color = TechnicalSlate
            )

            if (devices.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(MatteCarbon)
                        .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(22.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "No Devices Yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioWhite
                    )
                    Text(
                        text = "Sync or add a device on the Devices tab to set auto-popup and low-battery alerts.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }
            } else {
                devices.forEach { device ->
                    DeviceAlertRuleCard(
                        device = device,
                        onToggleAutoPopup = { onToggleDeviceAutoPopup(device.id, it) },
                        onUpdateAlertSettings = { en, th -> onUpdateAlertSettings(device.id, en, th) },
                        onRequestNotificationPermission = onRequestNotificationPermission,
                        onPreviewLowBattery = { onPreviewLowBatteryPopup(device) }
                    )
                }
            }
        }

        // Section 3: Compact Home Screen Widget Controls
        val scope = rememberCoroutineScope()
        val reducedMotion = rememberReducedMotion()
        val syncSpin = remember { Animatable(0f) }

        Column(
            modifier = Modifier.enterStagger(2),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.label_home_widget),
                style = MaterialTheme.typography.titleSmall,
                color = TechnicalSlate
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(MatteCarbon)
                    .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(22.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Battery Glance Widget",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioWhite
                    )
                    Text(
                        text = "Pin a live battery card to your Home Screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (canPinWidget) {
                        val pinInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = {
                                val pinned = AuraPodWidgetProvider.requestPinWidget(context)
                                onPinWidgetResult(pinned)
                            },
                            interactionSource = pinInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(pinInteraction)
                                .testTag("pin_widget_button"),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = themePrimary,
                                contentColor = themePrimary.contrastOnAccent()
                            )
                        ) {
                            Icon(Icons.AutoMirrored.Filled.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pin Widget", fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }

                    val syncBtnInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = {
                            if (!reducedMotion) {
                                scope.launch {
                                    syncSpin.snapTo(0f)
                                    syncSpin.animateTo(360f, Motion.emphasizedTween())
                                }
                            }
                            onRefreshWidget()
                        },
                        interactionSource = syncBtnInteraction,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pressScale(syncBtnInteraction)
                            .testTag("refresh_widget_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MatteElevated,
                            contentColor = StudioWhite
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = themePrimary.forDarkLabelContrast(),
                            modifier = Modifier
                                .size(18.dp)
                                .graphicsLayer { rotationZ = syncSpin.value }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_sync_now), fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }

        // Quiet creator credit footer
        Text(
            text = stringResource(R.string.app_credit),
            style = MaterialTheme.typography.labelMedium,
            color = TechnicalSlate,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp, bottom = 8.dp)
                .testTag("app_credit_footer")
        )
    }
}

@Composable
private fun DeviceAlertRuleCard(
    device: DeviceProfile,
    onToggleAutoPopup: (Boolean) -> Unit,
    onUpdateAlertSettings: (enabled: Boolean, threshold: Int) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPreviewLowBattery: () -> Unit
) {
    val accent = Color(device.accentColorArgb)
    val statusDotColor = when (device.connectionStatus) {
        ConnectionStatus.CONNECTED -> ChargingEmerald
        ConnectionStatus.PAIRING -> PairingAmber
        ConnectionStatus.DISCONNECTED -> TechnicalSlate.copy(alpha = 0.55f)
    }
    val liveLevel = device.effectiveBattery

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(Motion.gentleSpring())
            .clip(RoundedCornerShape(22.dp))
            .background(MatteCarbon)
            .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(22.dp))
    ) {
        // Device Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor)
                )
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val isDisconnected = device.connectionStatus == ConnectionStatus.DISCONNECTED
            Text(
                text = liveLevel?.let { "$it%" } ?: "--",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    isDisconnected -> TechnicalSlate
                    liveLevel != null && liveLevel < device.lowBatteryThreshold -> LowBatteryEmber
                    else -> accent
                }
            )
        }

        HorizontalDivider(
            color = MachinedBorder.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        SettingsToggleRow(
            title = "Auto-Popup",
            subtitle = "Pop up automatically on connect",
            checked = device.autoPopupEnabled,
            accent = accent,
            onCheckedChange = onToggleAutoPopup,
            switchTag = "auto_popup_switch_${device.id}"
        )

        HorizontalDivider(
            color = MachinedBorder.copy(alpha = 0.5f),
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        SettingsToggleRow(
            title = "Low-Battery Alert",
            subtitle = "Warn below ${device.lowBatteryThreshold}%",
            checked = device.lowBatteryAlertsEnabled,
            accent = accent,
            onCheckedChange = { enabled ->
                if (enabled && !device.lowBatteryAlertsEnabled) {
                    onRequestNotificationPermission()
                }
                onUpdateAlertSettings(enabled, device.lowBatteryThreshold)
            },
            switchTag = "alert_switch_${device.id}"
        )

        AnimatedVisibility(
            visible = device.lowBatteryAlertsEnabled,
            enter = expandVertically(Motion.standardTween()) + fadeIn(Motion.standardTween()),
            exit = shrinkVertically(Motion.fastTween()) + fadeOut(Motion.fastTween())
        ) {
            var localThreshold by remember(device.id) {
                mutableFloatStateOf(device.lowBatteryThreshold.toFloat().coerceIn(10f, 35f))
            }
            var isDraggingThreshold by remember(device.id) { mutableStateOf(false) }
            LaunchedEffect(device.lowBatteryThreshold) {
                if (!isDraggingThreshold) {
                    localThreshold = device.lowBatteryThreshold.toFloat().coerceIn(10f, 35f)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Threshold: ${localThreshold.toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = LowBatteryEmber
                    )
                    TextButton(
                        onClick = onPreviewLowBattery,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("test_alert_button_${device.id}")
                    ) {
                        Text("Preview", color = LowBatteryEmber, fontWeight = FontWeight.SemiBold)
                    }
                }
                Slider(
                    value = localThreshold,
                    onValueChange = { next ->
                        isDraggingThreshold = true
                        localThreshold = next.coerceIn(10f, 35f)
                    },
                    onValueChangeFinished = {
                        isDraggingThreshold = false
                        onUpdateAlertSettings(true, localThreshold.toInt().coerceIn(10, 35))
                    },
                    valueRange = 10f..35f,
                    steps = 4,
                    colors = SliderDefaults.colors(
                        thumbColor = LowBatteryEmber,
                        activeTrackColor = LowBatteryEmber,
                        inactiveTrackColor = MachinedBorder
                    ),
                    modifier = Modifier.semantics {
                        contentDescription = "Low battery alert threshold for ${device.name}"
                        stateDescription = "${localThreshold.toInt()} percent"
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    role = Role.Switch,
                    onClickLabel = "Toggle $title",
                    onClick = { onCheckedChange(!checked) }
                )
                .padding(end = 12.dp, top = 2.dp, bottom = 2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = StudioWhite
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = TechnicalSlate
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = accent.contrastOnAccent(),
                checkedTrackColor = accent,
                uncheckedThumbColor = TechnicalSlate,
                uncheckedTrackColor = OledObsidian,
                uncheckedBorderColor = MachinedBorder
            ),
            modifier = Modifier.testTag(switchTag)
        )
    }
}
