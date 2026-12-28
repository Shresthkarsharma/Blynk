package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GifLibraryStorage
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.data.model.GifFrameStyle
import com.example.data.prefs.AppPreferences
import com.example.security.InputSanitizer
import com.example.sensor.contrastOnAccent
import com.example.ui.theme.BlynkLavender
import com.example.ui.theme.LowBatteryEmber
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.SpecularHighlight
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.forDarkLabelContrast

@Composable
fun GifLibrarySection(
    gifLibrary: List<GifAnimationAsset>,
    selectedDevice: DeviceProfile?,
    accentColor: Color,
    onUploadGif: () -> Unit,
    onApplyGif: (GifAnimationAsset) -> Unit,
    onResetDeviceMedia: () -> Unit,
    onEditGif: (GifAnimationAsset) -> Unit,
    onDeleteGif: (GifAnimationAsset) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf<DeviceFormFactor?>(null) }

    val availableFactors = remember(gifLibrary) {
        gifLibrary.map { it.formFactor }.distinct()
    }
    val filteredLibrary = remember(gifLibrary, searchQuery, activeFilter) {
        val q = searchQuery.trim()
        gifLibrary.filter { asset ->
            val factorMatch = activeFilter == null || asset.formFactor == activeFilter
            val queryMatch = q.isEmpty() ||
                asset.title.contains(q, ignoreCase = true) ||
                asset.modelKeyword.contains(q, ignoreCase = true) ||
                asset.formFactor.displayName.contains(q, ignoreCase = true)
            factorMatch && queryMatch
        }
    }

    val context = LocalContext.current
    val activeFrameStyle by AppPreferences.gifFrameStyle.collectAsStateWithLifecycle()
    val localVaultSummary = remember(gifLibrary) {
        GifLibraryStorage.getLocalVaultSummary(context)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MatteCarbon)
            .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(24.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Section Header + Upload CTA
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "GIF Library",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = StudioWhite
                    )
                    Text(
                        text = "${gifLibrary.size}/${InputSanitizer.MAX_STORED_GIFS}",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor.forDarkLabelContrast(),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(accentColor.copy(alpha = 0.14f))
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = if (selectedDevice != null) {
                        "Tap any GIF to animate ${selectedDevice.name}"
                    } else {
                        "Custom looping animations for your devices"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TechnicalSlate,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(8.dp))

            Button(
                onClick = onUploadGif,
                shape = RoundedCornerShape(999.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = accentColor.contrastOnAccent()
                ),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("open_gif_upload_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("Add GIF", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }

        // Local App Vault Status Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MatteElevated.copy(alpha = 0.70f))
                .border(1.dp, MachinedBorder.copy(alpha = 0.90f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .testTag("gif_local_vault_banner"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = accentColor.forDarkLabelContrast(),
                modifier = Modifier.size(17.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = if (localVaultSummary.fileCount > 0) {
                        "Saved in App Storage · ${localVaultSummary.fileCount} ${if (localVaultSummary.fileCount == 1) "file" else "files"} · ${localVaultSummary.formattedSize}"
                    } else {
                        "Local App Storage Ready"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = StudioWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "GIFs are copied privately into Blynk and stay even if deleted from your phone.",
                    style = MaterialTheme.typography.labelSmall,
                    color = TechnicalSlate,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // Quick reset strip if selected device currently uses custom GIF or photo
        if (selectedDevice?.customPhotoUri != null) {
            val isGif = InputSanitizer.isGifUri(selectedDevice.customPhotoUri)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.10f))
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.GifBox,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isGif) "Custom GIF active" else "Custom photo active",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StudioWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onResetDeviceMedia,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, MachinedBorder),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("reset_device_media_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = null,
                        tint = TechnicalSlate,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("3D Mockup", style = MaterialTheme.typography.labelSmall, color = StudioWhite)
                }
            }
        }

        // Selectable GIF & Photo Frame Design Strip
        GifFrameStylePickerSection(
            selectedStyle = activeFrameStyle,
            accentColor = accentColor,
            onSelectStyle = { style ->
                AppPreferences.setGifFrameStyle(context, style)
            }
        )

        if (gifLibrary.isEmpty()) {
            // Empty GIF library invitation
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MatteElevated.copy(alpha = 0.72f))
                    .border(1.dp, MachinedBorder, RoundedCornerShape(18.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = ripple(bounded = true, color = accentColor),
                        role = Role.Button,
                        onClick = onUploadGif
                    )
                    .padding(horizontal = 18.dp, vertical = 22.dp)
                    .testTag("gif_library_empty_card"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GifBox,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Text(
                    text = "No GIFs Saved Yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = StudioWhite
                )
                Text(
                    text = "Import .gif animations into Blynk's private app storage — they remain safe even if removed from your device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            // Search bar when library has multiple entries
            if (gifLibrary.size >= 4) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it.take(32) },
                    placeholder = { Text("Filter by title or model...") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = TechnicalSlate,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Clear search",
                                    tint = TechnicalSlate,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    } else {
                        null
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentColor,
                        unfocusedBorderColor = MachinedBorder,
                        focusedContainerColor = MatteElevated,
                        unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                        focusedTextColor = StudioWhite,
                        unfocusedTextColor = StudioWhite,
                        focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.75f),
                        unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.75f),
                        cursorColor = accentColor
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gif_library_search_input")
                )
            }

            // Category filter pills when multiple form factors exist
            if (availableFactors.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = activeFilter == null,
                        onClick = { activeFilter = null },
                        label = { Text("All (${gifLibrary.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.22f),
                            selectedLabelColor = accentColor,
                            containerColor = MatteElevated,
                            labelColor = StudioWhite
                        )
                    )
                    availableFactors.forEach { factor ->
                        FilterChip(
                            selected = activeFilter == factor,
                            onClick = { activeFilter = if (activeFilter == factor) null else factor },
                            label = { Text(factor.displayName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accentColor.copy(alpha = 0.22f),
                                selectedLabelColor = accentColor,
                                containerColor = MatteElevated,
                                labelColor = StudioWhite
                            )
                        )
                    }
                }
            }

            if (filteredLibrary.isEmpty()) {
                Text(
                    text = "No GIFs match your filter.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TechnicalSlate,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                // 2-column grid of saved GIF cards (keyed by asset.id to avoid re-decoding untouched cards)
                filteredLibrary.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { asset ->
                            key(asset.id) {
                                val isActive = selectedDevice?.customPhotoUri == asset.fileUri
                                GifLibraryCard(
                                    asset = asset,
                                    isActiveOnDevice = isActive,
                                    canApply = selectedDevice != null,
                                    accentColor = accentColor,
                                    onApply = { onApplyGif(asset) },
                                    onEdit = { onEditGif(asset) },
                                    onDelete = { onDeleteGif(asset) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GifLibraryCard(
    asset: GifAnimationAsset,
    isActiveOnDevice: Boolean,
    canApply: Boolean,
    accentColor: Color,
    onApply: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleState = animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = Motion.snappySpring(),
        label = "gif_card_scale"
    )
    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scaleState.value
                scaleY = scaleState.value
            }
            .clip(RoundedCornerShape(18.dp))
            .background(MatteElevated)
            .border(
                width = if (isActiveOnDevice) 1.5.dp else 1.dp,
                color = if (isActiveOnDevice) accentColor else MachinedBorder,
                shape = RoundedCornerShape(18.dp)
            )
            .then(
                if (canApply) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = accentColor),
                        role = Role.Button,
                        onClick = onApply
                    )
                } else {
                    Modifier
                }
            )
            .padding(10.dp)
            .testTag("gif_library_card_${asset.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Live GIF preview box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(OledObsidian)
        ) {
            AnimatedGifImage(
                uriString = asset.fileUri,
                contentDescription = "${asset.title} GIF animation",
                animate = true,
                centerCrop = true,
                maxDecodeDim = 240,
                modifier = Modifier.fillMaxSize()
            )

            val cardContext = LocalContext.current
            val isLocalVaultCopy = remember(asset.fileUri) {
                GifLibraryStorage.isStoredLocallyInApp(cardContext, asset.fileUri)
            }

            // File size & local-vault badge
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(OledObsidian.copy(alpha = 0.80f))
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isLocalVaultCopy) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = "Saved in local app storage",
                        tint = accentColor,
                        modifier = Modifier.size(11.dp)
                    )
                }
                Text(
                    text = asset.formattedSize,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioWhite
                )
            }

            // Active checkmark indicator
            if (isActiveOnDevice) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Active on selected device",
                        tint = accentColor.contrastOnAccent(),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = asset.title,
                style = MaterialTheme.typography.titleMedium,
                color = StudioWhite,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = asset.modelKeyword.ifBlank { asset.formFactor.displayName },
                style = MaterialTheme.typography.labelSmall,
                color = if (asset.modelKeyword.isNotBlank()) accentColor else TechnicalSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = when {
                    isActiveOnDevice -> "Active on popup"
                    canApply -> "Tap card to apply"
                    else -> "Saved in library"
                },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isActiveOnDevice) FontWeight.Bold else FontWeight.Medium,
                color = if (isActiveOnDevice) accentColor else TechnicalSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("edit_gif_button_${asset.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit ${asset.title}",
                    tint = TechnicalSlate,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_gif_button_${asset.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete ${asset.title}",
                    tint = LowBatteryEmber.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun GifFrameStylePickerSection(
    selectedStyle: GifFrameStyle,
    accentColor: Color,
    onSelectStyle: (GifFrameStyle) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "GIF FRAME DESIGN",
                    style = MaterialTheme.typography.labelSmall,
                    color = TechnicalSlate
                )
                Text(
                    text = "${GifFrameStyle.entries.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = accentColor.forDarkLabelContrast(),
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 1.dp)
                )
            }
            Text(
                text = selectedStyle.displayName,
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.forDarkLabelContrast(),
                fontWeight = FontWeight.Bold
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                items = GifFrameStyle.entries,
                key = { it.name }
            ) { style ->
                val isSelected = style == selectedStyle
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val scaleState = animateFloatAsState(
                    targetValue = if (pressed) 0.95f else 1f,
                    animationSpec = Motion.snappySpring(),
                    label = "gif_frame_chip_scale"
                )

                Column(
                    modifier = Modifier
                        .width(96.dp)
                        .graphicsLayer {
                            scaleX = scaleState.value
                            scaleY = scaleState.value
                        }
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSelected) accentColor.copy(alpha = 0.16f) else MatteElevated.copy(alpha = 0.85f)
                        )
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) accentColor else MachinedBorder,
                            shape = RoundedCornerShape(16.dp)
                        )
                        .semantics { selected = isSelected }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = ripple(bounded = true, color = accentColor),
                            role = Role.RadioButton,
                            onClick = { onSelectStyle(style) }
                        )
                        .padding(horizontal = 8.dp, vertical = 9.dp)
                        .testTag("gif_frame_${style.name.lowercase()}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Miniature frame silhouette preview
                    Canvas(modifier = Modifier.size(34.dp)) {
                        val w = size.width
                        val h = size.height
                        when (style) {
                            GifFrameStyle.AURORA_RING -> {
                                drawRoundRect(
                                    brush = Brush.sweepGradient(
                                        listOf(accentColor, BlynkLavender, StudioWhite, accentColor),
                                        center = center
                                    ),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                    style = Stroke(width = 2.4.dp.toPx())
                                )
                            }
                            GifFrameStyle.CYBER_VISOR -> {
                                val arm = 8.dp.toPx()
                                val s = 2.2.dp.toPx()
                                drawLine(accentColor, Offset(2f, 2f), Offset(2f + arm, 2f), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(2f, 2f), Offset(2f, 2f + arm), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(w - 2f, 2f), Offset(w - 2f - arm, 2f), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(w - 2f, 2f), Offset(w - 2f, 2f + arm), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(2f, h - 2f), Offset(2f + arm, h - 2f), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(2f, h - 2f), Offset(2f, h - 2f - arm), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(w - 2f, h - 2f), Offset(w - 2f - arm, h - 2f), s, StrokeCap.Round)
                                drawLine(accentColor, Offset(w - 2f, h - 2f), Offset(w - 2f, h - 2f - arm), s, StrokeCap.Round)
                            }
                            GifFrameStyle.NEON_PORTAL -> {
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.28f),
                                    radius = size.minDimension * 0.44f,
                                    style = Stroke(width = 4.5.dp.toPx())
                                )
                                drawCircle(
                                    color = accentColor,
                                    radius = size.minDimension * 0.44f,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                            GifFrameStyle.STUDIO_POLAROID -> {
                                drawRoundRect(
                                    color = StudioWhite.copy(alpha = 0.85f),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                    style = Stroke(width = 2.dp.toPx())
                                )
                                drawRect(
                                    color = StudioWhite.copy(alpha = 0.85f),
                                    topLeft = Offset(2f, h - 7.dp.toPx()),
                                    size = Size(w - 4f, 6.dp.toPx())
                                )
                                drawLine(
                                    color = accentColor,
                                    start = Offset(w * 0.34f, h - 3.5.dp.toPx()),
                                    end = Offset(w * 0.66f, h - 3.5.dp.toPx()),
                                    strokeWidth = 1.6.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                            }
                            GifFrameStyle.MINIMAL_EDGE -> {
                                drawRoundRect(
                                    color = accentColor.copy(alpha = 0.85f),
                                    cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx()),
                                    style = Stroke(width = 1.5.dp.toPx())
                                )
                            }
                            GifFrameStyle.PRISM_HEX -> {
                                val inset = 2.dp.toPx()
                                val cut = (size.minDimension - inset * 2f) * 0.24f
                                val octPath = Path().apply {
                                    moveTo(inset + cut, inset)
                                    lineTo(w - inset - cut, inset)
                                    lineTo(w - inset, inset + cut)
                                    lineTo(w - inset, h - inset - cut)
                                    lineTo(w - inset - cut, h - inset)
                                    lineTo(inset + cut, h - inset)
                                    lineTo(inset, h - inset - cut)
                                    lineTo(inset, inset + cut)
                                    close()
                                }
                                drawPath(
                                    path = octPath,
                                    brush = Brush.sweepGradient(
                                        listOf(accentColor, StudioWhite, BlynkLavender, accentColor),
                                        center = center
                                    ),
                                    style = Stroke(width = 2.2.dp.toPx(), join = StrokeJoin.Miter)
                                )
                            }
                            GifFrameStyle.VINYL_DISC -> {
                                val outerR = size.minDimension * 0.45f
                                drawCircle(
                                    color = Color(0xFF0A0B10),
                                    radius = outerR,
                                    style = Stroke(width = 5.5.dp.toPx())
                                )
                                drawCircle(
                                    color = StudioWhite.copy(alpha = 0.25f),
                                    radius = outerR,
                                    style = Stroke(width = 1.dp.toPx())
                                )
                                drawCircle(
                                    color = accentColor,
                                    radius = outerR * 0.52f,
                                    style = Stroke(width = 1.8.dp.toPx())
                                )
                            }
                            GifFrameStyle.FILM_REEL -> {
                                drawRoundRect(
                                    color = accentColor.copy(alpha = 0.85f),
                                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                                    style = Stroke(width = 1.6.dp.toPx())
                                )
                                val railXLeft = 4.5.dp.toPx()
                                val railXRight = w - 4.5.dp.toPx()
                                val dotSize = Size(2.6.dp.toPx(), 3.6.dp.toPx())
                                for (i in 0 until 4) {
                                    val y = 4.dp.toPx() + i * 7.2.dp.toPx()
                                    drawRoundRect(
                                        color = StudioWhite.copy(alpha = 0.80f),
                                        topLeft = Offset(railXLeft - dotSize.width / 2f, y),
                                        size = dotSize,
                                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                    )
                                    drawRoundRect(
                                        color = StudioWhite.copy(alpha = 0.80f),
                                        topLeft = Offset(railXRight - dotSize.width / 2f, y),
                                        size = dotSize,
                                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                                    )
                                }
                            }
                            GifFrameStyle.SONIC_WAVE -> {
                                val bars = 14
                                val innerR = size.minDimension * 0.30f
                                for (i in 0 until bars) {
                                    val theta = (i.toFloat() / bars) * 2f * PI.toFloat()
                                    val len = if (i % 2 == 0) 4.6.dp.toPx() else 2.6.dp.toPx()
                                    val c = cos(theta)
                                    val s = sin(theta)
                                    drawLine(
                                        color = if (i % 3 == 0) StudioWhite else accentColor,
                                        start = Offset(center.x + c * innerR, center.y + s * innerR),
                                        end = Offset(center.x + c * (innerR + len), center.y + s * (innerR + len)),
                                        strokeWidth = 1.7.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.8f),
                                    radius = innerR * 0.88f,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                            }
                            GifFrameStyle.LIQUID_CHROME -> {
                                drawRoundRect(
                                    brush = Brush.sweepGradient(
                                        listOf(Color(0xFF94A3B8), StudioWhite, accentColor, Color(0xFF475569), StudioWhite),
                                        center = center
                                    ),
                                    cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                                    style = Stroke(width = 2.8.dp.toPx())
                                )
                                val innerInset = 4.5.dp.toPx()
                                drawRoundRect(
                                    color = StudioWhite.copy(alpha = 0.65f),
                                    topLeft = Offset(innerInset, innerInset),
                                    size = Size(w - innerInset * 2f, h - innerInset * 2f),
                                    cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                                    style = Stroke(width = 1.dp.toPx())
                                )
                            }
                            GifFrameStyle.STARBURST_HALO -> {
                                val rays = 12
                                val innerR = size.minDimension * 0.29f
                                for (i in 0 until rays) {
                                    val theta = (i.toFloat() / rays) * 2f * PI.toFloat()
                                    val major = i % 2 == 0
                                    val len = if (major) 5.5.dp.toPx() else 3.2.dp.toPx()
                                    val c = cos(theta)
                                    val s = sin(theta)
                                    drawLine(
                                        color = if (major) accentColor else StudioWhite.copy(alpha = 0.78f),
                                        start = Offset(center.x + c * innerR, center.y + s * innerR),
                                        end = Offset(center.x + c * (innerR + len), center.y + s * (innerR + len)),
                                        strokeWidth = if (major) 1.8.dp.toPx() else 1.2.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                                drawCircle(
                                    color = accentColor.copy(alpha = 0.85f),
                                    radius = innerR,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                            }
                            GifFrameStyle.FROST_CAPSULE -> {
                                val r = CornerRadius(14.dp.toPx(), 14.dp.toPx())
                                drawRoundRect(
                                    color = StudioWhite.copy(alpha = 0.24f),
                                    cornerRadius = r,
                                    style = Stroke(width = 3.2.dp.toPx())
                                )
                                drawRoundRect(
                                    color = accentColor.copy(alpha = 0.82f),
                                    cornerRadius = r,
                                    style = Stroke(width = 1.2.dp.toPx())
                                )
                                val rivetR = 1.4.dp.toPx()
                                val ox = w * 0.27f
                                val oy = 2.dp.toPx()
                                drawCircle(StudioWhite, rivetR, Offset(ox, oy))
                                drawCircle(StudioWhite, rivetR, Offset(w - ox, oy))
                                drawCircle(StudioWhite, rivetR, Offset(ox, h - oy))
                                drawCircle(StudioWhite, rivetR, Offset(w - ox, h - oy))
                            }
                            GifFrameStyle.RADAR_SWEEP -> {
                                val rad = size.minDimension * 0.44f
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        listOf(Color.Transparent, accentColor.copy(alpha = 0.35f), accentColor, StudioWhite, Color.Transparent),
                                        center = center
                                    ),
                                    radius = rad,
                                    style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round)
                                )
                                for (i in 0 until 4) {
                                    val theta = i * (PI.toFloat() / 2f)
                                    val c = cos(theta)
                                    val s = sin(theta)
                                    drawLine(
                                        color = StudioWhite.copy(alpha = 0.82f),
                                        start = Offset(center.x + c * (rad - 3.dp.toPx()), center.y + s * (rad - 3.dp.toPx())),
                                        end = Offset(center.x + c * (rad + 1.dp.toPx()), center.y + s * (rad + 1.dp.toPx())),
                                        strokeWidth = 1.3.dp.toPx(),
                                        cap = StrokeCap.Round
                                    )
                                }
                            }
                            GifFrameStyle.RETRO_CASSETTE -> {
                                drawRoundRect(
                                    color = StudioWhite.copy(alpha = 0.72f),
                                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                                    style = Stroke(width = 1.8.dp.toPx())
                                )
                                drawRect(
                                    color = Color(0xFF141122),
                                    topLeft = Offset(2f, h - 8.dp.toPx()),
                                    size = Size(w - 4f, 6.5.dp.toPx())
                                )
                                drawLine(
                                    color = accentColor,
                                    start = Offset(w * 0.24f, h - 4.8.dp.toPx()),
                                    end = Offset(w * 0.76f, h - 4.8.dp.toPx()),
                                    strokeWidth = 2.dp.toPx(),
                                    cap = StrokeCap.Round
                                )
                                drawCircle(StudioWhite.copy(alpha = 0.85f), 1.3.dp.toPx(), Offset(4.dp.toPx(), h - 4.8.dp.toPx()))
                                drawCircle(StudioWhite.copy(alpha = 0.85f), 1.3.dp.toPx(), Offset(w - 4.dp.toPx(), h - 4.8.dp.toPx()))
                            }
                            GifFrameStyle.SOLAR_ECLIPSE -> {
                                val rad = size.minDimension * 0.44f
                                drawCircle(
                                    color = Color(0xFF05040A),
                                    radius = rad,
                                    style = Stroke(width = 3.5.dp.toPx())
                                )
                                drawCircle(
                                    brush = Brush.sweepGradient(
                                        listOf(Color.Transparent, accentColor.copy(alpha = 0.75f), StudioWhite, Color.Transparent, Color.Transparent),
                                        center = center
                                    ),
                                    radius = rad,
                                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                                )
                            }
                            GifFrameStyle.DIAMOND_CUT -> {
                                val inset = 1.5.dp.toPx()
                                val cut = (size.minDimension - inset * 2f) * 0.28f
                                val outer = Path().apply {
                                    moveTo(inset + cut, inset)
                                    lineTo(w - inset - cut, inset)
                                    lineTo(w - inset, inset + cut)
                                    lineTo(w - inset, h - inset - cut)
                                    lineTo(w - inset - cut, h - inset)
                                    lineTo(inset + cut, h - inset)
                                    lineTo(inset, h - inset - cut)
                                    lineTo(inset, inset + cut)
                                    close()
                                }
                                drawPath(
                                    path = outer,
                                    brush = Brush.linearGradient(listOf(StudioWhite, accentColor, BlynkLavender)),
                                    style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Miter)
                                )
                                val innerInset = 5.dp.toPx()
                                val innerCut = (size.minDimension - innerInset * 2f) * 0.28f
                                val inner = Path().apply {
                                    moveTo(innerInset + innerCut, innerInset)
                                    lineTo(w - innerInset - innerCut, innerInset)
                                    lineTo(w - innerInset, innerInset + innerCut)
                                    lineTo(w - innerInset, h - innerInset - innerCut)
                                    lineTo(w - innerInset - innerCut, h - innerInset)
                                    lineTo(innerInset + innerCut, h - innerInset)
                                    lineTo(innerInset, h - innerInset - innerCut)
                                    lineTo(innerInset, innerInset + innerCut)
                                    close()
                                }
                                drawPath(
                                    path = inner,
                                    color = StudioWhite.copy(alpha = 0.7f),
                                    style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Miter)
                                )
                            }
                        }
                    }

                    Text(
                        text = style.displayName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) StudioWhite else TechnicalSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GifUploadEditSheet(
    editingAsset: GifAnimationAsset?,
    selectedDevice: DeviceProfile?,
    accentColor: Color,
    errorMessage: String? = null,
    onClearError: () -> Unit = {},
    onDismiss: () -> Unit,
    onSaveNewGif: (
        sourceUri: Uri,
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor,
        applyToSelectedDevice: Boolean
    ) -> Unit,
    onUpdateExistingGif: (
        id: Long,
        title: String,
        modelKeyword: String,
        formFactor: DeviceFormFactor
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var pickedUri by remember(editingAsset) { mutableStateOf<Uri?>(null) }
    var title by remember(editingAsset) { mutableStateOf(editingAsset?.title ?: "") }
    var modelKeyword by remember(editingAsset) {
        mutableStateOf(editingAsset?.modelKeyword ?: selectedDevice?.name ?: "")
    }
    var formFactor by remember(editingAsset) {
        mutableStateOf(editingAsset?.formFactor ?: selectedDevice?.formFactor ?: DeviceFormFactor.STEM_BUDS)
    }
    var applyImmediately by remember(editingAsset, selectedDevice) {
        mutableStateOf(editingAsset == null && selectedDevice != null)
    }

    // Zero-permission Storage Access Framework picker filtered strictly to GIFs
    val gifPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onClearError()
            pickedUri = uri
            if (title.isBlank()) {
                title = GifLibraryStorage.resolveDisplayName(context, uri)
            }
        }
    }

    val previewUriString = editingAsset?.fileUri ?: pickedUri?.toString()
    val canSubmit = if (editingAsset != null) {
        title.trim().isNotEmpty()
    } else {
        pickedUri != null && title.trim().isNotEmpty()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MatteCarbon,
        scrimColor = Color.Black.copy(alpha = 0.76f),
        shape = RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (editingAsset == null) "Upload Model GIF" else "Edit GIF Details",
                        style = MaterialTheme.typography.headlineSmall,
                        color = StudioWhite
                    )
                    Text(
                        text = if (editingAsset == null) {
                            "Add a looping .gif animation to your model library"
                        } else {
                            "Update animation title, model tag, and category"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close GIF sheet", tint = TechnicalSlate)
                }
            }

            // Live GIF Preview Stage / File Picker Target
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(172.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = 0.16f), OledObsidian)
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (previewUriString != null) accentColor.copy(alpha = 0.55f) else MachinedBorder,
                        shape = RoundedCornerShape(22.dp)
                    )
                    .then(
                        if (editingAsset == null) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = ripple(bounded = true, color = accentColor),
                                role = Role.Button,
                                onClick = { runCatching { gifPickerLauncher.launch(arrayOf("image/gif")) } }
                            )
                        } else {
                            Modifier
                        }
                    )
                    .testTag("gif_file_picker_stage"),
                contentAlignment = Alignment.Center
            ) {
                if (previewUriString != null) {
                    AnimatedGifImage(
                        uriString = previewUriString,
                        contentDescription = "Selected GIF preview",
                        animate = true,
                        centerCrop = false,
                        maxDecodeDim = 480,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    if (editingAsset == null) {
                        Text(
                            text = "Tap to change GIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioWhite,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(OledObsidian.copy(alpha = 0.80f))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.UploadFile,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "Select a .GIF File",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioWhite
                        )
                        Text(
                            text = "Up to 12 MB · Copied into private app storage so it stays even if deleted from your device",
                            style = MaterialTheme.typography.bodySmall,
                            color = TechnicalSlate,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LowBatteryEmber.copy(alpha = 0.14f))
                        .border(1.dp, LowBatteryEmber.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("gif_sheet_error_banner"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioWhite,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onClearError,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Dismiss error",
                            tint = TechnicalSlate,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Title input
            OutlinedTextField(
                value = title,
                onValueChange = {
                    if (!errorMessage.isNullOrBlank()) onClearError()
                    title = it.take(InputSanitizer.MAX_NAME_LENGTH)
                },
                label = { Text("Animation Name") },
                placeholder = { Text("e.g. AirPods Pro 360 Spin") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = MachinedBorder,
                    focusedContainerColor = MatteElevated,
                    unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                    focusedTextColor = StudioWhite,
                    unfocusedTextColor = StudioWhite,
                    focusedLabelColor = accentColor,
                    unfocusedLabelColor = TechnicalSlate,
                    focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    cursorColor = accentColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_title_input")
            )

            // Model keyword input
            OutlinedTextField(
                value = modelKeyword,
                onValueChange = {
                    if (!errorMessage.isNullOrBlank()) onClearError()
                    modelKeyword = it.take(InputSanitizer.MAX_MODEL_TAG_LENGTH)
                },
                label = { Text("Model Match Tag (Optional)") },
                placeholder = { Text("e.g. WH-1000XM5 or AirPods Pro") },
                supportingText = {
                    Text(
                        text = "Auto-applies when a matching Bluetooth model connects for the first time.",
                        color = TechnicalSlate
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = MachinedBorder,
                    focusedContainerColor = MatteElevated,
                    unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                    focusedTextColor = StudioWhite,
                    unfocusedTextColor = StudioWhite,
                    focusedLabelColor = accentColor,
                    unfocusedLabelColor = TechnicalSlate,
                    focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    cursorColor = accentColor
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gif_model_keyword_input")
            )

            // Category / Form factor selector
            Text(
                text = "MODEL CATEGORY",
                style = MaterialTheme.typography.labelSmall,
                color = TechnicalSlate
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceFormFactor.entries.forEach { factor ->
                    FilterChip(
                        selected = formFactor == factor,
                        onClick = { formFactor = factor },
                        label = { Text(factor.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.22f),
                            selectedLabelColor = accentColor,
                            containerColor = MatteElevated,
                            labelColor = StudioWhite
                        )
                    )
                }
            }

            // Apply immediately toggle for newly uploaded GIFs when a device is selected
            if (editingAsset == null && selectedDevice != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MatteElevated)
                        .border(1.dp, MachinedBorder, RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Apply to ${selectedDevice.name}",
                            style = MaterialTheme.typography.titleMedium,
                            color = StudioWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Use immediately on this device's popup card",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TechnicalSlate
                        )
                    }
                    Switch(
                        checked = applyImmediately,
                        onCheckedChange = { applyImmediately = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = accentColor.contrastOnAccent(),
                            checkedTrackColor = accentColor,
                            uncheckedThumbColor = TechnicalSlate,
                            uncheckedTrackColor = OledObsidian,
                            uncheckedBorderColor = MachinedBorder
                        )
                    )
                }
            }

            Button(
                onClick = {
                    if (editingAsset != null) {
                        onUpdateExistingGif(editingAsset.id, title, modelKeyword, formFactor)
                    } else {
                        val uri = pickedUri ?: return@Button
                        onSaveNewGif(uri, title, modelKeyword, formFactor, applyImmediately)
                    }
                },
                enabled = canSubmit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_gif_library_button"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = accentColor.contrastOnAccent(),
                    disabledContainerColor = MatteElevated,
                    disabledContentColor = TechnicalSlate
                )
            ) {
                Text(
                    text = if (editingAsset == null) "Save to GIF Library" else "Save Changes",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
