package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.DeviceFormFactor
import com.example.data.model.GifFrameStyle
import com.example.data.prefs.AppPreferences
import com.example.security.InputSanitizer
import com.example.ui.theme.BlynkLavender
import com.example.ui.theme.Motion
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.rememberReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val FrameShapeCyber = RoundedCornerShape(14.dp)
private val FrameShapePolaroid = RoundedCornerShape(18.dp)
private val FrameShapePolaroidInner = RoundedCornerShape(13.dp)
private val FrameShapeMinimal = RoundedCornerShape(22.dp)
private val FrameShapeSonic = RoundedCornerShape(24.dp)
private val FrameShapeAurora = RoundedCornerShape(26.dp)
private val FrameShapeChrome = RoundedCornerShape(28.dp)
private val FrameShapeCapsule = RoundedCornerShape(36.dp)
private val FrameShapeCapsuleInner = RoundedCornerShape(30.dp)
private val FrameShapeCassette = RoundedCornerShape(14.dp)
private val FrameShapeCassetteInner = RoundedCornerShape(9.dp)
private val FrameShapeFilmInner = RoundedCornerShape(8.dp)

private val PrismHexShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val cut = size.minDimension * 0.21f
    moveTo(cut, 0f)
    lineTo(w - cut, 0f)
    lineTo(w, cut)
    lineTo(w, h - cut)
    lineTo(w - cut, h)
    lineTo(cut, h)
    lineTo(0f, h - cut)
    lineTo(0f, cut)
    close()
}

private val DiamondCutShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val cut = size.minDimension * 0.28f
    moveTo(cut, 0f)
    lineTo(w - cut, 0f)
    lineTo(w, cut)
    lineTo(w, h - cut)
    lineTo(w - cut, h)
    lineTo(cut, h)
    lineTo(0f, h - cut)
    lineTo(0f, cut)
    close()
}

private fun buildChamferOctagonPath(
    width: Float,
    height: Float,
    inset: Float,
    cutRatio: Float = 0.21f
): Path {
    val left = inset
    val top = inset
    val right = (width - inset).coerceAtLeast(left)
    val bottom = (height - inset).coerceAtLeast(top)
    val cut = (minOf(right - left, bottom - top) * cutRatio).coerceAtLeast(1f)
    return Path().apply {
        moveTo(left + cut, top)
        lineTo(right - cut, top)
        lineTo(right, top + cut)
        lineTo(right, bottom - cut)
        lineTo(right - cut, bottom)
        lineTo(left + cut, bottom)
        lineTo(left, bottom - cut)
        lineTo(left, top + cut)
        close()
    }
}

