package com.example.ui.screens

import android.graphics.Color as AndroidColor
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.DeviceAccentPresets
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.data.model.PopupCardLook
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.sensor.contrastOnAccent
import com.example.sensor.forLightSurfaceContrast
import com.example.ui.components.GifLibrarySection
import com.example.ui.components.HardwareMockupDisplay
import com.example.ui.popup.PopupCardLookContainer
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.enterStagger
import com.example.ui.theme.forDarkLabelContrast
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberReducedMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private enum class StudioSection(val label: String) {
    STYLE("Style"),
    COLOR("Color"),
    GIFS("GIFs")
}

private val SpectrumHueStops = listOf(
    Color(0xFFFF2D55),
    Color(0xFFFF9500),
    Color(0xFFD4FF00),
    Color(0xFF00E676),
    Color(0xFF00E5FF),
    Color(0xFF3B82F6),
    Color(0xFF9333EA),
    Color(0xFFFF2D55)
)

@Composable
fun ThemeStudioScreen(
    devices: List<DeviceProfile>,
    selectedDevice: DeviceProfile?,
    gifLibrary: List<GifAnimationAsset>,
    ambientLightState: AmbientLightState,
    ambientAdaptationEnabled: Boolean,
    onToggleAmbientLight: (Boolean) -> Unit,
    onSelectDevice: (Long) -> Unit,
    onUpdateTheme: (deviceId: Long, accentArgb: Long, glowIntensity: Float, cardLook: PopupCardLook) -> Unit,
    onOpenGifUpload: () -> Unit,
    onApplyGifToSelected: (GifAnimationAsset) -> Unit,
    onResetDeviceMedia: (Long) -> Unit,
    onEditGif: (GifAnimationAsset) -> Unit,
    onDeleteGif: (GifAnimationAsset) -> Unit,
    onLaunchPopup: (DeviceProfile) -> Unit,
    onLaunchPairingFx: (DeviceProfile) -> Unit,
    onAddManual: () -> Unit,
    modifier: Modifier = Modifier
) {
    val themePrimary = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Minimalist Header
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = stringResource(R.string.theme_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = StudioWhite
            )
            Text(
                text = stringResource(
                    if (selectedDevice != null) R.string.theme_subtitle_selected else R.string.theme_subtitle_empty
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = TechnicalSlate
            )
        }

        if (selectedDevice == null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(MatteCarbon)
                    .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(26.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Add a device to style its popup card, accent glow, and looping GIF.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate,
                    textAlign = TextAlign.Center
                )
                Button(
                    onClick = onAddManual,
                    shape = RoundedCornerShape(999.dp),
                    contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = themePrimary,
                        contentColor = themePrimary.contrastOnAccent()
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_add_device), fontWeight = FontWeight.SemiBold)
                }
            }

            GifLibrarySection(
                gifLibrary = gifLibrary,
                selectedDevice = null,
                accentColor = themePrimary,
                onUploadGif = onOpenGifUpload,
                onApplyGif = onApplyGifToSelected,
                onResetDeviceMedia = {},
                onEditGif = onEditGif,
                onDeleteGif = onDeleteGif
            )
            return
        }

        val scope = rememberCoroutineScope()
        val reducedMotion = rememberReducedMotion()
        var activeSection by rememberSaveable { mutableStateOf(StudioSection.STYLE) }

        var localAccentArgb by remember(selectedDevice.id) { mutableLongStateOf(selectedDevice.accentColorArgb) }
        var localGlow by remember(selectedDevice.id) {
            mutableFloatStateOf(selectedDevice.glowIntensity.takeIf { it.isFinite() }?.coerceIn(0.2f, 1f) ?: 0.78f)
        }
        var isDraggingHue by remember(selectedDevice.id) { mutableStateOf(false) }
        var isDraggingGlow by remember(selectedDevice.id) { mutableStateOf(false) }
        val hsvScratch = remember { FloatArray(3) }
        var localHue by remember(selectedDevice.id) {
            AndroidColor.colorToHSV(Color(selectedDevice.accentColorArgb).toArgb(), hsvScratch)
            mutableFloatStateOf(if (hsvScratch[0].isFinite()) hsvScratch[0].coerceIn(0f, 360f) else 260f)
        }

        var rippleSwatchColor by remember(selectedDevice.id) { mutableStateOf<Color?>(null) }
        val swatchRipple = remember(selectedDevice.id) { Animatable(0f) }

        LaunchedEffect(selectedDevice.accentColorArgb) {
            if (!isDraggingHue) {
                localAccentArgb = selectedDevice.accentColorArgb
                AndroidColor.colorToHSV(Color(selectedDevice.accentColorArgb).toArgb(), hsvScratch)
                if (hsvScratch[0].isFinite()) localHue = hsvScratch[0].coerceIn(0f, 360f)
            }
        }
        LaunchedEffect(selectedDevice.glowIntensity) {
            if (!isDraggingGlow && selectedDevice.glowIntensity.isFinite()) {
                localGlow = selectedDevice.glowIntensity.coerceIn(0.2f, 1f)
            }
        }

        val adapted = remember(
            localAccentArgb,
            localGlow,
            ambientLightState,
            ambientAdaptationEnabled
        ) {
            AmbientLightAdapter.adaptVisuals(
                baseAccent = Color(localAccentArgb),
                baseGlow = localGlow,
                ambientState = ambientLightState,
                isAdaptationEnabled = ambientAdaptationEnabled
            )
        }

        val isActivelyDragging = isDraggingHue || isDraggingGlow
        val activeAccent by animateColorAsState(
            targetValue = adapted.accentColor,
            animationSpec = if (isActivelyDragging) tween(0) else Motion.ambientSpring(),
            label = "studio_accent"
        )
        val activeGlow by animateFloatAsState(
            targetValue = adapted.glowIntensity,
            animationSpec = if (isActivelyDragging) tween(0) else Motion.ambientSpring(),
            label = "studio_glow"
        )

        // Quiet Pill Device Selector (only when multiple devices exist)
        if (devices.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                devices.forEach { device ->
                    val chosen = device.id == selectedDevice.id
                    val chipAccent = Color(device.accentColorArgb)
                    val chipInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(48.dp)
                            .pressScale(chipInteraction, pressedScale = 0.96f)
                            .semantics { selected = chosen }
                            .clickable(
                                interactionSource = chipInteraction,
                                indication = ripple(bounded = false, color = chipAccent),
                                role = Role.Tab,
                                onClick = { onSelectDevice(device.id) }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier
                                .height(38.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(
                                    if (chosen) chipAccent.copy(alpha = 0.16f) else MatteCarbon
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (chosen) chipAccent.copy(alpha = 0.65f) else MachinedBorder.copy(alpha = 0.85f),
                                    shape = RoundedCornerShape(999.dp)
                                )
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(chipAccent)
                            )
                            Text(
                                text = device.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (chosen) StudioWhite else TechnicalSlate,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp)
                            )
                        }
                    }
                }
            }
        }

        // Floating Atelier Live Preview Stage
        val isLightPreview = selectedDevice.cardLook.isLightSurface
        val previewAccent = if (isLightPreview) activeAccent.forLightSurfaceContrast() else activeAccent
        val previewInk = if (isLightPreview) Color(0xFF111318) else StudioWhite
        val previewMuted = if (isLightPreview) Color(0xFF5A6170) else TechnicalSlate
        val lookBadgeBg = if (isLightPreview) Color(0xFF111318).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
        val secondaryBtnBg = if (isLightPreview) Color(0xFF111318).copy(alpha = 0.06f) else Color.White.copy(alpha = 0.08f)
        val secondaryBtnBorder = if (isLightPreview) Color(0xFF111318).copy(alpha = 0.10f) else Color.White.copy(alpha = 0.12f)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    val glowRadius = size.maxDimension * 0.72f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                activeAccent.copy(alpha = (0.18f * activeGlow).coerceIn(0.04f, 0.22f)),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.5f, size.height * 0.46f),
                            radius = glowRadius
                        ),
                        radius = glowRadius,
                        center = Offset(size.width * 0.5f, size.height * 0.46f)
                    )
                }
        ) {
            PopupCardLookContainer(
                cardLook = selectedDevice.cardLook,
                accentColor = previewAccent,
                glowIntensity = activeGlow,
                cornerRadius = 28.dp,
                instantColorTracking = isActivelyDragging,
                rippleOverlayColor = rippleSwatchColor,
                rippleOverlayProgress = { swatchRipple.value },
                modifier = Modifier
                    .fillMaxWidth()
                    .enterStagger(0)
                    .testTag("studio_live_card_preview")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedDevice.name,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = previewInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp)
                        )
                        Text(
                            text = selectedDevice.cardLook.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = previewMuted,
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(lookBadgeBg)
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }

                    HardwareMockupDisplay(
                        formFactor = selectedDevice.formFactor,
                        accentColor = previewAccent,
                        glowIntensity = activeGlow,
                        customPhotoUri = selectedDevice.customPhotoUri,
                        animateLevitation = true,
                        instantColorTracking = isActivelyDragging,
                        onLightSurface = isLightPreview,
                        modifier = Modifier.size(152.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val previewBtnInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = { onLaunchPopup(selectedDevice) },
                            interactionSource = previewBtnInteraction,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(previewBtnInteraction)
                                .testTag("studio_preview_popup_button"),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = previewAccent,
                                contentColor = previewAccent.contrastOnAccent()
                            )
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(7.dp))
                            Text(stringResource(R.string.action_preview), fontWeight = FontWeight.SemiBold)
                        }

                        val pairingBtnInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .pressScale(pairingBtnInteraction)
                                .clip(RoundedCornerShape(999.dp))
                                .background(secondaryBtnBg)
                                .border(1.dp, secondaryBtnBorder, RoundedCornerShape(999.dp))
                                .clickable(
                                    interactionSource = pairingBtnInteraction,
                                    indication = ripple(bounded = true, color = previewAccent),
                                    role = Role.Button,
                                    onClick = { onLaunchPairingFx(selectedDevice) }
                                )
                                .testTag("studio_preview_pairing_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = previewAccent,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = stringResource(R.string.action_pair_animation),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = previewInk,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Seamless Segmented Pill Control: Style | Color | GIFs
        val slidingSegmentState = animateFloatAsState(
            targetValue = activeSection.ordinal.toFloat(),
            animationSpec = if (reducedMotion) tween(0) else Motion.expressiveSpring(),
            label = "studio_segment_slide"
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .enterStagger(1, distanceDp = 10f)
                .clip(RoundedCornerShape(999.dp))
                .background(MatteCarbon)
                .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(999.dp))
                .padding(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .drawBehind {
                        val count = StudioSection.entries.size
                        val slotWidth = size.width / count
                        val insetPx = 1.dp.toPx()
                        val pillX = slotWidth * slidingSegmentState.value + insetPx
                        val pillWidth = (slotWidth - insetPx * 2f).coerceAtLeast(0f)
                        val radius = CornerRadius(size.height / 2f, size.height / 2f)
                        drawRoundRect(
                            color = activeAccent.copy(alpha = 0.18f),
                            topLeft = Offset(pillX, 0f),
                            size = Size(pillWidth, size.height),
                            cornerRadius = radius
                        )
                        drawRoundRect(
                            color = activeAccent.copy(alpha = 0.34f),
                            topLeft = Offset(pillX, 0f),
                            size = Size(pillWidth, size.height),
                            cornerRadius = radius,
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
            ) {
                StudioSection.entries.forEach { section ->
                    val chosen = section == activeSection
                    val tabInteraction = remember { MutableInteractionSource() }
                    val labelColor by animateColorAsState(
                        targetValue = if (chosen) StudioWhite else TechnicalSlate,
                        animationSpec = Motion.fastTween(),
                        label = "studio_tab_label_${section.name}"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .pressScale(tabInteraction, pressedScale = 0.96f)
                            .clip(RoundedCornerShape(999.dp))
                            .semantics { selected = chosen }
                            .clickable(
                                interactionSource = tabInteraction,
                                indication = ripple(bounded = true, color = activeAccent),
                                role = Role.Tab,
                                onClick = { activeSection = section }
                            )
                            .testTag("studio_tab_${section.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = section.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium,
                            color = labelColor
                        )
                    }
                }
            }
        }

        // Active Control Panel
        AnimatedContent(
            targetState = activeSection,
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(Motion.fastTween()) togetherWith fadeOut(Motion.fastTween())
                } else {
                    val forward = targetState.ordinal >= initialState.ordinal
                    val slideFraction = 0.05f
                    (slideInHorizontally(Motion.standardTween()) {
                        if (forward) (it * slideFraction).toInt() else -(it * slideFraction).toInt()
                    } + fadeIn(Motion.standardTween())) togetherWith
                        (slideOutHorizontally(Motion.fastTween()) {
                            if (forward) -(it * slideFraction).toInt() else (it * slideFraction).toInt()
                        } + fadeOut(Motion.fastTween()))
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize(Motion.gentleSpring()),
            label = "studio_section_content"
        ) { section ->
            when (section) {
                StudioSection.STYLE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        // Sculpted Horizontal Surface Gallery
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(24.dp))
                                .background(MatteCarbon)
                                .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(24.dp))
                                .padding(vertical = 18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.label_card_finish),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = StudioWhite
                                    )
                                    Text(
                                        text = "${PopupCardLook.entries.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = activeAccent.forDarkLabelContrast(),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(activeAccent.copy(alpha = 0.16f))
                                            .padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = selectedDevice.cardLook.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TechnicalSlate,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PopupCardLook.entries.forEach { look ->
                                    CardLookSwatchCard(
                                        cardLook = look,
                                        accentColor = activeAccent,
                                        glowIntensity = activeGlow,
                                        isSelected = selectedDevice.cardLook == look,
                                        instantColorTracking = isActivelyDragging,
                                        onClick = {
                                            onUpdateTheme(
                                                selectedDevice.id,
                                                localAccentArgb,
                                                localGlow,
                                                look
                                            )
                                        },
                                        modifier = Modifier.testTag("card_look_${look.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        // Match room lighting toggle row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(22.dp))
                                .background(MatteCarbon)
                                .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(22.dp))
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(activeAccent.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LightMode,
                                        contentDescription = null,
                                        tint = activeAccent.forDarkLabelContrast(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(R.string.label_match_room_lighting),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = StudioWhite
                                    )
                                    Text(
                                        text = if (ambientLightState.isSensorAvailable) {
                                            "Adapts card glow · ${ambientLightState.lux.roundToInt()} lx"
                                        } else {
                                            "Light sensor unavailable"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TechnicalSlate
                                    )
                                }
                            }
                            Switch(
                                checked = ambientAdaptationEnabled,
                                enabled = ambientLightState.isSensorAvailable,
                                onCheckedChange = onToggleAmbientLight,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = activeAccent.contrastOnAccent(),
                                    checkedTrackColor = activeAccent,
                                    uncheckedThumbColor = TechnicalSlate,
                                    uncheckedTrackColor = OledObsidian,
                                    uncheckedBorderColor = MachinedBorder
                                ),
                                modifier = Modifier.testTag("ambient_light_switch")
                            )
                        }
                    }
                }

                StudioSection.COLOR -> {
                    val activePresetName = remember(localAccentArgb) {
                        DeviceAccentPresets.all.firstOrNull { it.accentArgb == localAccentArgb }?.name ?: "Custom"
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(MatteCarbon)
                            .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(24.dp))
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Accent",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioWhite
                                )
                                Text(
                                    text = "${DeviceAccentPresets.all.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = activeAccent.forDarkLabelContrast(),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(activeAccent.copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(activeAccent)
                                )
                                Text(
                                    text = activePresetName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TechnicalSlate
                                )
                            }
                        }

                        // Curated Glowing Color Orbs
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DeviceAccentPresets.all.forEach { preset ->
                                val swatch = Color(preset.accentArgb)
                                val isPicked = localAccentArgb == preset.accentArgb
                                val swatchInteraction = remember { MutableInteractionSource() }
                                val scale by animateFloatAsState(
                                    targetValue = if (isPicked) 1.06f else 1f,
                                    animationSpec = Motion.expressiveSpring(),
                                    label = "swatch_scale"
                                )
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .pressScale(swatchInteraction, pressedScale = 0.90f)
                                        .graphicsLayer {
                                            scaleX = scale
                                            scaleY = scale
                                        }
                                        .clip(CircleShape)
                                        .border(
                                            width = if (isPicked) 2.dp else 0.dp,
                                            color = if (isPicked) swatch.copy(alpha = 0.75f) else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = 1.dp,
                                            color = Color.White.copy(alpha = if (isPicked) 0.45f else 0.14f),
                                            shape = CircleShape
                                        )
                                        .semantics {
                                            contentDescription = "${preset.name} accent color"
                                            selected = isPicked
                                        }
                                        .clickable(
                                            interactionSource = swatchInteraction,
                                            indication = ripple(bounded = true, color = swatch.contrastOnAccent()),
                                            role = Role.RadioButton
                                        ) {
                                            localAccentArgb = preset.accentArgb
                                            AndroidColor.colorToHSV(swatch.toArgb(), hsvScratch)
                                            if (hsvScratch[0].isFinite()) localHue = hsvScratch[0].coerceIn(0f, 360f)
                                            if (!reducedMotion) {
                                                rippleSwatchColor = swatch
                                                scope.launch {
                                                    swatchRipple.snapTo(0f)
                                                    swatchRipple.animateTo(1f, Motion.emphasizedTween())
                                                }
                                            }
                                            onUpdateTheme(
                                                selectedDevice.id,
                                                preset.accentArgb,
                                                localGlow,
                                                selectedDevice.cardLook
                                            )
                                        }
                                        .testTag("theme_preset_${preset.id}"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    androidx.compose.animation.AnimatedVisibility(
                                        visible = isPicked,
                                        enter = scaleIn(Motion.expressiveSpring()) + fadeIn(Motion.fastTween()),
                                        exit = scaleOut(Motion.fastTween()) + fadeOut(Motion.fastTween())
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = null,
                                            tint = swatch.contrastOnAccent(),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = MachinedBorder.copy(alpha = 0.35f))

                        // Minimalist Hue Rail
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Hue", style = MaterialTheme.typography.bodyMedium, color = TechnicalSlate)
                                Text(
                                    text = "${localHue.toInt()}°",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioWhite
                                )
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 8.dp)
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(Brush.horizontalGradient(SpectrumHueStops))
                                )
                                Slider(
                                    value = localHue,
                                    onValueChange = { nextHue ->
                                        isDraggingHue = true
                                        localHue = nextHue
                                        hsvScratch[0] = nextHue
                                        hsvScratch[1] = 0.92f
                                        hsvScratch[2] = 1.0f
                                        val rgb = AndroidColor.HSVToColor(hsvScratch)
                                        localAccentArgb = (rgb.toLong() and 0xFFFFFFFFL)
                                    },
                                    onValueChangeFinished = {
                                        isDraggingHue = false
                                        onUpdateTheme(
                                            selectedDevice.id,
                                            localAccentArgb,
                                            localGlow,
                                            selectedDevice.cardLook
                                        )
                                    },
                                    valueRange = 0f..360f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = StudioWhite,
                                        activeTrackColor = Color.Transparent,
                                        inactiveTrackColor = Color.Transparent
                                    ),
                                    modifier = Modifier
                                        .semantics {
                                            contentDescription = "Accent hue"
                                            stateDescription = "${localHue.toInt()} degrees"
                                        }
                                        .testTag("theme_hue_slider")
                                )
                            }
                        }

                        // Glow Intensity Rail
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Glow", style = MaterialTheme.typography.bodyMedium, color = TechnicalSlate)
                                Text(
                                    text = "${(localGlow * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = StudioWhite
                                )
                            }
                            Slider(
                                value = localGlow,
                                onValueChange = { nextGlow ->
                                    isDraggingGlow = true
                                    localGlow = nextGlow.coerceIn(0.2f, 1.0f)
                                },
                                onValueChangeFinished = {
                                    isDraggingGlow = false
                                    onUpdateTheme(
                                        selectedDevice.id,
                                        localAccentArgb,
                                        localGlow,
                                        selectedDevice.cardLook
                                    )
                                },
                                valueRange = 0.2f..1.0f,
                                colors = SliderDefaults.colors(
                                    thumbColor = activeAccent,
                                    activeTrackColor = activeAccent,
                                    inactiveTrackColor = MatteElevated
                                ),
                                modifier = Modifier
                                    .semantics {
                                        contentDescription = "Glow intensity"
                                        stateDescription = "${(localGlow * 100).roundToInt()} percent"
                                    }
                                    .testTag("theme_glow_slider")
                            )
                        }
                    }
                }

                StudioSection.GIFS -> {
                    GifLibrarySection(
                        gifLibrary = gifLibrary,
                        selectedDevice = selectedDevice,
                        accentColor = activeAccent,
                        onUploadGif = onOpenGifUpload,
                        onApplyGif = onApplyGifToSelected,
                        onResetDeviceMedia = { onResetDeviceMedia(selectedDevice.id) },
                        onEditGif = onEditGif,
                        onDeleteGif = onDeleteGif
                    )
                }
            }
        }
    }
}

