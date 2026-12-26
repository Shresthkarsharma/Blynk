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
        outlineVariant = MachinedBorder.copy(alpha = 0.65f),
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