@Composable
fun HardwareMockupDisplay(
    formFactor: DeviceFormFactor,
    accentColor: Color,
    glowIntensity: Float,
    modifier: Modifier = Modifier,
    customPhotoUri: String? = null,
    animateLevitation: Boolean = true,
    instantColorTracking: Boolean = false,
    onLightSurface: Boolean = false,
    gifFrameStyleOverride: GifFrameStyle? = null,
    contentDescription: String = formFactor.displayName
) {
    val reducedMotion = rememberReducedMotion()
    val savedFrameStyle by AppPreferences.gifFrameStyle.collectAsStateWithLifecycle()
    val activeFrameStyle = gifFrameStyleOverride ?: savedFrameStyle

    val smoothAccentState = animateColorAsState(
        targetValue = accentColor,
        animationSpec = if (instantColorTracking) tween(0) else Motion.ambientSpring(),
        label = "mockup_accent"
    )
    val smoothGlowState = animateFloatAsState(
        targetValue = InputSanitizer.clampGlow(glowIntensity),
        animationSpec = if (instantColorTracking) tween(0) else Motion.ambientSpring(),
        label = "mockup_glow"
    )
    val context = LocalContext.current
    val safePhotoUri = remember(customPhotoUri, context.filesDir) {
        InputSanitizer.sanitizePhotoUri(customPhotoUri, context.filesDir)
    }
    var photoLoadFailed by remember(safePhotoUri) { mutableStateOf(false) }
    val isShowingCustomMedia = safePhotoUri != null && !photoLoadFailed
    val isShowingGif = isShowingCustomMedia && InputSanitizer.isGifUri(safePhotoUri)

    val shouldAnimate = animateLevitation && !reducedMotion
    val needsSweep = shouldAnimate && isShowingCustomMedia && activeFrameStyle.isAnimatedFrame
    val needsFloat = shouldAnimate && !isShowingGif
    val needsGlowPulse = shouldAnimate && (!onLightSurface || !isShowingCustomMedia)

    val floatOffsetState: State<Float>
    val glowPulseState: State<Float>
    val frameSweepAngleState: State<Float>
    if (needsFloat || needsGlowPulse || needsSweep) {
        val transition = rememberInfiniteTransition(label = "hardware_float")
        floatOffsetState = if (needsFloat) {
            transition.animateFloat(
                initialValue = -3.5f,
                targetValue = 3.5f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "levitation_y"
            )
        } else {
            remember { mutableFloatStateOf(0f) }
        }
        glowPulseState = if (needsGlowPulse) {
            transition.animateFloat(
                initialValue = 0.88f,
                targetValue = 1.07f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 2800, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "aura_pulse"
            )
        } else {
            remember { mutableFloatStateOf(1f) }
        }
        frameSweepAngleState = if (needsSweep) {
            transition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 4200, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "gif_frame_aurora_angle"
            )
        } else {
            remember { mutableFloatStateOf(0f) }
        }
    } else {
        floatOffsetState = remember { mutableFloatStateOf(0f) }
        glowPulseState = remember { mutableFloatStateOf(1f) }
        frameSweepAngleState = remember { mutableFloatStateOf(0f) }
    }

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // Read animated color, glow, and float offset inside DrawScope so animation invalidates draw, not composition.
        Canvas(modifier = Modifier.fillMaxSize()) {
            val smoothAccent = smoothAccentState.value
            val smoothGlow = smoothGlowState.value
            val floatOffsetDp = floatOffsetState.value
            val glowPulse = glowPulseState.value

            val auraRadius = size.minDimension * 0.50f * glowPulse
            val auraScale = if (onLightSurface) 0.28f else 1f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        smoothAccent.copy(alpha = 0.36f * smoothGlow * auraScale),
                        smoothAccent.copy(alpha = 0.12f * smoothGlow * auraScale),
                        Color.Transparent
                    ),
                    center = center,
                    radius = auraRadius
                ),
                radius = auraRadius,
                center = center
            )

            val heightRatio = ((floatOffsetDp + 3.5f) / 7f).coerceIn(0f, 1f)
            val shadowScale = 0.84f + (0.16f * heightRatio)
            val shadowW = size.width * 0.44f * shadowScale
            val shadowH = size.height * 0.065f * shadowScale
            drawOval(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.Black.copy(alpha = if (onLightSurface) 0.22f else 0.55f),
                        smoothAccent.copy(alpha = if (onLightSurface) 0.04f else 0.16f * smoothGlow),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height * 0.90f),
                    radius = shadowW * 0.65f
                ),
                topLeft = Offset((size.width - shadowW) / 2f, size.height * 0.87f),
                size = Size(shadowW, shadowH)
            )
        }

        if (safePhotoUri != null && !photoLoadFailed) {
            val targetFramePadding = when (activeFrameStyle) {
                GifFrameStyle.STUDIO_POLAROID,
                GifFrameStyle.FILM_REEL,
                GifFrameStyle.RETRO_CASSETTE -> 10.dp
                GifFrameStyle.NEON_PORTAL,
                GifFrameStyle.CYBER_VISOR,
                GifFrameStyle.VINYL_DISC,
                GifFrameStyle.SONIC_WAVE,
                GifFrameStyle.RADAR_SWEEP,
                GifFrameStyle.SOLAR_ECLIPSE,
                GifFrameStyle.STARBURST_HALO -> 11.dp
                GifFrameStyle.AURORA_RING,
                GifFrameStyle.MINIMAL_EDGE,
                GifFrameStyle.PRISM_HEX,
                GifFrameStyle.LIQUID_CHROME,
                GifFrameStyle.FROST_CAPSULE,
                GifFrameStyle.DIAMOND_CUT -> 12.dp
            }
            val framePadding by animateDpAsState(
                targetValue = targetFramePadding,
                animationSpec = if (reducedMotion) tween(0) else Motion.snappySpring(),
                label = "gif_frame_outer_pad"
            )
            val clipShape = when (activeFrameStyle) {
                GifFrameStyle.NEON_PORTAL,
                GifFrameStyle.VINYL_DISC,
                GifFrameStyle.STARBURST_HALO,
                GifFrameStyle.RADAR_SWEEP,
                GifFrameStyle.SOLAR_ECLIPSE -> CircleShape
                GifFrameStyle.CYBER_VISOR,
                GifFrameStyle.FILM_REEL -> FrameShapeCyber
                GifFrameStyle.STUDIO_POLAROID -> FrameShapePolaroid
                GifFrameStyle.AURORA_RING -> FrameShapeAurora
                GifFrameStyle.MINIMAL_EDGE -> FrameShapeMinimal
                GifFrameStyle.PRISM_HEX -> PrismHexShape
                GifFrameStyle.SONIC_WAVE -> FrameShapeSonic
                GifFrameStyle.LIQUID_CHROME -> FrameShapeChrome
                GifFrameStyle.FROST_CAPSULE -> FrameShapeCapsule
                GifFrameStyle.RETRO_CASSETTE -> FrameShapeCassette
                GifFrameStyle.DIAMOND_CUT -> DiamondCutShape
            }
            val targetInnerHorizontalPad = when (activeFrameStyle) {
                GifFrameStyle.STUDIO_POLAROID -> 5.dp
                GifFrameStyle.VINYL_DISC -> 10.dp
                GifFrameStyle.FILM_REEL -> 11.dp
                GifFrameStyle.SONIC_WAVE -> 7.dp
                GifFrameStyle.LIQUID_CHROME -> 4.dp
                GifFrameStyle.STARBURST_HALO -> 8.dp
                GifFrameStyle.FROST_CAPSULE -> 6.dp
                GifFrameStyle.RADAR_SWEEP -> 5.dp
                GifFrameStyle.RETRO_CASSETTE -> 7.dp
                GifFrameStyle.SOLAR_ECLIPSE -> 6.dp
                GifFrameStyle.DIAMOND_CUT -> 5.dp
                else -> 0.dp
            }
            val targetInnerTopPad = when (activeFrameStyle) {
                GifFrameStyle.STUDIO_POLAROID -> 5.dp
                GifFrameStyle.VINYL_DISC -> 10.dp
                GifFrameStyle.FILM_REEL -> 3.dp
                GifFrameStyle.SONIC_WAVE -> 7.dp
                GifFrameStyle.LIQUID_CHROME -> 4.dp
                GifFrameStyle.STARBURST_HALO -> 8.dp
                GifFrameStyle.FROST_CAPSULE -> 6.dp
                GifFrameStyle.RADAR_SWEEP -> 5.dp
                GifFrameStyle.RETRO_CASSETTE -> 6.dp
                GifFrameStyle.SOLAR_ECLIPSE -> 6.dp
                GifFrameStyle.DIAMOND_CUT -> 5.dp
                else -> 0.dp
            }
            val targetInnerBottomPad = when (activeFrameStyle) {
                GifFrameStyle.STUDIO_POLAROID -> 11.dp
                GifFrameStyle.VINYL_DISC -> 10.dp
                GifFrameStyle.FILM_REEL -> 3.dp
                GifFrameStyle.SONIC_WAVE -> 7.dp
                GifFrameStyle.LIQUID_CHROME -> 4.dp
                GifFrameStyle.STARBURST_HALO -> 8.dp
                GifFrameStyle.FROST_CAPSULE -> 6.dp
                GifFrameStyle.RADAR_SWEEP -> 5.dp
                GifFrameStyle.RETRO_CASSETTE -> 12.dp
                GifFrameStyle.SOLAR_ECLIPSE -> 6.dp
                GifFrameStyle.DIAMOND_CUT -> 5.dp
                else -> 0.dp
            }
            val innerHorizontalPad by animateDpAsState(
                targetValue = targetInnerHorizontalPad,
                animationSpec = if (reducedMotion) tween(0) else Motion.snappySpring(),
                label = "gif_frame_inner_h_pad"
            )
            val innerTopPad by animateDpAsState(
                targetValue = targetInnerTopPad,
                animationSpec = if (reducedMotion) tween(0) else Motion.snappySpring(),
                label = "gif_frame_inner_top_pad"
            )
            val innerBottomPad by animateDpAsState(
                targetValue = targetInnerBottomPad,
                animationSpec = if (reducedMotion) tween(0) else Motion.snappySpring(),
                label = "gif_frame_inner_bottom_pad"
            )
            val innerClipShape = when (activeFrameStyle) {
                GifFrameStyle.STUDIO_POLAROID -> FrameShapePolaroidInner
                GifFrameStyle.FILM_REEL -> FrameShapeFilmInner
                GifFrameStyle.SONIC_WAVE -> FrameShapePolaroid
                GifFrameStyle.LIQUID_CHROME -> FrameShapeSonic
                GifFrameStyle.FROST_CAPSULE -> FrameShapeCapsuleInner
                GifFrameStyle.RETRO_CASSETTE -> FrameShapeCassetteInner
                else -> clipShape
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(framePadding)
                    .graphicsLayer {
                        translationY = if (isShowingGif) 0f else floatOffsetState.value * density
                    }
                    .clip(clipShape)
                    .drawWithContent {
                        drawContent()
                        val accent = smoothAccentState.value
                        val glow = smoothGlowState.value
                        val sweepAngle = frameSweepAngleState.value
                        drawGifMediaFrameOverlay(
                            style = activeFrameStyle,
                            accent = accent,
                            glow = glow,
                            sweepAngle = sweepAngle,
                            onLightSurface = onLightSurface
                        )
                    }
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = innerHorizontalPad,
                            end = innerHorizontalPad,
                            top = innerTopPad,
                            bottom = innerBottomPad
                        )
                        .clip(innerClipShape)
                ) {
                    if (isShowingGif) {
                        AnimatedGifImage(
                            uriString = safePhotoUri,
                            contentDescription = contentDescription,
                            animate = animateLevitation,
                            centerCrop = true,
                            maxDecodeDim = 480,
                            onError = { photoLoadFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        val photoRequest = remember(context, safePhotoUri) {
                            ImageRequest.Builder(context)
                                .data(safePhotoUri)
                                .size(512)
                                .crossfade(true)
                                .build()
                        }
                        AsyncImage(
                            model = photoRequest,
                            contentDescription = contentDescription,
                            contentScale = ContentScale.Crop,
                            onError = { photoLoadFailed = true },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationY = floatOffsetState.value * density
                    }
            ) {
                val smoothAccent = smoothAccentState.value
                val smoothGlow = smoothGlowState.value
                when (formFactor) {
                    DeviceFormFactor.STEM_BUDS -> drawStemBuds(smoothAccent, smoothGlow)
                    DeviceFormFactor.COMPACT_BUDS -> drawCompactBuds(smoothAccent, smoothGlow)
                    DeviceFormFactor.OVER_EAR -> drawOverEarHeadphones(smoothAccent, smoothGlow, isGaming = false)
                    DeviceFormFactor.ON_EAR -> drawOnEarHeadphones(smoothAccent, smoothGlow)
                    DeviceFormFactor.NECKBAND -> drawNeckband(smoothAccent, smoothGlow)
                    DeviceFormFactor.GAMING_HEADSET -> drawOverEarHeadphones(smoothAccent, smoothGlow, isGaming = true)
                    DeviceFormFactor.OPEN_EAR -> drawOpenEarClips(smoothAccent, smoothGlow)
                }
            }
        }
    }
}

