package com.example.ui.popup

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.PopupCardLook
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.SpecularHighlight
import com.example.ui.theme.StudioWhite

/**
 * Renders the selected card look surface and border behind stationary content.
 * Changing [cardLook] cross-fades only the chrome (~220ms) so hardware art stays anchored in place.
 * Animated accent/glow values are read inside DrawScope to avoid recomposing child content.
 */
@Composable
fun PopupCardLookContainer(
    cardLook: PopupCardLook,
    accentColor: Color,
    glowIntensity: Float,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 28.dp,
    instantColorTracking: Boolean = false,
    rippleOverlayColor: Color? = null,
    rippleOverlayProgress: () -> Float = { 0f },
    content: @Composable () -> Unit
) {
    val smoothAccentState = animateColorAsState(
        targetValue = accentColor,
        animationSpec = if (instantColorTracking) tween(0) else Motion.ambientSpring(),
        label = "card_look_accent"
    )
    val safeGlowState = animateFloatAsState(
        targetValue = glowIntensity.coerceIn(0.18f, 1f),
        animationSpec = if (instantColorTracking) tween(0) else Motion.ambientSpring(),
        label = "card_look_glow"
    )
    val shape = RoundedCornerShape(cornerRadius)

    Box(modifier = modifier.clip(shape)) {
        AnimatedContent(
            targetState = cardLook,
            transitionSpec = {
                fadeIn(Motion.standardTween()) togetherWith fadeOut(Motion.standardTween())
            },
            modifier = Modifier.matchParentSize(),
            label = "card_look_chrome_morph"
        ) { look ->
            Canvas(modifier = Modifier.fillMaxSize()) {
                val accent = smoothAccentState.value
                val glow = safeGlowState.value
                val radiusPx = cornerRadius.toPx()
                val cr = CornerRadius(radiusPx, radiusPx)

                // Solid charcoal backing on dark frosted looks prevents underlying UI text bleed-through
                when (look) {
                    PopupCardLook.FROST_GLASS,
                    PopupCardLook.HOLO_PRISM,
                    PopupCardLook.MIDNIGHT_VELVET -> drawRoundRect(
                        color = Color(0xFF0A0812).copy(alpha = 0.96f),
                        cornerRadius = cr
                    )
                    PopupCardLook.AURORA_GLOW,
                    PopupCardLook.TITANIUM_BRUSH,
                    PopupCardLook.CARBON_WEAVE,
                    PopupCardLook.STUDIO_GRID -> drawRoundRect(
                        color = MatteCarbon.copy(alpha = 0.98f),
                        cornerRadius = cr
                    )
                    else -> Unit
                }

                val bgBrush = when (look) {
                    PopupCardLook.CLEAN_SHEET -> Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFF7F8FC))
                    )
                    PopupCardLook.OBSIDIAN_MATTE -> Brush.verticalGradient(
                        listOf(MatteCarbon.copy(alpha = 0.99f), OledObsidian)
                    )
                    PopupCardLook.AURORA_GLOW -> Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.26f * glow), MatteCarbon.copy(alpha = 0.96f), OledObsidian)
                    )
                    PopupCardLook.FROST_GLASS -> Brush.linearGradient(
                        listOf(
                            Color(0xFF231D3A).copy(alpha = 0.92f),
                            Color(0xFF100C1E).copy(alpha = 0.96f),
                            Color(0xFF1A1530).copy(alpha = 0.93f)
                        )
                    )
                    PopupCardLook.CYBER_FRAME -> Brush.verticalGradient(
                        listOf(Color(0xFF07050E), Color(0xFF120E20))
                    )
                    PopupCardLook.TITANIUM_BRUSH -> Brush.linearGradient(
                        listOf(
                            Color(0xFF2E323A),
                            Color(0xFF1E2228),
                            Color(0xFF2A2E36),
                            Color(0xFF16191E)
                        )
                    )
                    PopupCardLook.CERAMIC_PEARL -> Brush.linearGradient(
                        listOf(
                            Color(0xFFFAF7F2),
                            Color(0xFFF2ECE2),
                            Color(0xFFF9F6F0)
                        )
                    )
                    PopupCardLook.MIDNIGHT_VELVET -> Brush.verticalGradient(
                        listOf(
                            Color(0xFF1B1433),
                            Color(0xFF100C20),
                            Color(0xFF090714)
                        )
                    )
                    PopupCardLook.SOLAR_MIST -> Brush.verticalGradient(
                        listOf(
                            Color(0xFFF6F9FF),
                            Color(0xFFECF1FA),
                            Color(0xFFFFFFFF)
                        )
                    )
                    PopupCardLook.HOLO_PRISM -> Brush.linearGradient(
                        listOf(
                            Color(0xFF13111C),
                            Color(0xFF0D0F18),
                            Color(0xFF171022)
                        )
                    )
                    PopupCardLook.CARBON_WEAVE -> Brush.verticalGradient(
                        listOf(
                            Color(0xFF1B1C20),
                            Color(0xFF101114)
                        )
                    )
                    PopupCardLook.STUDIO_GRID -> Brush.verticalGradient(
                        listOf(
                            Color(0xFF11151C),
                            Color(0xFF0B0E14)
                        )
                    )
                }
                drawRoundRect(brush = bgBrush, cornerRadius = cr)

                when (look) {
                    PopupCardLook.CLEAN_SHEET -> {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.7f), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.25f
                            )
                        )
                    }
                    PopupCardLook.AURORA_GLOW -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.34f * glow), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.14f),
                                radius = size.width * 0.78f
                            ),
                            radius = size.width * 0.78f,
                            center = Offset(size.width * 0.5f, size.height * 0.14f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.12f * glow), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.88f),
                                radius = size.width * 0.55f
                            ),
                            radius = size.width * 0.55f,
                            center = Offset(size.width * 0.85f, size.height * 0.88f)
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, StudioWhite.copy(alpha = 0.42f), Color.Transparent)
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.FROST_GLASS -> {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(StudioWhite.copy(alpha = 0.10f), Color.Transparent),
                                start = Offset.Zero,
                                end = Offset(size.width * 0.68f, size.height * 0.42f)
                            )
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, SpecularHighlight, StudioWhite.copy(alpha = 0.46f), SpecularHighlight, Color.Transparent)
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.CYBER_FRAME -> {
                        val pad = 10.dp.toPx()
                        val arm = 20.dp.toPx()
                        val stroke = 2.5.dp.toPx()
                        val bracketColor = accent.copy(alpha = 0.92f)
                        drawLine(bracketColor, Offset(pad, pad), Offset(pad + arm, pad), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(pad, pad), Offset(pad, pad + arm), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(size.width - pad, pad), Offset(size.width - pad - arm, pad), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + arm), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(pad, size.height - pad), Offset(pad + arm, size.height - pad), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - arm), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - arm, size.height - pad), stroke, StrokeCap.Round)
                        drawLine(bracketColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - arm), stroke, StrokeCap.Round)
                    }
                    PopupCardLook.OBSIDIAN_MATTE -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.18f * glow), Color.Transparent),
                                center = Offset(size.width * 0.5f, 0f),
                                radius = size.width * 0.70f
                            ),
                            radius = size.width * 0.70f,
                            center = Offset(size.width * 0.5f, 0f)
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, accent.copy(alpha = 0.55f), StudioWhite.copy(alpha = 0.36f), accent.copy(alpha = 0.55f), Color.Transparent)
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.TITANIUM_BRUSH -> {
                        val step = 5.dp.toPx()
                        val grainStroke = 0.7.dp.toPx()
                        var y = step
                        var index = 0
                        while (y < size.height) {
                            drawLine(
                                color = if (index % 2 == 0) StudioWhite.copy(alpha = 0.045f) else Color.Black.copy(alpha = 0.10f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = grainStroke
                            )
                            y += step
                            index++
                        }
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color(0xFFE2E8F0).copy(alpha = 0.12f),
                                    Color.Transparent
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width * 0.78f, size.height * 0.72f)
                            )
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, Color(0xFFE2E8F0).copy(alpha = 0.55f), accent.copy(alpha = 0.38f), Color.Transparent)
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.CERAMIC_PEARL -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = 0.85f),
                                    Color(0xFFF3E8D8).copy(alpha = 0.35f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.25f, size.height * 0.08f),
                                radius = size.width * 0.82f
                            ),
                            radius = size.width * 0.82f,
                            center = Offset(size.width * 0.25f, size.height * 0.08f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.09f * glow),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.85f, size.height * 0.88f),
                                radius = size.width * 0.65f
                            ),
                            radius = size.width * 0.65f,
                            center = Offset(size.width * 0.85f, size.height * 0.88f)
                        )
                    }
                    PopupCardLook.MIDNIGHT_VELVET -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color(0xFF5B3FA6).copy(alpha = 0.32f * glow),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.18f, size.height * 0.12f),
                                radius = size.width * 0.78f
                            ),
                            radius = size.width * 0.78f,
                            center = Offset(size.width * 0.18f, size.height * 0.12f)
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.22f * glow),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.86f, size.height * 0.82f),
                                radius = size.width * 0.68f
                            ),
                            radius = size.width * 0.68f,
                            center = Offset(size.width * 0.86f, size.height * 0.82f)
                        )
                        val innerInset = 1.5.dp.toPx()
                        drawRoundRect(
                            color = StudioWhite.copy(alpha = 0.06f),
                            topLeft = Offset(innerInset, innerInset),
                            size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                            cornerRadius = CornerRadius((radiusPx - innerInset).coerceAtLeast(2f)),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    PopupCardLook.SOLAR_MIST -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.16f * glow),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.5f, 0f),
                                radius = size.width * 0.85f
                            ),
                            radius = size.width * 0.85f,
                            center = Offset(size.width * 0.5f, 0f)
                        )
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.62f), Color.Transparent),
                                startY = 0f,
                                endY = size.height * 0.30f
                            )
                        )
                    }
                    PopupCardLook.HOLO_PRISM -> {
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color(0xFF22D3EE).copy(alpha = 0.18f * glow),
                                    Color.Transparent,
                                    accent.copy(alpha = 0.22f * glow),
                                    Color.Transparent,
                                    Color(0xFFF472B6).copy(alpha = 0.16f * glow)
                                ),
                                start = Offset.Zero,
                                end = Offset(size.width, size.height)
                            )
                        )
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color(0xFF22D3EE).copy(alpha = 0.65f),
                                    StudioWhite.copy(alpha = 0.72f),
                                    Color(0xFFF472B6).copy(alpha = 0.65f),
                                    Color.Transparent
                                )
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.4.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.CARBON_WEAVE -> {
                        val spacing = 12.dp.toPx()
                        val weaveStroke = 1.dp.toPx()
                        var x = -size.height
                        while (x < size.width + size.height) {
                            drawLine(
                                color = StudioWhite.copy(alpha = 0.032f),
                                start = Offset(x, 0f),
                                end = Offset(x + size.height, size.height),
                                strokeWidth = weaveStroke
                            )
                            drawLine(
                                color = Color.Black.copy(alpha = 0.14f),
                                start = Offset(x + spacing * 0.5f, 0f),
                                end = Offset(x + spacing * 0.5f - size.height, size.height),
                                strokeWidth = weaveStroke
                            )
                            x += spacing
                        }
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(Color.Transparent, accent.copy(alpha = 0.75f), Color.Transparent)
                            ),
                            start = Offset(radiusPx, 1.dp.toPx()),
                            end = Offset(size.width - radiusPx, 1.dp.toPx()),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    PopupCardLook.STUDIO_GRID -> {
                        val step = 18.dp.toPx()
                        val dotRadius = 1.dp.toPx()
                        var gx = step
                        while (gx < size.width) {
                            var gy = step
                            while (gy < size.height) {
                                drawCircle(
                                    color = StudioWhite.copy(alpha = 0.08f),
                                    radius = dotRadius,
                                    center = Offset(gx, gy)
                                )
                                gy += step
                            }
                            gx += step
                        }
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(accent.copy(alpha = 0.14f * glow), Color.Transparent),
                                center = Offset(size.width * 0.5f, size.height * 0.18f),
                                radius = size.width * 0.72f
                            ),
                            radius = size.width * 0.72f,
                            center = Offset(size.width * 0.5f, size.height * 0.18f)
                        )
                        val tickPad = 8.dp.toPx()
                        val tickLen = 7.dp.toPx()
                        val tickStroke = 1.4.dp.toPx()
                        val tickColor = accent.copy(alpha = 0.75f)
                        drawLine(tickColor, Offset(tickPad, tickPad + tickLen * 0.5f), Offset(tickPad + tickLen, tickPad + tickLen * 0.5f), tickStroke, StrokeCap.Round)
                        drawLine(tickColor, Offset(tickPad + tickLen * 0.5f, tickPad), Offset(tickPad + tickLen * 0.5f, tickPad + tickLen), tickStroke, StrokeCap.Round)
                        drawLine(tickColor, Offset(size.width - tickPad - tickLen, tickPad + tickLen * 0.5f), Offset(size.width - tickPad, tickPad + tickLen * 0.5f), tickStroke, StrokeCap.Round)
                        drawLine(tickColor, Offset(size.width - tickPad - tickLen * 0.5f, tickPad), Offset(size.width - tickPad - tickLen * 0.5f, tickPad + tickLen), tickStroke, StrokeCap.Round)
                    }
                }

                val rippleP = rippleOverlayProgress()
                if (rippleOverlayColor != null && rippleP > 0f && rippleP < 1f) {
                    val maxR = maxOf(size.width, size.height) * 1.15f
                    val currentR = maxR * rippleP
                    val fade = (1f - rippleP).coerceIn(0f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                rippleOverlayColor.copy(alpha = 0.24f * fade),
                                rippleOverlayColor.copy(alpha = 0.06f * fade),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.85f),
                            radius = currentR.coerceAtLeast(1f)
                        ),
                        radius = currentR,
                        center = Offset(size.width * 0.5f, size.height * 0.85f)
                    )
                }

                val borderBrush = when (look) {
                    PopupCardLook.CLEAN_SHEET -> Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFE3E7F0))
                    )
                    PopupCardLook.OBSIDIAN_MATTE -> Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.85f * glow.coerceAtLeast(0.55f)),
                            accent.copy(alpha = 0.22f),
                            MachinedBorder
                        )
                    )
                    PopupCardLook.AURORA_GLOW -> Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.45f * glow), accent.copy(alpha = 0.25f))
                    )
                    PopupCardLook.FROST_GLASS -> Brush.linearGradient(
                        listOf(StudioWhite.copy(alpha = 0.46f), accent.copy(alpha = 0.52f), StudioWhite.copy(alpha = 0.14f))
                    )
                    PopupCardLook.CYBER_FRAME -> Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.62f), MachinedBorder, accent.copy(alpha = 0.62f))
                    )
                    PopupCardLook.TITANIUM_BRUSH -> Brush.linearGradient(
                        listOf(Color(0xFFCBD5E1).copy(alpha = 0.65f), Color(0xFF475569).copy(alpha = 0.45f), accent.copy(alpha = 0.45f))
                    )
                    PopupCardLook.CERAMIC_PEARL -> Brush.verticalGradient(
                        listOf(Color(0xFFFFFFFF), Color(0xFFDCD3C4))
                    )
                    PopupCardLook.MIDNIGHT_VELVET -> Brush.linearGradient(
                        listOf(Color(0xFFA78BFA).copy(alpha = 0.65f), accent.copy(alpha = 0.36f), Color(0xFF312E81).copy(alpha = 0.55f))
                    )
                    PopupCardLook.SOLAR_MIST -> Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.42f), Color(0xFFDCE3F0))
                    )
                    PopupCardLook.HOLO_PRISM -> Brush.sweepGradient(
                        listOf(
                            Color(0xFF22D3EE).copy(alpha = 0.85f),
                            StudioWhite.copy(alpha = 0.68f),
                            Color(0xFFF472B6).copy(alpha = 0.85f),
                            accent.copy(alpha = 0.85f),
                            Color(0xFF22D3EE).copy(alpha = 0.85f)
                        ),
                        center = center
                    )
                    PopupCardLook.CARBON_WEAVE -> Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.72f), Color(0xFF333740), Color(0xFF1E2026))
                    )
                    PopupCardLook.STUDIO_GRID -> Brush.verticalGradient(
                        listOf(accent.copy(alpha = 0.55f), Color(0xFF2A313E), accent.copy(alpha = 0.35f))
                    )
                }
                val strokePx = (
                    if (look == PopupCardLook.CYBER_FRAME ||
                        look == PopupCardLook.CLEAN_SHEET ||
                        look == PopupCardLook.CERAMIC_PEARL ||
                        look == PopupCardLook.STUDIO_GRID
                    ) 1.dp else 1.5.dp
                    ).toPx()
                val half = strokePx / 2f
                drawRoundRect(
                    brush = borderBrush,
                    topLeft = Offset(half, half),
                    size = Size(size.width - strokePx, size.height - strokePx),
                    cornerRadius = cr,
                    style = Stroke(width = strokePx)
                )
            }
        }

        content()
    }
}
