package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shared Material 3 motion curves, durations, calibrated springs, and tactile modifiers across Blynk. */
object Motion {
    const val Fast = 110
    const val Exit = 150
    const val Standard = 220
    const val Emphasized = 340
    const val BatterySweep = 560
    const val StaggerStep = 45
    const val MaxStaggerDelay = 270

    val EmphasizedDecelerate: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val EmphasizedAccelerate: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)
    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

    /** Tactile spatial spring for presses, dock indicators, and popups — crisp with zero jitter. */
    fun <T> snappySpring(): SpringSpec<T> = spring(
        dampingRatio = 0.82f,
        stiffness = 560f
    )

    /** Expressive spatial spring with subtle organic overshoot for hero pop-ins and sliding pills. */
    fun <T> expressiveSpring(): SpringSpec<T> = spring(
        dampingRatio = 0.72f,
        stiffness = 440f
    )

    /** Critically damped spring for sheet settles, container resizes, and swipe-back recovery. */
    fun <T> gentleSpring(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow
    )

    /** Smooth critically damped spring for ambient light & theme color transitions. */
    fun <T> ambientSpring(): SpringSpec<T> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = 180f
    )

    fun <T> fastTween(): TweenSpec<T> = tween(
        durationMillis = Fast,
        easing = StandardEasing
    )

    fun <T> exitTween(): TweenSpec<T> = tween(
        durationMillis = Exit,
        easing = EmphasizedAccelerate
    )

    fun <T> standardTween(delayMillis: Int = 0): TweenSpec<T> = tween(
        durationMillis = Standard,
        delayMillis = delayMillis,
        easing = EmphasizedDecelerate
    )

    fun <T> emphasizedTween(delayMillis: Int = 0): TweenSpec<T> = tween(
        durationMillis = Emphasized,
        delayMillis = delayMillis,
        easing = EmphasizedDecelerate
    )

    fun <T> batterySweepTween(): TweenSpec<T> = tween(
        durationMillis = BatterySweep,
        easing = EmphasizedDecelerate
    )
}

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) == 0f
        }.getOrDefault(false)
    }
}

/**
 * GPU-only spring press-scale feedback using [graphicsLayer], automatically honoring reduced motion.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (enabled && pressed && !reducedMotion) pressedScale else 1f,
        animationSpec = Motion.snappySpring(),
        label = "tactile_press_scale"
    )
    graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}

/**
 * Subtle staggered vertical glide + fade entrance for cards and sections (capped at [Motion.MaxStaggerDelay]).
 */
fun Modifier.enterStagger(
    index: Int,
    distanceDp: Float = 14f
): Modifier = composed {
    val reducedMotion = rememberReducedMotion()
    if (reducedMotion) return@composed this

    val density = LocalDensity.current
    val initialOffsetPx = with(density) { distanceDp.dp.toPx() }
    val alphaAnim = remember { Animatable(0f) }
    val offsetAnim = remember { Animatable(initialOffsetPx) }

    LaunchedEffect(Unit) {
        val waitMs = (index * Motion.StaggerStep).coerceAtMost(Motion.MaxStaggerDelay).toLong()
        if (waitMs > 0L) delay(waitMs)
        launch { alphaAnim.animateTo(1f, Motion.standardTween()) }
        launch { offsetAnim.animateTo(0f, Motion.expressiveSpring()) }
    }

    graphicsLayer {
        alpha = alphaAnim.value
        translationY = offsetAnim.value
    }
}