private fun DrawScope.drawGifMediaFrameOverlay(
    style: GifFrameStyle,
    accent: Color,
    glow: Float,
    sweepAngle: Float,
    onLightSurface: Boolean
) {
    when (style) {
        GifFrameStyle.AURORA_RING -> {
            val radius = 26.dp.toPx()
            val cr = CornerRadius(radius, radius)
            val strokePx = 2.4.dp.toPx()
            val half = strokePx / 2f
            rotate(degrees = sweepAngle, pivot = center) {
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            accent,
                            BlynkLavender,
                            StudioWhite.copy(alpha = 0.92f),
                            accent.copy(alpha = 0.35f),
                            accent
                        ),
                        center = center
                    ),
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = cr,
                    style = Stroke(width = strokePx)
                )
            }
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, StudioWhite.copy(alpha = 0.55f), Color.Transparent)
                ),
                start = Offset(radius * 0.85f, strokePx),
                end = Offset(size.width - radius * 0.85f, strokePx),
                strokeWidth = 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        GifFrameStyle.CYBER_VISOR -> {
            val radius = 14.dp.toPx()
            val cr = CornerRadius(radius, radius)
            val thinPx = 1.dp.toPx()
            drawRoundRect(
                color = accent.copy(alpha = 0.28f),
                topLeft = Offset(thinPx / 2f, thinPx / 2f),
                size = Size(size.width - thinPx, size.height - thinPx),
                cornerRadius = cr,
                style = Stroke(width = thinPx)
            )
            val pad = 5.dp.toPx()
            val arm = (size.minDimension * 0.16f).coerceIn(10.dp.toPx(), 20.dp.toPx())
            val stroke = 2.4.dp.toPx()
            val c = accent.copy(alpha = 0.96f)
            drawLine(c, Offset(pad, pad), Offset(pad + arm, pad), stroke, StrokeCap.Round)
            drawLine(c, Offset(pad, pad), Offset(pad, pad + arm), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad - arm, pad), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width - pad, pad), Offset(size.width - pad, pad + arm), stroke, StrokeCap.Round)
            drawLine(c, Offset(pad, size.height - pad), Offset(pad + arm, size.height - pad), stroke, StrokeCap.Round)
            drawLine(c, Offset(pad, size.height - pad), Offset(pad, size.height - pad - arm), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - arm, size.height - pad), stroke, StrokeCap.Round)
            drawLine(c, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - arm), stroke, StrokeCap.Round)
        }

        GifFrameStyle.NEON_PORTAL -> {
            val outerStroke = 3.dp.toPx()
            val r = (size.minDimension / 2f) - outerStroke / 2f
            drawCircle(
                color = accent.copy(alpha = 0.34f * glow),
                radius = r - 1.dp.toPx(),
                center = center,
                style = Stroke(width = 6.dp.toPx())
            )
            rotate(degrees = sweepAngle, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            accent.copy(alpha = 0.42f),
                            accent,
                            StudioWhite.copy(alpha = 0.90f),
                            BlynkLavender,
                            accent.copy(alpha = 0.42f)
                        ),
                        center = center
                    ),
                    radius = r,
                    center = center,
                    style = Stroke(width = outerStroke)
                )
            }
        }

        GifFrameStyle.STUDIO_POLAROID -> {
            val radius = 18.dp.toPx()
            val cr = CornerRadius(radius, radius)
            val bezelColor = if (onLightSurface) Color(0xFFFFFFFF).copy(alpha = 0.92f) else Color(0xFF1A152C).copy(alpha = 0.92f)
            val borderColor = if (onLightSurface) Color(0xFFD5DCE8) else StudioWhite.copy(alpha = 0.28f)
            val bezelStroke = 5.dp.toPx()
            drawRoundRect(
                color = bezelColor,
                topLeft = Offset(bezelStroke / 2f, bezelStroke / 2f),
                size = Size(size.width - bezelStroke, size.height - bezelStroke),
                cornerRadius = cr,
                style = Stroke(width = bezelStroke)
            )
            val chinH = 10.dp.toPx()
            drawRect(
                color = bezelColor,
                topLeft = Offset(0f, size.height - chinH),
                size = Size(size.width, chinH)
            )
            drawLine(
                color = accent.copy(alpha = 0.85f),
                start = Offset(size.width * 0.36f, size.height - chinH * 0.45f),
                end = Offset(size.width * 0.64f, size.height - chinH * 0.45f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            val rimPx = 1.2.dp.toPx()
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(borderColor, accent.copy(alpha = 0.40f))),
                topLeft = Offset(rimPx / 2f, rimPx / 2f),
                size = Size(size.width - rimPx, size.height - rimPx),
                cornerRadius = cr,
                style = Stroke(width = rimPx)
            )
        }

        GifFrameStyle.MINIMAL_EDGE -> {
            val strokePx = 1.5.dp.toPx()
            val half = strokePx / 2f
            val radius = 22.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        accent.copy(alpha = 0.85f),
                        accent.copy(alpha = 0.25f)
                    )
                ),
                topLeft = Offset(half, half),
                size = Size(size.width - strokePx, size.height - strokePx),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = strokePx)
            )
        }

        GifFrameStyle.PRISM_HEX -> {
            val outerStroke = 2.6.dp.toPx()
            val outerPath = buildChamferOctagonPath(size.width, size.height, outerStroke / 2f)
            val innerPath = buildChamferOctagonPath(size.width, size.height, 5.2.dp.toPx())

            // Subtle anodized inner chamfer shadow
            drawPath(
                path = innerPath,
                color = (if (onLightSurface) Color(0xFF1A1E2B) else StudioWhite).copy(alpha = 0.26f),
                style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Miter)
            )
            // Soft outer accent bevel glow
            drawPath(
                path = outerPath,
                color = accent.copy(alpha = 0.28f * glow),
                style = Stroke(width = 5.dp.toPx(), join = StrokeJoin.Miter)
            )
            // Rotating prismatic facet sheen
            rotate(degrees = sweepAngle, pivot = center) {
                drawPath(
                    path = outerPath,
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            accent,
                            StudioWhite.copy(alpha = 0.92f),
                            BlynkLavender,
                            accent.copy(alpha = 0.45f),
                            accent
                        ),
                        center = center
                    ),
                    style = Stroke(width = outerStroke, join = StrokeJoin.Miter)
                )
            }
        }

        GifFrameStyle.VINYL_DISC -> {
            val rimWidth = 10.dp.toPx()
            val outerR = size.minDimension / 2f
            val vinylColor = if (onLightSurface) Color(0xFF151822) else Color(0xFF0A0B10)

            // Outer black vinyl band
            drawCircle(
                color = vinylColor.copy(alpha = 0.94f),
                radius = outerR - rimWidth / 2f,
                center = center,
                style = Stroke(width = rimWidth)
            )
            // Concentric turntable grooves
            val grooveStroke = 0.8.dp.toPx()
            drawCircle(
                color = StudioWhite.copy(alpha = 0.14f),
                radius = outerR - 2.6.dp.toPx(),
                center = center,
                style = Stroke(width = grooveStroke)
            )
            drawCircle(
                color = StudioWhite.copy(alpha = 0.10f),
                radius = outerR - 5.2.dp.toPx(),
                center = center,
                style = Stroke(width = grooveStroke)
            )
            drawCircle(
                color = accent.copy(alpha = 0.35f),
                radius = outerR - 7.8.dp.toPx(),
                center = center,
                style = Stroke(width = grooveStroke)
            )
            // Rotating light-catch specular glint on vinyl surface
            rotate(degrees = sweepAngle, pivot = center) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            StudioWhite.copy(alpha = 0.42f),
                            accent.copy(alpha = 0.65f),
                            Color.Transparent,
                            Color.Transparent,
                            StudioWhite.copy(alpha = 0.30f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(rimWidth * 0.45f, rimWidth * 0.45f),
                    size = Size(size.width - rimWidth * 0.9f, size.height - rimWidth * 0.9f),
                    style = Stroke(width = rimWidth * 0.65f)
                )
            }
            // Inner label ring rim & crisp outer rim
            drawCircle(
                color = accent.copy(alpha = 0.90f),
                radius = outerR - rimWidth,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawCircle(
                color = StudioWhite.copy(alpha = 0.25f),
                radius = outerR - 0.8.dp.toPx(),
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }

        GifFrameStyle.FILM_REEL -> {
            val railW = 11.dp.toPx()
            val topBottomH = 3.dp.toPx()
            val filmColor = if (onLightSurface) Color(0xFF171923) else Color(0xFF0E1017)
            val sprocketColor = if (onLightSurface) Color(0xFFF3F5FA) else Color(0xFF282D3F)

            // Left & right cinema sprocket rails + top/bottom border bands
            drawRect(color = filmColor.copy(alpha = 0.95f), topLeft = Offset.Zero, size = Size(railW, size.height))
            drawRect(
                color = filmColor.copy(alpha = 0.95f),
                topLeft = Offset(size.width - railW, 0f),
                size = Size(railW, size.height)
            )
            drawRect(color = filmColor.copy(alpha = 0.95f), topLeft = Offset.Zero, size = Size(size.width, topBottomH))
            drawRect(
                color = filmColor.copy(alpha = 0.95f),
                topLeft = Offset(0f, size.height - topBottomH),
                size = Size(size.width, topBottomH)
            )

            // Precision 35mm sprocket perforations along both rails
            val holes = 6
            val holeW = 4.6.dp.toPx()
            val holeH = 6.2.dp.toPx()
            val holeR = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx())
            val verticalSpan = size.height - 16.dp.toPx()
            val step = if (holes > 1) verticalSpan / (holes - 1) else 0f
            val leftHoleX = (railW - holeW) / 2f
            val rightHoleX = size.width - railW + (railW - holeW) / 2f
            for (i in 0 until holes) {
                val cy = 8.dp.toPx() + i * step - holeH / 2f
                drawRoundRect(
                    color = sprocketColor,
                    topLeft = Offset(leftHoleX, cy),
                    size = Size(holeW, holeH),
                    cornerRadius = holeR
                )
                drawRoundRect(
                    color = sprocketColor,
                    topLeft = Offset(rightHoleX, cy),
                    size = Size(holeW, holeH),
                    cornerRadius = holeR
                )
            }

            // Inner warm cinema aperture line & outer rim
            drawRoundRect(
                color = accent.copy(alpha = 0.72f),
                topLeft = Offset(railW, topBottomH),
                size = Size(size.width - railW * 2f, size.height - topBottomH * 2f),
                cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                style = Stroke(width = 1.2.dp.toPx())
            )
            val rimPx = 1.2.dp.toPx()
            drawRoundRect(
                color = accent.copy(alpha = 0.35f),
                topLeft = Offset(rimPx / 2f, rimPx / 2f),
                size = Size(size.width - rimPx, size.height - rimPx),
                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                style = Stroke(width = rimPx)
            )
        }

        GifFrameStyle.SONIC_WAVE -> {
            val bandColor = if (onLightSurface) Color(0xFF141724).copy(alpha = 0.14f) else Color(0xFF0A0C14).copy(alpha = 0.84f)
            val bezelW = 7.dp.toPx()
            val outerR = CornerRadius(24.dp.toPx(), 24.dp.toPx())
            drawRoundRect(
                color = bandColor,
                topLeft = Offset(bezelW / 2f, bezelW / 2f),
                size = Size(size.width - bezelW, size.height - bezelW),
                cornerRadius = outerR,
                style = Stroke(width = bezelW)
            )
            // Animated audio equalizer bars distributed around the outer halo
            val barCount = 24
            val phaseRad = sweepAngle * (PI.toFloat() / 180f)
            val innerRadius = (size.minDimension / 2f) - bezelW + 0.5.dp.toPx()
            val maxBarLen = bezelW - 1.5.dp.toPx()
            val barStroke = 2.dp.toPx()
            for (i in 0 until barCount) {
                val theta = (i.toFloat() / barCount) * 2f * PI.toFloat()
                val wave = 0.42f + 0.58f * ((sin(theta * 3f - phaseRad) + 1f) * 0.5f)
                val barLen = (maxBarLen * wave).coerceAtLeast(1.6.dp.toPx())
                val cosT = cos(theta)
                val sinT = sin(theta)
                val start = Offset(
                    center.x + cosT * innerRadius,
                    center.y + sinT * innerRadius
                )
                val end = Offset(
                    center.x + cosT * (innerRadius + barLen),
                    center.y + sinT * (innerRadius + barLen)
                )
                drawLine(
                    color = if (i % 3 == 0) StudioWhite.copy(alpha = 0.85f) else accent.copy(alpha = 0.65f + 0.35f * wave),
                    start = start,
                    end = end,
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
            }
            // Crisp inner aperture ring
            drawRoundRect(
                color = accent.copy(alpha = 0.85f),
                topLeft = Offset(bezelW, bezelW),
                size = Size(size.width - bezelW * 2f, size.height - bezelW * 2f),
                cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        GifFrameStyle.LIQUID_CHROME -> {
            val outerStroke = 3.6.dp.toPx()
            val outerHalf = outerStroke / 2f
            val outerCr = CornerRadius(28.dp.toPx(), 28.dp.toPx())
            // Brushed liquid-chrome outer rim with rotating specular reflection
            rotate(degrees = sweepAngle, pivot = center) {
                drawRoundRect(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color(0xFF94A3B8),
                            StudioWhite,
                            accent.copy(alpha = 0.92f),
                            Color(0xFF475569),
                            Color(0xFFE2E8F0),
                            accent.copy(alpha = 0.72f),
                            Color(0xFF94A3B8)
                        ),
                        center = center
                    ),
                    topLeft = Offset(outerHalf, outerHalf),
                    size = Size(size.width - outerStroke, size.height - outerStroke),
                    cornerRadius = outerCr,
                    style = Stroke(width = outerStroke)
                )
            }
            // Dark machined inner seam gap
            val seamInset = 3.8.dp.toPx()
            drawRoundRect(
                color = if (onLightSurface) Color(0xFF1F2433).copy(alpha = 0.32f) else Color(0xFF05060B).copy(alpha = 0.88f),
                topLeft = Offset(seamInset, seamInset),
                size = Size(size.width - seamInset * 2f, size.height - seamInset * 2f),
                cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                style = Stroke(width = 1.6.dp.toPx())
            )
            // Inner razor accent line
            val innerInset = 5.2.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(StudioWhite.copy(alpha = 0.80f), accent.copy(alpha = 0.70f), StudioWhite.copy(alpha = 0.35f))
                ),
                topLeft = Offset(innerInset, innerInset),
                size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                cornerRadius = CornerRadius(23.dp.toPx(), 23.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
        }

        GifFrameStyle.STARBURST_HALO -> {
            val bezelW = 8.dp.toPx()
            val outerR = (size.minDimension / 2f) - bezelW / 2f
            val baseColor = if (onLightSurface) Color(0xFF141724).copy(alpha = 0.14f) else Color(0xFF0A0913).copy(alpha = 0.86f)
            drawCircle(
                color = baseColor,
                radius = outerR,
                center = center,
                style = Stroke(width = bezelW)
            )
            val rayCount = 16
            val innerR = (size.minDimension / 2f) - bezelW + 0.5.dp.toPx()
            rotate(degrees = sweepAngle * 0.5f, pivot = center) {
                for (i in 0 until rayCount) {
                    val theta = (i.toFloat() / rayCount) * 2f * PI.toFloat()
                    val isMajor = i % 2 == 0
                    val rayLen = if (isMajor) bezelW - 1.dp.toPx() else bezelW * 0.55f
                    val cosT = cos(theta)
                    val sinT = sin(theta)
                    drawLine(
                        color = if (isMajor) accent.copy(alpha = 0.92f) else StudioWhite.copy(alpha = 0.65f),
                        start = Offset(center.x + cosT * innerR, center.y + sinT * innerR),
                        end = Offset(center.x + cosT * (innerR + rayLen), center.y + sinT * (innerR + rayLen)),
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            drawCircle(
                color = accent.copy(alpha = 0.88f),
                radius = innerR,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        GifFrameStyle.FROST_CAPSULE -> {
            val bezelW = 6.dp.toPx()
            val outerCr = CornerRadius(36.dp.toPx(), 36.dp.toPx())
            val glassColor = if (onLightSurface) Color(0xFFFFFFFF).copy(alpha = 0.72f) else Color(0xFFECE9FF).copy(alpha = 0.14f)
            drawRoundRect(
                color = glassColor,
                topLeft = Offset(bezelW / 2f, bezelW / 2f),
                size = Size(size.width - bezelW, size.height - bezelW),
                cornerRadius = outerCr,
                style = Stroke(width = bezelW)
            )
            // Outer glass specular border
            val rimPx = 1.2.dp.toPx()
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(StudioWhite.copy(alpha = 0.78f), accent.copy(alpha = 0.55f), StudioWhite.copy(alpha = 0.35f))
                ),
                topLeft = Offset(rimPx / 2f, rimPx / 2f),
                size = Size(size.width - rimPx, size.height - rimPx),
                cornerRadius = outerCr,
                style = Stroke(width = rimPx)
            )
            // Inner crisp border
            drawRoundRect(
                color = accent.copy(alpha = 0.72f),
                topLeft = Offset(bezelW, bezelW),
                size = Size(size.width - bezelW * 2f, size.height - bezelW * 2f),
                cornerRadius = CornerRadius(30.dp.toPx(), 30.dp.toPx()),
                style = Stroke(width = 1.1.dp.toPx())
            )
            // Four machined capsule rivets at cardinal shoulders
            val rivetRadius = 2.dp.toPx()
            val offsetX = size.width * 0.24f
            val offsetY = 3.2.dp.toPx()
            val rivets = listOf(
                Offset(offsetX, offsetY),
                Offset(size.width - offsetX, offsetY),
                Offset(offsetX, size.height - offsetY),
                Offset(size.width - offsetX, size.height - offsetY)
            )
            rivets.forEach { pos ->
                drawCircle(color = StudioWhite.copy(alpha = 0.88f), radius = rivetRadius, center = pos)
                drawCircle(color = accent.copy(alpha = 0.90f), radius = rivetRadius * 0.45f, center = pos)
            }
        }

        GifFrameStyle.RADAR_SWEEP -> {
            val bezelW = 5.dp.toPx()
            val ringR = (size.minDimension / 2f) - bezelW / 2f
            val trackColor = if (onLightSurface) Color(0xFF141724).copy(alpha = 0.14f) else Color(0xFF070A12).copy(alpha = 0.86f)
            drawCircle(
                color = trackColor,
                radius = ringR,
                center = center,
                style = Stroke(width = bezelW)
            )
            // Rotating sonar sweep trail around the perimeter ring
            rotate(degrees = sweepAngle, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.Transparent,
                            accent.copy(alpha = 0.22f * glow.coerceAtLeast(0.6f)),
                            accent.copy(alpha = 0.95f),
                            StudioWhite.copy(alpha = 0.92f),
                            Color.Transparent
                        ),
                        center = center
                    ),
                    radius = ringR,
                    center = center,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            // Four crisp cardinal crosshair ticks
            val innerTickR = (size.minDimension / 2f) - bezelW - 2.dp.toPx()
            val outerTickR = (size.minDimension / 2f) - 1.dp.toPx()
            for (i in 0 until 4) {
                val theta = i * (PI.toFloat() / 2f)
                val cosT = cos(theta)
                val sinT = sin(theta)
                drawLine(
                    color = StudioWhite.copy(alpha = 0.85f),
                    start = Offset(center.x + cosT * innerTickR, center.y + sinT * innerTickR),
                    end = Offset(center.x + cosT * outerTickR, center.y + sinT * outerTickR),
                    strokeWidth = 1.6.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            drawCircle(
                color = accent.copy(alpha = 0.55f),
                radius = (size.minDimension / 2f) - bezelW,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        GifFrameStyle.RETRO_CASSETTE -> {
            val sideW = 7.dp.toPx()
            val topH = 6.dp.toPx()
            val botH = 12.dp.toPx()
            val shellColor = if (onLightSurface) Color(0xFFECEFF4).copy(alpha = 0.94f) else Color(0xFF141122).copy(alpha = 0.94f)
            val detailColor = if (onLightSurface) Color(0xFF2B3142) else StudioWhite.copy(alpha = 0.78f)
            val outerCr = CornerRadius(14.dp.toPx(), 14.dp.toPx())
            // Shell bezel bands
            drawRect(color = shellColor, topLeft = Offset.Zero, size = Size(sideW, size.height))
            drawRect(color = shellColor, topLeft = Offset(size.width - sideW, 0f), size = Size(sideW, size.height))
            drawRect(color = shellColor, topLeft = Offset.Zero, size = Size(size.width, topH))
            drawRect(color = shellColor, topLeft = Offset(0f, size.height - botH), size = Size(size.width, botH))
            // Bottom tape label stripe and dual reel screw holes
            val stripeY = size.height - botH * 0.58f
            drawLine(
                color = accent.copy(alpha = 0.92f),
                start = Offset(sideW + 6.dp.toPx(), stripeY),
                end = Offset(size.width - sideW - 6.dp.toPx(), stripeY),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            val screwY = size.height - botH * 0.52f
            val screwR = 2.dp.toPx()
            drawCircle(color = detailColor, radius = screwR, center = Offset(sideW * 0.55f + 1.dp.toPx(), screwY))
            drawCircle(color = detailColor, radius = screwR, center = Offset(size.width - sideW * 0.55f - 1.dp.toPx(), screwY))
            // Small top tape registration dots
            drawCircle(color = accent.copy(alpha = 0.75f), radius = 1.4.dp.toPx(), center = Offset(sideW + 3.dp.toPx(), topH * 0.5f))
            drawCircle(color = accent.copy(alpha = 0.75f), radius = 1.4.dp.toPx(), center = Offset(size.width - sideW - 3.dp.toPx(), topH * 0.5f))
            // Window aperture border + outer shell outline
            drawRoundRect(
                color = accent.copy(alpha = 0.85f),
                topLeft = Offset(sideW, topH),
                size = Size(size.width - sideW * 2f, size.height - topH - botH),
                cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                style = Stroke(width = 1.3.dp.toPx())
            )
            val rim = 1.2.dp.toPx()
            drawRoundRect(
                color = detailColor.copy(alpha = 0.45f),
                topLeft = Offset(rim / 2f, rim / 2f),
                size = Size(size.width - rim, size.height - rim),
                cornerRadius = outerCr,
                style = Stroke(width = rim)
            )
        }

        GifFrameStyle.SOLAR_ECLIPSE -> {
            val bezelW = 6.dp.toPx()
            val outerR = (size.minDimension / 2f) - bezelW / 2f
            val eclipseBase = if (onLightSurface) Color(0xFF141724).copy(alpha = 0.25f) else Color(0xFF040308).copy(alpha = 0.94f)
            drawCircle(
                color = eclipseBase,
                radius = outerR,
                center = center,
                style = Stroke(width = bezelW)
            )
            // Soft warm halo corona hugging one arc
            val coronaR = (size.minDimension / 2f) - 2.6.dp.toPx()
            rotate(degrees = sweepAngle, pivot = center) {
                drawCircle(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            accent.copy(alpha = 0.14f),
                            accent.copy(alpha = 0.78f * glow.coerceAtLeast(0.65f)),
                            StudioWhite,
                            BlynkLavender.copy(alpha = 0.85f),
                            Color.Transparent,
                            Color.Transparent
                        ),
                        center = center
                    ),
                    radius = coronaR,
                    center = center,
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            // Crisp dark-moon inner edge
            drawCircle(
                color = StudioWhite.copy(alpha = 0.40f),
                radius = (size.minDimension / 2f) - bezelW,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
        }

        GifFrameStyle.DIAMOND_CUT -> {
            val outerStroke = 2.4.dp.toPx()
            val outerPath = buildChamferOctagonPath(
                width = size.width,
                height = size.height,
                inset = outerStroke / 2f,
                cutRatio = 0.28f
            )
            drawPath(
                path = outerPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        StudioWhite.copy(alpha = 0.92f),
                        accent.copy(alpha = 0.95f),
                        BlynkLavender.copy(alpha = 0.85f),
                        accent.copy(alpha = 0.75f)
                    )
                ),
                style = Stroke(width = outerStroke, join = StrokeJoin.Miter)
            )
            val innerPath = buildChamferOctagonPath(
                width = size.width,
                height = size.height,
                inset = 5.dp.toPx(),
                cutRatio = 0.28f
            )
            drawPath(
                path = innerPath,
                color = StudioWhite.copy(alpha = 0.72f),
                style = Stroke(width = 1.1.dp.toPx(), join = StrokeJoin.Miter)
            )
            // Corner facet diagonals linking outer and inner bevels
            val outerCut = size.minDimension * 0.28f
            val innerInset = 5.dp.toPx()
            val innerCut = (size.minDimension - innerInset * 2f) * 0.28f
            val facetColor = accent.copy(alpha = 0.75f)
            val facetStroke = 1.dp.toPx()
            drawLine(facetColor, Offset(outerCut, 0f), Offset(innerInset + innerCut, innerInset), facetStroke)
            drawLine(facetColor, Offset(size.width - outerCut, 0f), Offset(size.width - innerInset - innerCut, innerInset), facetStroke)
            drawLine(facetColor, Offset(outerCut, size.height), Offset(innerInset + innerCut, size.height - innerInset), facetStroke)
            drawLine(facetColor, Offset(size.width - outerCut, size.height), Offset(size.width - innerInset - innerCut, size.height - innerInset), facetStroke)
        }
    }
}

private fun DrawScope.drawOverEarHeadphones(accent: Color, glow: Float, isGaming: Boolean) {
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val bodyDark = Color(0xFF161923)
    val bodyMid = Color(0xFF282E40)
    val rimHighlight = Color(0xFF47506B)

    // Headband outer arc
    val arcSize = Size(w * 0.56f, h * 0.62f)
    val arcTopLeft = Offset(cx - arcSize.width / 2f, h * 0.13f)
    drawArc(
        brush = Brush.verticalGradient(listOf(rimHighlight, bodyMid, bodyDark)),
        startAngle = 192f,
        sweepAngle = 156f,
        useCenter = false,
        topLeft = arcTopLeft,
        size = arcSize,
        style = Stroke(width = w * 0.062f, cap = StrokeCap.Round)
    )
    // Inner headband accent line
    drawArc(
        color = accent.copy(alpha = 0.55f * glow),
        startAngle = 212f,
        sweepAngle = 116f,
        useCenter = false,
        topLeft = Offset(arcTopLeft.x + w * 0.025f, arcTopLeft.y + h * 0.025f),
        size = Size(arcSize.width - w * 0.05f, arcSize.height - h * 0.05f),
        style = Stroke(width = w * 0.012f, cap = StrokeCap.Round)
    )

    // Left and right yokes + earcups
    val cupWidth = w * 0.17f
    val cupHeight = h * 0.34f
    val cupTop = h * 0.45f
    val leftCupX = cx - w * 0.32f
    val rightCupX = cx + w * 0.15f

    listOf(leftCupX to true, rightCupX to false).forEach { (cupX, isLeft) ->
        // Cushion inner layer
        val cushionOffset = if (isLeft) cupWidth * 0.45f else -cupWidth * 0.30f
        drawRoundRect(
            color = Color(0xFF0E1017),
            topLeft = Offset(cupX + cushionOffset, cupTop + cupHeight * 0.06f),
            size = Size(cupWidth * 0.85f, cupHeight * 0.88f),
            cornerRadius = CornerRadius(cupWidth * 0.5f, cupWidth * 0.5f)
        )
        // Outer anodized shell
        drawRoundRect(
            brush = Brush.linearGradient(
                colors = listOf(bodyMid, bodyDark, Color(0xFF10121B)),
                start = Offset(cupX, cupTop),
                end = Offset(cupX + cupWidth, cupTop + cupHeight)
            ),
            topLeft = Offset(cupX, cupTop),
            size = Size(cupWidth, cupHeight),
            cornerRadius = CornerRadius(cupWidth * 0.48f, cupWidth * 0.48f)
        )
        // Glowing acoustic accent ring or gaming slash
        if (isGaming) {
            val slashStart = Offset(cupX + cupWidth * 0.25f, cupTop + cupHeight * 0.26f)
            val slashEnd = Offset(cupX + cupWidth * 0.75f, cupTop + cupHeight * 0.74f)
            drawLine(
                color = accent.copy(alpha = 0.95f),
                start = slashStart,
                end = slashEnd,
                strokeWidth = w * 0.022f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = accent.copy(alpha = 0.35f * glow),
                start = slashStart,
                end = slashEnd,
                strokeWidth = w * 0.055f,
                cap = StrokeCap.Round
            )
        } else {
            drawRoundRect(
                color = accent.copy(alpha = 0.88f),
                topLeft = Offset(cupX + cupWidth * 0.2f, cupTop + cupHeight * 0.18f),
                size = Size(cupWidth * 0.6f, cupHeight * 0.64f),
                cornerRadius = CornerRadius(cupWidth * 0.35f, cupWidth * 0.35f),
                style = Stroke(width = w * 0.016f)
            )
        }
    }

    // Gaming boom microphone
    if (isGaming) {
        val micPath = Path().apply {
            moveTo(leftCupX + cupWidth * 0.4f, cupTop + cupHeight * 0.82f)
            quadraticTo(
                cx - w * 0.18f, h * 0.92f,
                cx - w * 0.02f, h * 0.84f
            )
        }
        drawPath(
            path = micPath,
            color = bodyMid,
            style = Stroke(width = w * 0.022f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = accent,
            radius = w * 0.024f,
            center = Offset(cx - w * 0.02f, h * 0.84f)
        )
    }
}

private fun DrawScope.drawOnEarHeadphones(accent: Color, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    // Slim metallic headband
    val arcW = w * 0.50f
    val arcH = h * 0.56f
    drawArc(
        brush = Brush.verticalGradient(listOf(Color(0xFF545E7B), Color(0xFF1F2433))),
        startAngle = 195f,
        sweepAngle = 150f,
        useCenter = false,
        topLeft = Offset(cx - arcW / 2f, h * 0.16f),
        size = Size(arcW, arcH),
        style = Stroke(width = w * 0.036f, cap = StrokeCap.Round)
    )

    val cupRadius = w * 0.135f
    val cupY = h * 0.63f
    listOf(cx - w * 0.22f, cx + w * 0.22f).forEach { cupCx ->
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF2B3144), Color(0xFF141721)),
                center = Offset(cupCx, cupY),
                radius = cupRadius
            ),
            radius = cupRadius,
            center = Offset(cupCx, cupY)
        )
        drawCircle(
            color = accent.copy(alpha = 0.85f * glow),
            radius = cupRadius * 0.62f,
            center = Offset(cupCx, cupY),
            style = Stroke(width = w * 0.018f)
        )
        drawCircle(
            color = accent,
            radius = cupRadius * 0.18f,
            center = Offset(cupCx, cupY)
        )
    }
}

private fun DrawScope.drawStemBuds(accent: Color, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    // Subtle open charging case silhouette behind buds
    val caseW = w * 0.54f
    val caseH = h * 0.34f
    val caseLeft = cx - caseW / 2f
    val caseTop = h * 0.52f
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF1F2333), Color(0xFF11141E))),
        topLeft = Offset(caseLeft, caseTop),
        size = Size(caseW, caseH),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f)
    )
    drawRoundRect(
        color = accent.copy(alpha = 0.38f * glow),
        topLeft = Offset(caseLeft, caseTop),
        size = Size(caseW, caseH),
        cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
        style = Stroke(width = w * 0.012f)
    )
    // Case status LED
    drawCircle(
        color = accent,
        radius = w * 0.018f,
        center = Offset(cx, caseTop + caseH * 0.52f)
    )

    // Left & Right stem earbuds floating above case
    listOf(-1f, 1f).forEach { side ->
        val headCx = cx + side * w * 0.145f
        val headCy = h * 0.31f
        val stemX = headCx + side * w * 0.025f

        // Stem
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFF394059), Color(0xFF191D2A))),
            topLeft = Offset(stemX - w * 0.032f, headCy + h * 0.02f),
            size = Size(w * 0.064f, h * 0.28f),
            cornerRadius = CornerRadius(w * 0.032f, w * 0.032f)
        )
        // Glowing stem light bar
        drawLine(
            color = accent.copy(alpha = 0.9f),
            start = Offset(stemX, headCy + h * 0.08f),
            end = Offset(stemX, headCy + h * 0.24f),
            strokeWidth = w * 0.013f,
            cap = StrokeCap.Round
        )
        // Earbud acoustic head
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF434C69), Color(0xFF1A1E2B)),
                center = Offset(headCx, headCy),
                radius = w * 0.12f
            ),
            topLeft = Offset(headCx - w * 0.095f, headCy - h * 0.08f),
            size = Size(w * 0.19f, h * 0.16f)
        )
        // Silicone tip pointing inward
        val tipX = headCx - side * w * 0.095f
        drawCircle(
            color = Color(0xFF0E1017),
            radius = w * 0.044f,
            center = Offset(tipX, headCy + h * 0.01f)
        )
    }
}

