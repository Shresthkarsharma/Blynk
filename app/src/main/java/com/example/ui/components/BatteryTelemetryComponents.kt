package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceProfile
import com.example.ui.theme.ChargingEmerald
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.PairingAmber
import com.example.ui.theme.SpecularHighlight
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.roundToInt

fun batteryAccentColor(level: Int?, defaultAccent: Color, threshold: Int = 20): Color = when {
    level == null -> TechnicalSlate
    level < threshold -> LowBatteryEmber
    else -> defaultAccent
}

@Composable
fun StatusBadgePill(
    status: ConnectionStatus,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val (label, targetDotColor) = when (status) {
        ConnectionStatus.CONNECTED -> stringResource(R.string.status_connected) to accentColor
        ConnectionStatus.PAIRING -> stringResource(R.string.status_pairing) to PairingAmber
        ConnectionStatus.DISCONNECTED -> stringResource(R.string.status_disconnected) to TechnicalSlate
    }
    val dotColor by animateColorAsState(
        targetValue = targetDotColor,
        animationSpec = Motion.standardTween(),
        label = "status_pill_tint"
    )

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = dotColor,
            maxLines = 1
        )
    }
}

@Composable
fun AnimatedBatteryRing(
    label: String,
    percent: Int?,
    accentColor: Color,
    modifier: Modifier = Modifier,
    ringSize: Dp = 74.dp,
    isCharging: Boolean = false,
    lowThreshold: Int = 20,
    isStale: Boolean = false,
    isPendingReading: Boolean = false,
    animateInitialSweep: Boolean = false,
    onLightSurface: Boolean = false
) {
    val reducedMotion = rememberReducedMotion()
    val targetFraction = (percent?.coerceIn(0, 100) ?: 0) / 100f

    // Reveal once when animateInitialSweep is enabled; subsequent updates animate smoothly from old -> new.
    val ringProgress = remember {
        Animatable(if (animateInitialSweep && !reducedMotion) 0f else targetFraction)
    }
    var hasCompletedInitialSweep by remember { mutableStateOf(!animateInitialSweep || reducedMotion) }
    var isCountingUp by remember { mutableStateOf(animateInitialSweep && !reducedMotion && percent != null) }

    LaunchedEffect(targetFraction, percent, reducedMotion) {
        if (reducedMotion) {
            ringProgress.snapTo(targetFraction)
            hasCompletedInitialSweep = true
            isCountingUp = false
            return@LaunchedEffect
        }
        val shouldSweepCount = !hasCompletedInitialSweep && percent != null
        isCountingUp = shouldSweepCount
        ringProgress.animateTo(
            targetValue = targetFraction,
            animationSpec = if (shouldSweepCount) Motion.batterySweepTween() else Motion.emphasizedTween()
        )
        if (percent != null) {
            hasCompletedInitialSweep = true
        }
        isCountingUp = false
    }

    // One gentle pulse on arrival below threshold, then settle (warning icon stays static).
    val isLow = percent != null && percent < lowThreshold && !isCharging && !isStale
    val lowPulse = remember { Animatable(0f) }
    var wasLow by remember { mutableStateOf(false) }
    LaunchedEffect(isLow, reducedMotion) {
        if (isLow && !wasLow && !reducedMotion) {
            lowPulse.snapTo(0f)
            lowPulse.animateTo(1f, Motion.standardTween())
            lowPulse.animateTo(0f, Motion.emphasizedTween())
        } else if (!isLow) {
            lowPulse.snapTo(0f)
        }
        wasLow = isLow
    }

    // Soft breathing ring while connected and waiting for a late battery reading (read in Canvas DrawScope).
    val unknownPulseAlphaState: State<Float> = if (percent == null && isPendingReading && !reducedMotion) {
        val transition = rememberInfiniteTransition(label = "pending_battery_pulse")
        transition.animateFloat(
            initialValue = 0.20f,
            targetValue = 0.62f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pending_ring_alpha"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

    val ringOpacityState = animateFloatAsState(
        targetValue = if (isStale) 0.54f else 1f,
        animationSpec = Motion.standardTween(),
        label = "stale_ring_opacity"
    )

    val targetActiveColor = when {
        isStale -> TechnicalSlate
        isCharging -> ChargingEmerald
        else -> batteryAccentColor(percent, accentColor, lowThreshold)
    }
    val activeColorState = animateColorAsState(
        targetValue = targetActiveColor,
        animationSpec = Motion.ambientSpring(),
        label = "battery_ring_color"
    )

    val accessibilitySummary = buildString {
        if (label.isNotBlank()) append("$label ")
        append(percent?.let { "battery $it percent" } ?: "battery unavailable")
        if (isStale) append(", last known")
        else if (isCharging) append(", charging")
        else if (isLow) append(", low battery")
    }

    Column(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = accessibilitySummary
            if (percent != null) {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current = percent.coerceIn(0, 100).toFloat(),
                    range = 0f..100f
                )
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(ringSize)
                .graphicsLayer {
                    alpha = ringOpacityState.value
                    val pulseScale = 1f + (lowPulse.value * 0.06f)
                    scaleX = pulseScale
                    scaleY = pulseScale
                },
            contentAlignment = Alignment.Center
        ) {
            val trackColor = if (onLightSurface) Color(0xFFDCE1EC) else MachinedBorder
            val isCompactRing = ringSize <= 52.dp
            val strokeWidthDp = if (isCompactRing) 4.2.dp else 6.dp
            Canvas(modifier = Modifier.size(ringSize)) {
                val baseStroke = Stroke(width = strokeWidthDp.toPx(), cap = StrokeCap.Round)
                drawArc(
                    color = trackColor,
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    style = baseStroke
                )
                if (percent == null && isPendingReading) {
                    val pulseAlpha = if (reducedMotion) 0.35f else unknownPulseAlphaState.value
                    drawArc(
                        color = accentColor.copy(alpha = pulseAlpha),
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidthDp.toPx(), cap = StrokeCap.Round)
                    )
                } else {
                    val progress = ringProgress.value
                    if (progress > 0f) {
                        val activeColor = activeColorState.value
                        val haloBase = if (isCompactRing) 7.5f else 10f
                        val haloWidth = (haloBase + lowPulse.value * 4.5f).dp.toPx()
                        val haloAlpha = (0.24f + lowPulse.value * 0.28f).coerceAtMost(0.6f)
                        drawArc(
                            color = activeColor.copy(alpha = haloAlpha),
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = Stroke(width = haloWidth, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = activeColor,
                            startAngle = -90f,
                            sweepAngle = 360f * progress,
                            useCenter = false,
                            style = baseStroke
                        )
                    }
                }
            }

            val percentTextStyle = if (isCompactRing) {
                MaterialTheme.typography.labelMedium.copy(fontSize = 11.sp, letterSpacing = 0.sp)
            } else {
                MaterialTheme.typography.titleMedium
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!isCompactRing && isCharging && !isStale) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = ChargingEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                } else if (!isCompactRing && isLow) {
                    // Static warning icon — low-battery cue is handled by the one-shot ring pulse.
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = LowBatteryEmber,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                }

                val mutedTextColor = if (onLightSurface) Color(0xFF5A6170) else TechnicalSlate
                val primaryTextColor = if (onLightSurface) Color(0xFF111318) else StudioWhite
                val textColor = when {
                    isStale -> mutedTextColor
                    isLow -> LowBatteryEmber
                    else -> primaryTextColor
                }
                if (isCountingUp && percent != null) {
                    val rolling = (ringProgress.value * 100f).roundToInt().coerceIn(0, percent)
                    Text(
                        text = "$rolling%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = percentTextStyle,
                        color = textColor,
                        maxLines = 1
                    )
                } else {
                    OdometerPercentText(
                        percent = percent,
                        color = textColor,
                        textStyle = percentTextStyle,
                        reducedMotion = reducedMotion
                    )
                }
            }
        }
        if (label.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (onLightSurface) Color(0xFF5A6170) else TechnicalSlate
            )
        }
    }
}

