package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.BlynkLavender
import com.example.ui.theme.BlynkViolet
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.Motion
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SplashObsidian = Color(0xFF010001)
private val DeepIndigoAura = Color(0xFF4C1D95)

/**
 * Choreographed ~1.25 s startup sequence built around the glossy Blynk Bluetooth loop emblem:
 * seamless obsidian handoff, volumetric violet bloom, magnetic spring-in emblem with a diagonal
 * glass specular sheen, staggered Bluetooth sonar waves, dual orbital light arcs, and wordmark
 * reveal with expanding center beam.
 * Tap anywhere to skip immediately; auto-skipped on reduced motion or deep-link/popup launches.
 */
@Composable
fun BlynkStartupOverlay(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    var completed by remember { mutableStateOf(false) }

    val glowAlpha = remember { Animatable(0f) }
    val glowScale = remember { Animatable(0.65f) }
    val logoScale = remember { Animatable(0.62f) }
    val logoRotation = remember { Animatable(-7f) }
    val logoAlpha = remember { Animatable(0f) }
    val sheenProgress = remember { Animatable(-0.4f) }
    val waveOne = remember { Animatable(0f) }
    val waveTwo = remember { Animatable(0f) }
    val orbitProgress = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(22f) }
    val beamProgress = remember { Animatable(0f) }
    val taglineAlpha = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    fun finishOnce() {
        if (!completed) {
            completed = true
            onFinished()
        }
    }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            finishOnce()
            return@LaunchedEffect
        }

        launch {
            glowAlpha.animateTo(1f, tween(durationMillis = 320, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            glowScale.animateTo(1f, tween(durationMillis = 420, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            logoAlpha.animateTo(1f, tween(durationMillis = 180, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            logoScale.animateTo(1f, Motion.expressiveSpring())
        }
        launch {
            logoRotation.animateTo(0f, Motion.snappySpring())
        }
        launch {
            delay(50L)
            waveOne.animateTo(1f, tween(durationMillis = 580, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            delay(170L)
            waveTwo.animateTo(1f, tween(durationMillis = 560, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            delay(45L)
            orbitProgress.animateTo(1f, tween(durationMillis = 640, easing = Motion.StandardEasing))
        }
        launch {
            delay(180L)
            sheenProgress.animateTo(1.45f, tween(durationMillis = 420, easing = Motion.StandardEasing))
        }
        launch {
            delay(140L)
            launch { titleAlpha.animateTo(1f, tween(durationMillis = 220, easing = Motion.EmphasizedDecelerate)) }
            launch { titleOffsetY.animateTo(0f, Motion.expressiveSpring()) }
        }
        launch {
            delay(220L)
            beamProgress.animateTo(1f, tween(durationMillis = 280, easing = Motion.EmphasizedDecelerate))
        }
        launch {
            delay(270L)
            taglineAlpha.animateTo(1f, tween(durationMillis = 200, easing = Motion.EmphasizedDecelerate))
        }

        delay(760L)
        launch {
            overlayScale.animateTo(1.04f, tween(durationMillis = 190, easing = Motion.EmphasizedAccelerate))
        }
        overlayAlpha.animateTo(0f, tween(durationMillis = 190, easing = Motion.EmphasizedAccelerate))
        finishOnce()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .background(SplashObsidian)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClickLabel = "Skip intro",
                onClick = { finishOnce() }
            )
            .testTag("blynk_startup_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val baseRadius = size.minDimension * 0.46f
            val focalCenter = Offset(center.x, center.y - 34.dp.toPx())

            // Volumetric electric-violet aura behind the emblem
            val gAlpha = glowAlpha.value
            if (gAlpha > 0.005f) {
                val auraRadius = baseRadius * 1.24f * glowScale.value
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            BlynkViolet.copy(alpha = 0.34f * gAlpha),
                            DeepIndigoAura.copy(alpha = 0.18f * gAlpha),
                            BlynkLavender.copy(alpha = 0.05f * gAlpha),
                            Color.Transparent
                        ),
                        center = focalCenter,
                        radius = auraRadius
                    ),
                    radius = auraRadius,
                    center = focalCenter
                )
            }

            // Primary Bluetooth sonar wave
            val p1 = waveOne.value
            if (p1 > 0f && p1 < 1f) {
                val radius = baseRadius * (0.28f + 0.90f * p1)
                val alpha = (1f - p1) * 0.65f
                drawCircle(
                    color = BlynkLavender.copy(alpha = alpha),
                    radius = radius,
                    center = focalCenter,
                    style = Stroke(width = (3.0f * (1f - p1) + 0.8f).dp.toPx())
                )
            }

            // Secondary harmonic sonar wave
            val p2 = waveTwo.value
            if (p2 > 0f && p2 < 1f) {
                val radius = baseRadius * (0.26f + 0.84f * p2)
                val alpha = (1f - p2) * 0.50f
                drawCircle(
                    color = BlynkViolet.copy(alpha = alpha),
                    radius = radius,
                    center = focalCenter,
                    style = Stroke(width = (2.2f * (1f - p2) + 0.6f).dp.toPx())
                )
            }

            // Dual counter-balanced orbital light arcs
            val orbit = orbitProgress.value
            if (orbit > 0f && orbit < 1f) {
                val orbitRadius = 88.dp.toPx()
                val fadeInFactor = (orbit / 0.16f).coerceIn(0f, 1f)
                val fadeOutFactor = (1f - (orbit - 0.72f).coerceAtLeast(0f) / 0.28f).coerceIn(0f, 1f)
                val arcAlpha = fadeInFactor * fadeOutFactor * 0.92f
                val startAngle = -120f + (340f * orbit)
                val topLeft = Offset(focalCenter.x - orbitRadius, focalCenter.y - orbitRadius)
                val arcSize = Size(orbitRadius * 2f, orbitRadius * 2f)

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            BlynkViolet.copy(alpha = 0.40f * arcAlpha),
                            BlynkLavender.copy(alpha = arcAlpha),
                            Color.Transparent
                        ),
                        center = focalCenter
                    ),
                    startAngle = startAngle,
                    sweepAngle = 104f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                )

                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(
                            Color.Transparent,
                            BlynkLavender.copy(alpha = 0.28f * arcAlpha),
                            BlynkViolet.copy(alpha = 0.70f * arcAlpha),
                            Color.Transparent
                        ),
                        center = focalCenter
                    ),
                    startAngle = startAngle + 180f,
                    sweepAngle = 76f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val badgeShape = RoundedCornerShape(32.dp)
            Box(
                modifier = Modifier
                    .size(132.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                        rotationZ = logoRotation.value
                        alpha = logoAlpha.value
                    }
                    .clip(badgeShape)
                    .drawWithContent {
                        drawContent()
                        val sheen = sheenProgress.value
                        if (sheen > -0.35f && sheen < 1.40f) {
                            val startX = size.width * sheen
                            drawRect(
                                brush = Brush.linearGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.White.copy(alpha = 0.26f),
                                        BlynkLavender.copy(alpha = 0.14f),
                                        Color.Transparent
                                    ),
                                    start = Offset(startX - size.width * 0.35f, 0f),
                                    end = Offset(startX + size.width * 0.20f, size.height)
                                )
                            )
                        }
                    }
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(
                            listOf(
                                BlynkLavender.copy(alpha = 0.72f),
                                BlynkViolet.copy(alpha = 0.38f),
                                BlynkLavender.copy(alpha = 0.16f)
                            )
                        ),
                        shape = badgeShape
                    )
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_blynk_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                }
            ) {
                Text(
                    text = stringResource(R.string.widget_brand_default),
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 6.sp
                    ),
                    color = StudioWhite
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Center-expanding violet light beam
                Canvas(
                    modifier = Modifier
                        .width(120.dp)
                        .height(2.dp)
                ) {
                    val half = (size.width * 0.5f) * beamProgress.value
                    if (half > 0.5f) {
                        val cy = size.height * 0.5f
                        drawLine(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    BlynkViolet.copy(alpha = 0.85f),
                                    BlynkLavender,
                                    BlynkViolet.copy(alpha = 0.85f),
                                    Color.Transparent
                                ),
                                startX = center.x - half,
                                endX = center.x + half
                            ),
                            start = Offset(center.x - half, cy),
                            end = Offset(center.x + half, cy),
                            strokeWidth = size.height,
                            cap = StrokeCap.Round
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.startup_tagline),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 2.6.sp
                    ),
                    color = TechnicalSlate,
                    modifier = Modifier.graphicsLayer {
                        alpha = taglineAlpha.value
                    }
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.app_credit_byline),
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.6.sp,
                        fontSize = 10.sp
                    ),
                    color = BlynkLavender.copy(alpha = 0.85f),
                    modifier = Modifier.graphicsLayer {
                        alpha = taglineAlpha.value
                    }
                )
            }
        }
    }
}