private fun DrawScope.drawCompactBuds(accent: Color, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    // Pebble charging case below
    val caseW = w * 0.56f
    val caseH = h * 0.30f
    val caseTop = h * 0.58f
    drawRoundRect(
        brush = Brush.verticalGradient(listOf(Color(0xFF212638), Color(0xFF10131C))),
        topLeft = Offset(cx - caseW / 2f, caseTop),
        size = Size(caseW, caseH),
        cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
    )
    drawLine(
        color = accent.copy(alpha = 0.55f * glow),
        start = Offset(cx - caseW * 0.18f, caseTop + caseH * 0.5f),
        end = Offset(cx + caseW * 0.18f, caseTop + caseH * 0.5f),
        strokeWidth = w * 0.014f,
        cap = StrokeCap.Round
    )

    // Left & Right ergonomic compact pods
    listOf(-1f, 1f).forEach { side ->
        val podCx = cx + side * w * 0.16f
        val podCy = h * 0.36f
        val podR = w * 0.125f

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF3E4763), Color(0xFF161A26)),
                center = Offset(podCx - podR * 0.25f, podCy - podR * 0.25f),
                radius = podR * 1.4f
            ),
            radius = podR,
            center = Offset(podCx, podCy)
        )
        drawCircle(
            color = accent.copy(alpha = 0.88f),
            radius = podR * 0.66f,
            center = Offset(podCx, podCy),
            style = Stroke(width = w * 0.017f)
        )
        drawCircle(
            color = accent,
            radius = podR * 0.16f,
            center = Offset(podCx, podCy)
        )
    }
}