/** Odometer-style vertical digit roll when live battery changes by small increments. */
@Composable
private fun OdometerPercentText(
    percent: Int?,
    color: Color,
    textStyle: TextStyle,
    reducedMotion: Boolean
) {
    if (reducedMotion) {
        Text(
            text = percent?.let { "$it%" } ?: "--",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = textStyle,
            color = color,
            maxLines = 1
        )
        return
    }

    AnimatedContent(
        targetState = percent,
        transitionSpec = {
            val rising = (targetState ?: 0) >= (initialState ?: 0)
            val enterOffset = if (rising) { h: Int -> h / 2 } else { h: Int -> -h / 2 }
            val exitOffset = if (rising) { h: Int -> -h / 2 } else { h: Int -> h / 2 }
            (slideInVertically(Motion.fastTween(), enterOffset) + fadeIn(Motion.fastTween())) togetherWith
                (slideOutVertically(Motion.fastTween(), exitOffset) + fadeOut(Motion.fastTween()))
        },
        label = "odometer_battery_percent"
    ) { value ->
        Text(
            text = value?.let { "$it%" } ?: "--",
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            style = textStyle,
            color = color,
            maxLines = 1
        )
    }
}

@Composable
fun DeviceBatteryMeterSection(
    device: DeviceProfile,
    accentColor: Color,
    modifier: Modifier = Modifier,
    animateInitialSweep: Boolean = false,
    onLightSurface: Boolean = false
) {
    val isStaleDisconnected = device.connectionStatus == ConnectionStatus.DISCONNECTED
    val isPendingReading = device.connectionStatus != ConnectionStatus.DISCONNECTED && device.effectiveBattery == null
    val freshnessLabel = device.batteryFreshnessLabel()
    val reducedMotion = rememberReducedMotion()
    val containerColor = if (onLightSurface) Color(0xFFF3F5FA) else MatteElevated.copy(alpha = 0.72f)
    val containerBorder = if (onLightSurface) Color(0xFFE3E7F0) else MachinedBorder.copy(alpha = 0.65f)
    val mutedColor = if (onLightSurface) Color(0xFF5A6170) else TechnicalSlate
    val barTrackColor = if (onLightSurface) Color(0xFFD5DCE8) else Color.White.copy(alpha = 0.16f)

    if (device.hasSplitCellTelemetry) {
        val connectedCells = buildList {
            device.leftBattery?.let { add(Triple("LEFT", it, accentColor)) }
            device.rightBattery?.let { add(Triple("RIGHT", it, accentColor)) }
        }
        Column(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(containerColor)
                .border(1.dp, containerBorder, RoundedCornerShape(18.dp))
                .padding(vertical = 12.dp, horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                connectedCells.forEach { (label, level, cellAccent) ->
                    AnimatedBatteryRing(
                        label = label,
                        percent = level,
                        accentColor = cellAccent,
                        isCharging = device.isCharging && !isStaleDisconnected,
                        lowThreshold = device.lowBatteryThreshold,
                        isStale = isStaleDisconnected,
                        isPendingReading = isPendingReading,
                        animateInitialSweep = animateInitialSweep,
                        onLightSurface = onLightSurface
                    )
                }
            }
            FreshnessStatusLabel(
                label = freshnessLabel,
                isStale = isStaleDisconnected,
                color = if (isStaleDisconnected) mutedColor else accentColor
            )
        }
    } else {
        val level = device.effectiveBattery
        val targetBarColor = when {
            level == null || isStaleDisconnected -> mutedColor
            device.isCharging -> ChargingEmerald
            else -> batteryAccentColor(level, accentColor, device.lowBatteryThreshold)
        }
        val barColorState = animateColorAsState(
            targetValue = targetBarColor,
            animationSpec = Motion.ambientSpring(),
            label = "single_bar_color"
        )
        val targetFraction = ((level ?: 0).coerceIn(0, 100)) / 100f
        val barProgress = remember {
            Animatable(if (animateInitialSweep && !reducedMotion) 0f else targetFraction)
        }
        var barRevealed by remember { mutableStateOf(!animateInitialSweep || reducedMotion) }
        LaunchedEffect(targetFraction, level, reducedMotion) {
            if (reducedMotion) {
                barProgress.snapTo(targetFraction)
                barRevealed = true
            } else {
                val initial = !barRevealed && level != null
                barProgress.animateTo(
                    targetValue = targetFraction,
                    animationSpec = if (initial) Motion.batterySweepTween() else Motion.emphasizedTween()
                )
                if (level != null) barRevealed = true
            }
        }
        val barOpacityState = animateFloatAsState(
            targetValue = if (isStaleDisconnected) 0.56f else 1f,
            animationSpec = Motion.standardTween(),
            label = "single_bar_opacity"
        )

        Row(
            modifier = modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(containerColor)
                .border(1.dp, containerBorder, RoundedCornerShape(18.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AnimatedBatteryRing(
                label = "",
                percent = level,
                accentColor = accentColor,
                ringSize = 56.dp,
                isCharging = device.isCharging && !isStaleDisconnected,
                lowThreshold = device.lowBatteryThreshold,
                isStale = isStaleDisconnected,
                isPendingReading = isPendingReading,
                animateInitialSweep = animateInitialSweep,
                onLightSurface = onLightSurface
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = device.singleConnectedBatteryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = mutedColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    )
                    FreshnessStatusLabel(
                        label = freshnessLabel,
                        isStale = isStaleDisconnected && level != null,
                        color = barColorState.value
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(barTrackColor)
                        .drawBehind {
                            val fillWidth = size.width * barProgress.value.coerceIn(0f, 1f)
                            if (fillWidth > 0f) {
                                val fillColor = barColorState.value.copy(alpha = barOpacityState.value)
                                drawRoundRect(
                                    color = fillColor,
                                    size = Size(fillWidth, size.height),
                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                )
                            }
                        }
                        .semantics {
                            contentDescription = level?.let { "Battery bar $it percent" } ?: "Battery level unavailable"
                            if (level != null) {
                                progressBarRangeInfo = ProgressBarRangeInfo(
                                    current = level.coerceIn(0, 100).toFloat(),
                                    range = 0f..100f
                                )
                            }
                        }
                )
            }
        }
    }
}

@Composable
private fun FreshnessStatusLabel(
    label: String,
    isStale: Boolean,
    color: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AnimatedVisibility(
            visible = isStale,
            enter = fadeIn(Motion.standardTween()),
            exit = fadeOut(Motion.fastTween())
        ) {
            Icon(
                imageVector = Icons.Default.Schedule,
                contentDescription = null,
                tint = TechnicalSlate,
                modifier = Modifier.size(12.dp)
            )
        }
        AnimatedContent(
            targetState = label,
            transitionSpec = { fadeIn(Motion.standardTween()) togetherWith fadeOut(Motion.fastTween()) },
            label = "freshness_label_transition"
        ) { text ->
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = color,
                maxLines = 1
            )
        }
    }
}
