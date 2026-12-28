package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.sensor.contrastOnAccent

private val AuraPodShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun AuraPodTheme(
    accentColor: Color = BlynkViolet,
    content: @Composable () -> Unit
) {
    val smoothAccent by animateColorAsState(
        targetValue = accentColor,
        animationSpec = Motion.ambientSpring(),
        label = "theme_accent_smooth"
    )
    val smoothOnPrimary by animateColorAsState(
        targetValue = smoothAccent.contrastOnAccent(),
        animationSpec = Motion.ambientSpring(),
        label = "theme_on_primary_smooth"
    )

    val colorScheme = darkColorScheme(
        primary = smoothAccent,
        onPrimary = smoothOnPrimary,
        primaryContainer = smoothAccent.copy(alpha = 0.16f),
        onPrimaryContainer = smoothAccent,
        secondary = BlynkLavender,
        onSecondary = StudioWhite,
        secondaryContainer = MatteElevated,
        onSecondaryContainer = StudioWhite,
        tertiary = ChargingEmerald,
        background = OledObsidian,
        onBackground = StudioWhite,
        surface = MatteCarbon,
        onSurface = StudioWhite,
        surfaceVariant = MatteElevated,
        onSurfaceVariant = TechnicalSlate,
        surfaceContainerLowest = OledObsidian,
        surfaceContainerLow = MatteCarbon,
        surfaceContainer = MatteElevated,
        surfaceContainerHigh = MatteSurfaceHighest,
        outline = MachinedBorder,
        outlineVariant = MachinedBorder.copy(alpha = 0.90f),
        error = LowBatteryEmber,
        onError = StudioWhite
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AuraPodTypography,
        shapes = AuraPodShapes,
        content = content
    )
}

/**
 * Ensures small accent-tinted text labels meet at least 4.5:1 WCAG contrast on dark OLED cards
 * (e.g. lifts default violet #7C4DFF toward iris lavender #C8B8FF without altering button fills).
 */
fun Color.forDarkLabelContrast(background: Color = MatteCarbon): Color {
    if (wcagContrastRatio(this, background) >= 4.5f) return this
    if (this == BlynkViolet) return BlynkLavender
    var candidate = this
    repeat(6) { step ->
        val fraction = (step + 1) * 0.16f
        candidate = Color(
            red = red + (BlynkLavender.red - red) * fraction,
            green = green + (BlynkLavender.green - green) * fraction,
            blue = blue + (BlynkLavender.blue - blue) * fraction,
            alpha = 1f
        )
        if (wcagContrastRatio(candidate, background) >= 4.5f) return candidate
    }
    return StudioWhite
}

internal fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun relativeLuminance(color: Color): Float {
    fun linearize(channel: Float): Float =
        if (channel <= 0.03928f) channel / 12.92f else Math.pow(((channel + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
    return 0.2126f * linearize(color.red) +
        0.7152f * linearize(color.green) +
        0.0722f * linearize(color.blue)
}