private fun DrawScope.drawNeckband(accent: Color, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    // Contoured U-collar
    drawArc(
        brush = Brush.verticalGradient(listOf(Color(0xFF3A425C), Color(0xFF181C29))),
        startAngle = 155f,
        sweepAngle = 230f,
        useCenter = false,
        topLeft = Offset(cx - w * 0.30f, h * 0.15f),
        size = Size(w * 0.60f, h * 0.56f),
        style = Stroke(width = w * 0.052f, cap = StrokeCap.Round)
    )

    // Left and right cables + magnetic buds
    listOf(-1f, 1f).forEach { side ->
        val endX = cx + side * w * 0.23f
        val endY = h * 0.62f
        val budX = cx + side * w * 0.13f
        val budY = h * 0.80f

        drawLine(
            color = Color(0xFF47506B),
            start = Offset(endX, endY),
            end = Offset(budX, budY),
            strokeWidth = w * 0.018f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = Color(0xFF202536),
            radius = w * 0.068f,
            center = Offset(budX, budY)
        )
        drawCircle(
            color = accent.copy(alpha = 0.9f * glow),
            radius = w * 0.042f,
            center = Offset(budX, budY),
            style = Stroke(width = w * 0.014f)
        )
    }
}

private fun DrawScope.drawOpenEarClips(accent: Color, glow: Float) {
    val w = size.width
    val h = size.height
    val cx = w / 2f

    listOf(-1f, 1f).forEach { side ->
        val clipCx = cx + side * w * 0.18f
        val clipCy = h * 0.48f

        // C-bridge acoustic arc
        drawArc(
            brush = Brush.linearGradient(listOf(Color(0xFF434C6B), accent.copy(alpha = 0.7f * glow))),
            startAngle = if (side < 0) 60f else 180f,
            sweepAngle = 240f,
            useCenter = false,
            topLeft = Offset(clipCx - w * 0.12f, clipCy - h * 0.18f),
            size = Size(w * 0.24f, h * 0.36f),
            style = Stroke(width = w * 0.032f, cap = StrokeCap.Round)
        )
        // Acoustic sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF475170), Color(0xFF171B28)),
                center = Offset(clipCx - side * w * 0.06f, clipCy + h * 0.11f),
                radius = w * 0.08f
            ),
            radius = w * 0.068f,
            center = Offset(clipCx - side * w * 0.06f, clipCy + h * 0.11f)
        )
        drawCircle(
            color = accent,
            radius = w * 0.022f,
            center = Offset(clipCx - side * w * 0.06f, clipCy + h * 0.11f)
        )
    }
}
