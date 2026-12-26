package com.example.sensor

import android.content.Context
import android.graphics.Color as AndroidColor
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.abs
import kotlin.math.ln

enum class AmbientLightZone(val label: String) {
    NIGHT_COMFORT("Night Comfort"),
    DIM_STUDIO("Dim Studio"),
    INDOOR_BALANCED("Indoor"),
    DAYLIGHT_BOOST("Daylight Boost")
}

data class AmbientLightState(
    val lux: Float = 60f,
    val isSensorAvailable: Boolean = true,
    val zone: AmbientLightZone = AmbientLightZone.DIM_STUDIO,
    val glowMultiplier: Float = 0.82f,
    val brightnessMultiplier: Float = 0.94f,
    val saturationFactor: Float = 0.96f
)

data class AdaptedVisualTheme(
    val accentColor: Color,
    val glowIntensity: Float
)

object AmbientLightAdapter {

    fun computeState(lux: Float, isSensorAvailable: Boolean = true): AmbientLightState {
        val clampedLux = if (!lux.isFinite()) 80f else lux.coerceIn(0f, 10_000f)
        // Logarithmic human-eye response curve: 0 lx -> 0.0, ~250 lx -> 0.60, 2000+ lx -> 1.0
        val normalized = (ln(clampedLux + 1f) / ln(2001f)).coerceIn(0f, 1f)

        val zone = when {
            clampedLux < 15f -> AmbientLightZone.NIGHT_COMFORT
            clampedLux < 120f -> AmbientLightZone.DIM_STUDIO
            clampedLux < 500f -> AmbientLightZone.INDOOR_BALANCED
            else -> AmbientLightZone.DAYLIGHT_BOOST
        }

        // Night: softer glow (0.50x) & gentle brightness (0.84x) to eliminate OLED glare without muddying colors
        // Daylight: full glow (1.12x) & full crisp luminance (1.0f)
        val glowMultiplier = 0.50f + (0.62f * normalized)
        val brightnessMultiplier = 0.84f + (0.16f * normalized)
        val saturationFactor = when (zone) {
            AmbientLightZone.NIGHT_COMFORT -> 0.92f
            AmbientLightZone.DIM_STUDIO -> 0.97f
            AmbientLightZone.INDOOR_BALANCED -> 1.0f
            AmbientLightZone.DAYLIGHT_BOOST -> 0.96f
        }

        return AmbientLightState(
            lux = clampedLux,
            isSensorAvailable = isSensorAvailable,
            zone = zone,
            glowMultiplier = glowMultiplier,
            brightnessMultiplier = brightnessMultiplier,
            saturationFactor = saturationFactor
        )
    }

    fun adaptVisuals(
        baseAccent: Color,
        baseGlow: Float,
        ambientState: AmbientLightState,
        isAdaptationEnabled: Boolean
    ): AdaptedVisualTheme {
        val safeBaseGlow = if (!baseGlow.isFinite()) 0.78f else baseGlow.coerceIn(0.15f, 1f)
        if (!isAdaptationEnabled || !ambientState.isSensorAvailable) {
            return AdaptedVisualTheme(
                accentColor = baseAccent,
                glowIntensity = safeBaseGlow
            )
        }

        val hsv = FloatArray(3)
        AndroidColor.colorToHSV(baseAccent.toArgb(), hsv)
        hsv[1] = (hsv[1] * ambientState.saturationFactor).coerceIn(0.12f, 1f)
        hsv[2] = (hsv[2] * ambientState.brightnessMultiplier).coerceIn(0.68f, 1f)

        var adaptedColor = Color(AndroidColor.HSVToColor(hsv))
        // In bright daylight, add a subtle luminous lift so accents stay vivid outdoors
        if (ambientState.zone == AmbientLightZone.DAYLIGHT_BOOST) {
            adaptedColor = lerpColor(adaptedColor, Color.White, 0.08f)
        }

        val adaptedGlow = (safeBaseGlow * ambientState.glowMultiplier).coerceIn(0.18f, 1f)
        return AdaptedVisualTheme(
            accentColor = adaptedColor,
            glowIntensity = adaptedGlow
        )
    }

    fun observeAmbientLight(context: Context): Flow<AmbientLightState> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val lightSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT)

        if (sensorManager == null || lightSensor == null) {
            trySend(computeState(lux = 80f, isSensorAvailable = false))
            awaitClose {}
            return@callbackFlow
        }

        var smoothedLux: Float? = null
        var lastEmitElapsedMs = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawValue = event.values.firstOrNull() ?: return
                if (!rawValue.isFinite()) return
                val raw = rawValue.coerceIn(0f, 10_000f)
                val previous = smoothedLux
                val next = if (previous == null) {
                    raw
                } else {
                    previous + 0.18f * (raw - previous)
                }
                if (!next.isFinite()) return
                smoothedLux = next
                val now = android.os.SystemClock.elapsedRealtime()
                if (previous == null || (now - lastEmitElapsedMs) >= 450L) {
                    lastEmitElapsedMs = now
                    trySend(computeState(lux = next, isSensorAvailable = true))
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val registered = runCatching {
            sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        }.getOrDefault(false)
        if (!registered) {
            trySend(computeState(lux = 80f, isSensorAvailable = false))
        }
        awaitClose {
            runCatching { sensorManager.unregisterListener(listener) }
        }
    }.distinctUntilChanged { old, new ->
        old.isSensorAvailable == new.isSensorAvailable &&
            old.zone == new.zone &&
            abs(old.lux - new.lux) < 6f &&
            abs(old.glowMultiplier - new.glowMultiplier) < 0.03f
    }

    private fun lerpColor(start: Color, end: Color, fraction: Float): Color {
        val f = fraction.coerceIn(0f, 1f)
        return Color(
            red = start.red + (end.red - start.red) * f,
            green = start.green + (end.green - start.green) * f,
            blue = start.blue + (end.blue - start.blue) * f,
            alpha = start.alpha + (end.alpha - start.alpha) * f
        )
    }

    fun wcagContrastRatio(a: Color, b: Color): Float {
        val l1 = maxOf(a.luminance(), b.luminance())
        val l2 = minOf(a.luminance(), b.luminance())
        return (l1 + 0.05f) / (l2 + 0.05f)
    }
}

private val ContrastDarkInk = Color(0xFF040308)
private val ContrastLightInk = Color(0xFFFFFFFF)
private val LightSurfaceFallbackBlue = Color(0xFF1A73E8)

/** Picks whichever of dark obsidian ink or pure white achieves the higher WCAG 2.1 contrast ratio. */
fun Color.contrastOnAccent(): Color {
    val darkRatio = AmbientLightAdapter.wcagContrastRatio(this, ContrastDarkInk)
    val lightRatio = AmbientLightAdapter.wcagContrastRatio(this, ContrastLightInk)
    return if (darkRatio >= lightRatio) ContrastDarkInk else ContrastLightInk
}

/** Keeps vivid contrast when a light or pastel accent is rendered on Pure Sheet's white surface. */
fun Color.forLightSurfaceContrast(): Color {
    val hsv = FloatArray(3)
    AndroidColor.colorToHSV(this.toArgb(), hsv)
    if (hsv[1] < 0.18f) return LightSurfaceFallbackBlue
    hsv[1] = hsv[1].coerceAtLeast(0.76f)
    hsv[2] = hsv[2].coerceAtMost(0.84f)
    return Color(AndroidColor.HSVToColor(hsv))
}