@Composable
private fun CardLookSwatchCard(
    cardLook: PopupCardLook,
    accentColor: Color,
    glowIntensity: Float,
    isSelected: Boolean,
    instantColorTracking: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isLightTile = cardLook.isLightSurface
    val tileAccent = if (isLightTile) accentColor.forLightSurfaceContrast() else accentColor
    val miniInk = if (isLightTile) Color(0xFF111318) else StudioWhite

    Column(
        modifier = modifier
            .width(108.dp)
            .pressScale(interactionSource, pressedScale = 0.96f)
            .semantics {
                selected = isSelected
                contentDescription = cardLook.displayName
            }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, color = tileAccent),
                role = Role.RadioButton,
                onClick = onClick
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(
                    width = if (isSelected) 2.dp else 0.dp,
                    color = if (isSelected) accentColor else Color.Transparent,
                    shape = RoundedCornerShape(18.dp)
                )
                .padding(if (isSelected) 3.dp else 0.dp)
        ) {
            PopupCardLookContainer(
                cardLook = cardLook,
                accentColor = if (isSelected) tileAccent else tileAccent.copy(alpha = 0.45f),
                glowIntensity = glowIntensity,
                cornerRadius = 15.dp,
                instantColorTracking = instantColorTracking,
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                ) {
                    // Miniature card layout silhouette (subtle orb + bar)
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(tileAccent.copy(alpha = 0.24f))
                                .border(1.5.dp, tileAccent.copy(alpha = 0.85f), CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .width(42.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(miniInk.copy(alpha = 0.22f))
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSelected,
                        enter = scaleIn(Motion.expressiveSpring()) + fadeIn(Motion.fastTween()),
                        exit = scaleOut(Motion.fastTween()) + fadeOut(Motion.fastTween()),
                        modifier = Modifier.align(Alignment.TopEnd)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(tileAccent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = tileAccent.contrastOnAccent(),
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Text(
            text = cardLook.displayName,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isSelected) StudioWhite else TechnicalSlate,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
