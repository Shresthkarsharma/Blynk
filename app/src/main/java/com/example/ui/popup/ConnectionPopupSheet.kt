package com.example.ui.popup

import android.content.Context
import android.os.Build
import android.view.accessibility.AccessibilityManager
import androidx.annotation.VisibleForTesting
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.bluetooth.PopupTriggerReason
import com.example.data.model.DeviceProfile
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.sensor.contrastOnAccent
import com.example.sensor.forLightSurfaceContrast
import com.example.ui.components.HardwareMockupDisplay
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.enterStagger
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun FloatingConnectionPopupOverlay(
    device: DeviceProfile,
    triggerReason: PopupTriggerReason,
    onDismiss: () -> Unit,
    onCustomizeTheme: (DeviceProfile) -> Unit,
    onReplayPairingFx: () -> Unit,
    onRefreshBattery: (DeviceProfile) -> Unit,
    modifier: Modifier = Modifier,
    triggerNonce: Long = 0L,
    isSystemOverlay: Boolean = false,
    onOpenBluetoothSettings: (() -> Unit)? = null,
    onOpenLowBatteryDetails: ((DeviceProfile) -> Unit)? = null,
    ambientLightState: AmbientLightState = AmbientLightState(),
    ambientAdaptationEnabled: Boolean = true,
    autoDismissMillis: Long? = null
) {
    val isPairingCelebration = triggerReason == PopupTriggerReason.PAIRING
    val isDisconnectedPopup = triggerReason == PopupTriggerReason.DISCONNECTED
    val isLowBatteryPopup = triggerReason == PopupTriggerReason.LOW_BATTERY
    val isLightSheet = device.cardLook.isLightSurface

    val scope = rememberCoroutineScope()
    val reducedMotion = rememberReducedMotion()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 88.dp.toPx() }
    val sessionKey = remember(device.id, triggerReason, triggerNonce) {
        Triple(device.id, triggerReason, triggerNonce)
    }
    var visible by remember(sessionKey) { mutableStateOf(reducedMotion) }
    var isDismissing by remember(sessionKey) { mutableStateOf(false) }
    var userInteracted by remember(sessionKey) { mutableStateOf(false) }
    val dragOffsetY = remember(sessionKey) { Animatable(0f) }
    LaunchedEffect(sessionKey) { visible = true }

    fun dismissSmoothly() {
        if (isDismissing) return
        isDismissing = true
        if (reducedMotion) {
            onDismiss()
            return
        }
        scope.launch {
            visible = false
            delay(Motion.Exit.toLong())
            onDismiss()
        }
    }

    val context = LocalContext.current
    val effectiveAutoDismissMillis = remember(context, autoDismissMillis, isPairingCelebration) {
        if (isPairingCelebration) null else resolveAccessiblePopupTimeoutMs(context, autoDismissMillis)
    }

    if (effectiveAutoDismissMillis != null && !userInteracted) {
        LaunchedEffect(sessionKey, effectiveAutoDismissMillis) {
            delay(effectiveAutoDismissMillis)
            if (!userInteracted) {
                dismissSmoothly()
            }
        }
    }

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

    val baseAccent = if (isLightSheet) adapted.accentColor.forLightSurfaceContrast() else adapted.accentColor
    val resolvedTargetAccent = when {
        isLowBatteryPopup -> if (isLightSheet) PureSheetEmber else LowBatteryEmber
        isDisconnectedPopup -> if (isLightSheet) PureSheetMuted else TechnicalSlate
        else -> baseAccent
    }
    val targetGlow = if (isDisconnectedPopup) (adapted.glowIntensity * 0.45f).coerceAtLeast(0.18f) else adapted.glowIntensity
    val accent by animateColorAsState(
        targetValue = resolvedTargetAccent,
        animationSpec = Motion.standardTween(),
        label = "popup_accent"
    )

    val overlayTransition = updateTransition(targetState = visible, label = "popup_coordinated")
    val scrimAlphaState = overlayTransition.animateFloat(
        transitionSpec = {
            if (targetState) Motion.standardTween() else Motion.exitTween()
        },
        label = "popup_scrim_alpha"
    ) { shown -> if (shown && !isSystemOverlay) 0.70f else 0f }

    val cardProgressState = overlayTransition.animateFloat(
        transitionSpec = {
            if (targetState) Motion.expressiveSpring() else Motion.exitTween()
        },
        label = "popup_card_progress"
    ) { shown -> if (shown) 1f else 0f }

    val heroPopAnim = remember(sessionKey) { Animatable(if (reducedMotion) 1f else 0.86f) }
    LaunchedEffect(sessionKey, reducedMotion) {
        if (reducedMotion) {
            heroPopAnim.snapTo(1f)
        } else {
            delay(45L)
            heroPopAnim.animateTo(1f, Motion.expressiveSpring())
        }
    }

    val primaryTextColor = if (isLightSheet) PureSheetInk else StudioWhite
    val secondaryTextColor = if (isLightSheet) PureSheetMuted else TechnicalSlate
    val peekTabColor = if (isLightSheet) {
        PureSheetPeekTab.copy(alpha = 0.88f)
    } else {
        MatteElevated.copy(alpha = 0.88f)
    }

    val level = device.effectiveBattery
    val isChargingLive = device.isCharging && !isDisconnectedPopup
    val isLowLive = isLowBatteryPopup || (!isDisconnectedPopup && !isChargingLive && device.isLowBattery && device.lowestActiveBattery != null)
    val showEarbudCells = device.hasSplitCellTelemetry

    Box(
        modifier = if (isSystemOverlay) {
            modifier
                .fillMaxWidth()
                .wrapContentHeight()
        } else {
            modifier.fillMaxSize()
        }
    ) {
        if (!isSystemOverlay) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        val dragFade = (1f - (dragOffsetY.value / (dismissThresholdPx * 3.2f)).coerceIn(0f, 0.75f))
                        val alpha = scrimAlphaState.value * dragFade
                        if (alpha > 0.004f) {
                            drawRect(OledObsidian.copy(alpha = alpha))
                        }
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Dismiss popup",
                        onClick = { dismissSmoothly() }
                    )
            )
        }

        val dragState = rememberDraggableState { delta ->
            userInteracted = true
            scope.launch {
                val current = dragOffsetY.value
                val next = if (current + delta < 0f) {
                    (current + delta * 0.18f).coerceAtLeast(-24f)
                } else {
                    (current + delta).coerceAtLeast(0f)
                }
                dragOffsetY.snapTo(next)
            }
        }

        BoxWithConstraints(
            modifier = if (isSystemOverlay) {
                Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
            } else {
                Modifier.fillMaxSize()
            },
            contentAlignment = Alignment.BottomCenter
        ) {
            val isCompactHeight = maxHeight < 500.dp
            val showcaseHeight = if (isCompactHeight) 120.dp else 152.dp
            val mockupSize = if (isCompactHeight) 112.dp else 144.dp

            // Floating stacked card assembly (subtle top peek tab + crisp rounded sheet + swipe-to-dismiss)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 460.dp)
                    .padding(horizontal = 14.dp, vertical = 14.dp)
                    .then(if (isSystemOverlay) Modifier else Modifier.navigationBarsPadding())
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity ->
                            if (dragOffsetY.value > dismissThresholdPx || velocity > 650f) {
                                scope.launch {
                                    dragOffsetY.animateTo(dismissThresholdPx * 3.2f, Motion.exitTween())
                                }
                                dismissSmoothly()
                            } else {
                                scope.launch {
                                    dragOffsetY.animateTo(0f, Motion.expressiveSpring())
                                }
                            }
                        }
                    )
                    .graphicsLayer {
                        val p = cardProgressState.value.coerceIn(0f, 1.04f)
                        val dragY = dragOffsetY.value
                        val dragAlpha = (1f - (dragY / (size.height.coerceAtLeast(1f) * 1.15f)).coerceIn(0f, 0.65f))
                        alpha = (p.coerceIn(0f, 1f) * dragAlpha).coerceIn(0f, 1f)
                        val scale = 0.96f + (0.04f * p)
                        scaleX = scale
                        scaleY = scale
                        translationY = ((1f - p) * size.height * 0.34f) + dragY
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
                contentAlignment = Alignment.TopCenter
            ) {
                // Subtle layered top peek-tab behind the main floating sheet
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .height(22.dp)
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        .background(peekTabColor)
                )

                PopupCardLookContainer(
                    cardLook = device.cardLook,
                    accentColor = resolvedTargetAccent,
                    glowIntensity = targetGlow,
                    cornerRadius = 30.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 9.dp)
                        .shadow(
                            elevation = if (isLightSheet) 18.dp else 26.dp,
                            shape = RoundedCornerShape(30.dp),
                            ambientColor = Color.Black.copy(alpha = if (isLightSheet) 0.24f else 0.68f),
                            spotColor = Color.Black.copy(alpha = if (isLightSheet) 0.28f else 0.72f)
                        )
                        .pointerInput(sessionKey) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent(pass = PointerEventPass.Initial)
                                    userInteracted = true
                                }
                            }
                        }
                        .testTag("floating_connection_popup_card")
                ) {
                    Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // 1. Top Header: Clean Device Title + Accessible High-Contrast Battery Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = device.name,
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.2).sp
                            ),
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )

                        CompactLiveBatteryPill(
                            level = level,
                            isCharging = isChargingLive,
                            isDisconnected = isDisconnectedPopup,
                            isLow = isLowLive,
                            isLightSheet = isLightSheet,
                            accentColor = accent,
                            canRefresh = !device.macAddress.isNullOrBlank() && !isDisconnectedPopup,
                            animationKey = sessionKey,
                            onRefresh = {
                                userInteracted = true
                                onRefreshBattery(device)
                            }
                        )
                    }

                    // 2. Centered Hero Product Showcase (shifted slightly up for balanced vertical anchor)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(showcaseHeight),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isPairingCelebration) {
                            SonicLockInAnimationLayer(
                                accentColor = accent,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        HardwareMockupDisplay(
                            formFactor = device.formFactor,
                            accentColor = resolvedTargetAccent,
                            glowIntensity = targetGlow,
                            customPhotoUri = device.customPhotoUri,
                            animateLevitation = !isDisconnectedPopup,
                            onLightSurface = isLightSheet,
                            contentDescription = "${device.name} preview",
                            modifier = Modifier
                                .size(mockupSize)
                                .graphicsLayer {
                                    val s = heroPopAnim.value
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    }

                    // 3. Balanced Status Caption
                    val updatedLabel = device.batteryUpdatedRelativeLabel()
                    val updatedSuffix = if (level != null && updatedLabel != null) " · $updatedLabel" else ""
                    val statusCaption = when (triggerReason) {
                        PopupTriggerReason.PAIRING -> "Just paired · ${device.brand} audio ready$updatedSuffix."
                        PopupTriggerReason.DISCONNECTED -> if (level != null) {
                            "Bluetooth disconnected · Last known $level%$updatedSuffix."
                        } else {
                            "Bluetooth disconnected · Battery unavailable."
                        }
                        PopupTriggerReason.LOW_BATTERY -> if (level != null) {
                            "Battery is low ($level%)$updatedSuffix — charge soon."
                        } else {
                            "Battery is low — charge soon."
                        }
                        PopupTriggerReason.CONNECTED -> when {
                            isChargingLive && level != null -> "Connected · Charging ($level%)$updatedSuffix."
                            isChargingLive -> "Connected · Charging."
                            level != null && isLowLive -> "Connected · Battery low ($level%)$updatedSuffix, charge soon."
                            level != null -> "Connected · ${device.brand} audio ready$updatedSuffix."
                            !device.macAddress.isNullOrBlank() -> "Connected · Battery unavailable."
                            else -> "Ready · ${device.brand} audio profile."
                        }
                    }

                    Text(
                        text = statusCaption,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            fontWeight = if (isLowLive) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        color = if (isLowLive) accent else secondaryTextColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                top = 6.dp,
                                bottom = if (showEarbudCells) 12.dp else 18.dp
                            )
                    )

                    // 4. Individual Left / Right Battery Strip for Wireless Earbuds
                    if (showEarbudCells) {
                        val leftLevel = device.leftBattery
                        val rightLevel = device.rightBattery

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            MiniCellChip(
                                label = "Left",
                                accessibleName = "Left earbud",
                                percent = leftLevel,
                                isLightSheet = isLightSheet,
                                accentColor = accent,
                                lowThreshold = device.lowBatteryThreshold,
                                animationKey = sessionKey,
                                modifier = Modifier
                                    .weight(1f)
                                    .enterStagger(0, distanceDp = 8f)
                            )
                            MiniCellChip(
                                label = "Right",
                                accessibleName = "Right earbud",
                                percent = rightLevel,
                                isLightSheet = isLightSheet,
                                accentColor = accent,
                                lowThreshold = device.lowBatteryThreshold,
                                animationKey = sessionKey,
                                modifier = Modifier
                                    .weight(1f)
                                    .enterStagger(1, distanceDp = 8f)
                            )
                        }
                    }

                    // 5. Symmetrical Two-Pill Bottom Bar (Subtle Secondary Pill + Solid Filled Primary CTA)
                    val primaryButtonLabel = when (triggerReason) {
                        PopupTriggerReason.PAIRING -> "Replay FX"
                        PopupTriggerReason.DISCONNECTED -> if (onOpenBluetoothSettings != null) "Connect" else "Details"
                        PopupTriggerReason.LOW_BATTERY -> "Details"
                        PopupTriggerReason.CONNECTED -> "Customize"
                    }
                    val primaryFillColor = if (isDisconnectedPopup) {
                        if (isLightSheet) PureSheetBlue else adapted.accentColor
                    } else {
                        accent
                    }
                    val primaryOnFillColor = primaryFillColor.contrastOnAccent()

                    val closeInteraction = remember { MutableInteractionSource() }
                    val closePressed by closeInteraction.collectIsPressedAsState()
                    val closeScale by animateFloatAsState(
                        targetValue = if (closePressed && !reducedMotion) 0.96f else 1f,
                        animationSpec = Motion.snappySpring(),
                        label = "popup_close_press_scale"
                    )

                    val primaryInteraction = remember { MutableInteractionSource() }
                    val primaryPressed by primaryInteraction.collectIsPressedAsState()
                    val primaryScale by animateFloatAsState(
                        targetValue = if (primaryPressed && !reducedMotion) 0.96f else 1f,
                        animationSpec = Motion.snappySpring(),
                        label = "popup_primary_press_scale"
                    )

                    val secondaryPillBg = if (isLightSheet) {
                        Color(0xFFEEF1F7)
                    } else {
                        MatteElevated.copy(alpha = 0.94f)
                    }
                    val secondaryPillBorder = if (isLightSheet) {
                        PureSheetDivider
                    } else {
                        MachinedBorder
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Left: Matching rounded secondary pill for "Close"
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .graphicsLayer {
                                    scaleX = closeScale
                                    scaleY = closeScale
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(secondaryPillBg)
                                .border(1.dp, secondaryPillBorder, RoundedCornerShape(18.dp))
                                .clickable(
                                    interactionSource = closeInteraction,
                                    indication = ripple(bounded = true, color = accent),
                                    role = Role.Button,
                                    onClick = { dismissSmoothly() }
                                )
                                .testTag("popup_close_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.action_close),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = primaryTextColor
                            )
                        }

                        // Right: Solid filled primary CTA with WCAG-checked contrast text
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .graphicsLayer {
                                    scaleX = primaryScale
                                    scaleY = primaryScale
                                }
                                .clip(RoundedCornerShape(18.dp))
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            primaryFillColor,
                                            primaryFillColor.copy(alpha = 0.88f)
                                        )
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = StudioWhite.copy(alpha = if (isLightSheet) 0.22f else 0.24f),
                                    shape = RoundedCornerShape(18.dp)
                                )
                                .clickable(
                                    interactionSource = primaryInteraction,
                                    indication = ripple(bounded = true, color = primaryOnFillColor),
                                    role = Role.Button,
                                    onClick = {
                                        userInteracted = true
                                        when (triggerReason) {
                                            PopupTriggerReason.PAIRING -> onReplayPairingFx()
                                            PopupTriggerReason.DISCONNECTED -> {
                                                if (onOpenBluetoothSettings != null) {
                                                    onOpenBluetoothSettings()
                                                } else {
                                                    onCustomizeTheme(device)
                                                }
                                            }
                                            PopupTriggerReason.CONNECTED -> onCustomizeTheme(device)
                                            PopupTriggerReason.LOW_BATTERY -> {
                                                if (onOpenLowBatteryDetails != null) {
                                                    onOpenLowBatteryDetails(device)
                                                } else {
                                                    onCustomizeTheme(device)
                                                }
                                            }
                                        }
                                    }
                                )
                                .testTag("popup_primary_action_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = primaryButtonLabel,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = primaryOnFillColor
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * Computes an accessibility-safe popup auto-dismiss timeout:
 * - Returns null while TalkBack touch exploration is active so screen-reader users never lose the card mid-read.
 * - On Android 10+ (API 29+), honors the user's "Time to take action" setting via AccessibilityManager.getRecommendedTimeoutMillis.
 */
@VisibleForTesting
internal fun resolveAccessiblePopupTimeoutMs(
    context: Context,
    baseTimeoutMs: Long?
): Long? {
    if (baseTimeoutMs == null) return null
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        ?: return baseTimeoutMs
    if (am.isTouchExplorationEnabled) {
        return null
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val flags = AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS
        val recommended = am.getRecommendedTimeoutMillis(
            baseTimeoutMs.coerceIn(1L, Int.MAX_VALUE.toLong()).toInt(),
            flags
        )
        if (recommended <= 0) return baseTimeoutMs
        return recommended.toLong().coerceAtLeast(baseTimeoutMs)
    }
    return baseTimeoutMs
}
