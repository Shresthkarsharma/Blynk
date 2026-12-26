package com.example.ui.popup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ChargingEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

internal val PureSheetSurface = Color(0xFFFCFDFF)
internal val PureSheetPeekTab = Color(0xFFDDE1EA)
internal val PureSheetInk = Color(0xFF111318)
internal val PureSheetMuted = Color(0xFF5A6170)
internal val PureSheetDivider = Color(0xFFE5E8F0)
internal val PureSheetChipBg = Color(0xFFF1F4FA)
internal val PureSheetEmber = Color(0xFFD93025)
internal val PureSheetBlue = Color(0xFF1A73E8)

@Composable
internal fun CompactLiveBatteryPill(
    level: Int?,
    isCharging: Boolean,
    isDisconnected: Boolean,
    isLow: Boolean,
    isLightSheet: Boolean,
    accentColor: Color,
    canRefresh: Boolean,
    onRefresh: () -> Unit,
    animationKey: Any = Unit
) {
    val reducedMotion = rememberReducedMotion()
    val sweepAnim = remember(animationKey) {
        Animatable(if (reducedMotion || level == null) (level ?: 0) / 100f else 0f)
    }
    var sweptOnce by remember(animationKey) { mutableStateOf(reducedMotion) }

    LaunchedEffect(animationKey, level, reducedMotion) {
        val target = (level?.coerceIn(0, 100) ?: 0) / 100f
        if (reducedMotion) {
            sweepAnim.snapTo(target)
            sweptOnce = true
        } else if (level != null) {
            sweepAnim.animateTo(
                targetValue = target,
                animationSpec = if (!sweptOnce) Motion.batterySweepTween() else Motion.emphasizedTween()
            )
            sweptOnce = true
        }
    }

    val pendingAlphaState: State<Float> = if (level == null && !isDisconnected && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "pill_pending_pulse")
        transition.animateFloat(
            initialValue = 0.30f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(
                animation = tween(1000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pill_pulse_alpha"
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }

    val chipBg = if (isLightSheet) PureSheetChipBg else MatteElevated.copy(alpha = 0.96f)
    val chipBorder = when {
        isLow -> accentColor.copy(alpha = 0.62f)
        isLightSheet -> PureSheetDivider
        else -> MachinedBorder
    }
    val ringTrackColor = if (isLightSheet) Color(0xFFC5CCD9) else Color.White.copy(alpha = 0.26f)
    val tintColor = when {
        isDisconnected -> if (isLightSheet) PureSheetMuted else TechnicalSlate
        isCharging -> ChargingEmerald
        else -> accentColor
    }
    val numberColor = when {
        isLow -> tintColor
        isDisconnected -> if (isLightSheet) PureSheetMuted else TechnicalSlate
        isLightSheet -> PureSheetInk
        else -> StudioWhite
    }

    val batterySemanticLabel = when {
        level != null && isDisconnected -> "Last known battery $level percent, disconnected"
        level != null && isLow -> "Low battery, $level percent"
        level != null && isCharging -> "Battery level $level percent, charging"
        level != null -> "Battery level $level percent"
        isDisconnected -> "Disconnected, battery unavailable"
        canRefresh -> "Battery unavailable, tap to refresh"
        else -> "Battery unavailable"
    }

    val pillInteraction = remember { MutableInteractionSource() }
    val pillPressed by pillInteraction.collectIsPressedAsState()
    val pillScale by animateFloatAsState(
        targetValue = if (canRefresh && pillPressed && !reducedMotion) 0.94f else 1f,
        animationSpec = Motion.snappySpring(),
        label = "battery_pill_press_scale"
    )

    Box(
        modifier = Modifier
            .widthIn(min = 48.dp)
            .heightIn(min = 48.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = batterySemanticLabel
                if (level != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = level.coerceIn(0, 100) / 100f,
                        range = 0f..1f
                    )
                }
            }
            .then(
                if (canRefresh) {
                    Modifier.clickable(
                        interactionSource = pillInteraction,
                        indication = null,
                        role = Role.Button,
                        onClick = onRefresh
                    )
                } else {
                    Modifier
                }
            )
            .testTag("popup_refresh_battery_button"),
        contentAlignment = Alignment.CenterEnd
    ) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pillScale
                    scaleY = pillScale
                }
                .heightIn(min = 36.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(chipBg)
                .border(1.dp, chipBorder, RoundedCornerShape(999.dp))
                .then(
                    if (canRefresh) {
                        Modifier.indication(pillInteraction, ripple(bounded = true, color = tintColor))
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
        when {
            isDisconnected -> Icon(
                imageVector = if (level != null) Icons.Default.Schedule else Icons.Default.BluetoothDisabled,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(16.dp)
            )
            isLow -> Icon(
                imageVector = Icons.Default.BatteryAlert,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(17.dp)
            )
            isCharging -> Icon(
                imageVector = Icons.Default.Bolt,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier.size(17.dp)
            )
            level != null -> {
                Canvas(modifier = Modifier.size(20.dp)) {
                    val strokePx = 3.2.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    val topLeft = Offset(inset, inset)
                    val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)
                    val sweep = 360f * sweepAnim.value.coerceIn(0f, 1f)
                    drawArc(
                        color = ringTrackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )
                    if (sweep > 0f && !isLightSheet) {
                        drawArc(
                            color = tintColor.copy(alpha = 0.28f),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx + 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    drawArc(
                        color = tintColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = stroke
                    )
                }
            }
            else -> Icon(
                imageVector = Icons.Default.BluetoothConnected,
                contentDescription = null,
                tint = tintColor,
                modifier = Modifier
                    .size(16.dp)
                    .graphicsLayer { alpha = pendingAlphaState.value }
            )
        }

        if (level != null) {
            if (!sweptOnce && !reducedMotion) {
                val counting = (sweepAnim.value * 100f).roundToInt().coerceIn(0, level)
                Text(
                    text = "$counting%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                    color = numberColor,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            } else {
                AnimatedContent(
                    targetState = level,
                    transitionSpec = {
                        val rising = targetState >= initialState
                        (slideInVertically(Motion.fastTween()) { if (rising) it / 2 else -it / 2 } + fadeIn(Motion.fastTween())) togetherWith
                            (slideOutVertically(Motion.fastTween()) { if (rising) -it / 2 else it / 2 } + fadeOut(Motion.fastTween()))
                    },
                    label = "popup_pill_odometer"
                ) { pct ->
                    Text(
                        text = "$pct%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge,
                        color = numberColor,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }
        } else {
            Text(
                text = if (isDisconnected) "Off" else "N/A",
                style = MaterialTheme.typography.labelMedium,
                color = numberColor,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
        }
    }
}

@Composable
internal fun MiniCellChip(
    label: String,
    accessibleName: String,
    percent: Int?,
    isLightSheet: Boolean,
    accentColor: Color,
    lowThreshold: Int,
    modifier: Modifier = Modifier,
    animationKey: Any = Unit
) {
    val isLow = percent != null && percent < lowThreshold
    val valueColor = when {
        percent == null -> if (isLightSheet) PureSheetMuted else TechnicalSlate
        isLow -> if (isLightSheet) PureSheetEmber else LowBatteryEmber
        isLightSheet -> PureSheetInk
        else -> StudioWhite
    }
    val barFillColor = when {
        percent == null -> Color.Transparent
        isLow -> if (isLightSheet) PureSheetEmber else LowBatteryEmber
        else -> accentColor
    }
    val barTrackColor = if (isLightSheet) Color(0xFFD5DCE8) else Color.White.copy(alpha = 0.20f)
    val reducedMotion = rememberReducedMotion()
    val targetFill = (percent?.coerceIn(0, 100) ?: 0) / 100f
    val fillAnim = remember(animationKey) { Animatable(if (reducedMotion) targetFill else 0f) }
    LaunchedEffect(animationKey, targetFill, reducedMotion) {
        if (reducedMotion) {
            fillAnim.snapTo(targetFill)
        } else {
            fillAnim.animateTo(targetFill, Motion.batterySweepTween())
        }
    }
    val cellSemanticLabel = if (percent != null) {
        if (isLow) "$accessibleName low battery, $percent percent" else "$accessibleName $percent percent"
    } else {
        "$accessibleName battery unavailable"
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isLightSheet) PureSheetChipBg else MatteElevated.copy(alpha = 0.92f))
            .border(1.dp, if (isLightSheet) PureSheetDivider else MachinedBorder, RoundedCornerShape(14.dp))
            .semantics(mergeDescendants = true) {
                contentDescription = cellSemanticLabel
                if (percent != null) {
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = percent.coerceIn(0, 100) / 100f,
                        range = 0f..1f
                    )
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (isLightSheet) PureSheetMuted else TechnicalSlate,
                modifier = Modifier.clearAndSetSemantics {}
            )
            Text(
                text = percent?.let { "$it%" } ?: "--",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                color = valueColor,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        ) {
            val r = size.height / 2f
            drawRoundRect(
                color = barTrackColor,
                cornerRadius = CornerRadius(r, r)
            )
            val fill = fillAnim.value.coerceIn(0f, 1f)
            if (percent != null && fill > 0f) {
                drawRoundRect(
                    color = barFillColor,
                    size = Size(width = (size.width * fill).coerceAtLeast(size.height), height = size.height),
                    cornerRadius = CornerRadius(r, r)
                )
            }
        }
    }
}

@Composable
internal fun SonicLockInAnimationLayer(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    if (reducedMotion) {
        Canvas(modifier = modifier) {
            val radius = size.minDimension * 0.39f
            drawCircle(
                color = accentColor.copy(alpha = 0.35f),
                radius = radius,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "sonic_lock_in")
    val wave1State = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1950, easing = Motion.EmphasizedDecelerate),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave1"
    )
    val wave2State = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1950, delayMillis = 650, easing = Motion.EmphasizedDecelerate),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave2"
    )
    val wave3State = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1950, delayMillis = 1300, easing = Motion.EmphasizedDecelerate),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave3"
    )
    val orbitAngleState = transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "orbit_angle"
    )
    val corePulseState = transition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    Canvas(modifier = modifier) {
        val maxRadius = size.minDimension * 0.50f
        val coreRadius = maxRadius * 0.64f * corePulseState.value
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.24f),
                    accentColor.copy(alpha = 0.07f),
                    Color.Transparent
                ),
                center = center,
                radius = coreRadius
            ),
            radius = coreRadius,
            center = center
        )

        listOf(wave1State.value, wave2State.value, wave3State.value).forEach { w ->
            if (w > 0f && w < 1f) {
                val radius = maxRadius * (0.28f + 0.72f * w)
                val alpha = (1f - w).coerceIn(0f, 1f) * 0.54f
                drawCircle(
                    color = accentColor.copy(alpha = alpha),
                    radius = radius,
                    center = center,
                    style = Stroke(width = (2.8f * (1f - w) + 0.9f).dp.toPx())
                )
            }
        }

        val orbitAngle = orbitAngleState.value
        val orbitRadius = maxRadius * 0.78f
        val topLeft = Offset(center.x - orbitRadius, center.y - orbitRadius)
        val arcSize = Size(orbitRadius * 2f, orbitRadius * 2f)
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor.copy(alpha = 0.28f),
                    accentColor,
                    Color.Transparent
                ),
                center = center
            ),
            startAngle = orbitAngle,
            sweepAngle = 115f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
        )
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    Color.Transparent,
                    accentColor.copy(alpha = 0.18f),
                    accentColor.copy(alpha = 0.68f),
                    Color.Transparent
                ),
                center = center
            ),
            startAngle = -orbitAngle + 180f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = Offset(center.x - orbitRadius * 0.86f, center.y - orbitRadius * 0.86f),
            size = Size(orbitRadius * 1.72f, orbitRadius * 1.72f),
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}
