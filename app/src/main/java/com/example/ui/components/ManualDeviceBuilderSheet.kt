package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.PhotoLibrary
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.bluetooth.DiscoveredAudioHardware
import com.example.data.catalog.BrandIdentifierCatalog
import com.example.data.model.DeviceAccentPresets
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.security.InputSanitizer
import com.example.sensor.contrastOnAccent
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualDeviceBuilderSheet(
    editingDevice: DeviceProfile?,
    bondedHardware: List<DiscoveredAudioHardware>,
    gifLibrary: List<GifAnimationAsset>,
    onQuickImportGif: (sourceUri: Uri, modelHint: String, formFactor: DeviceFormFactor, onImported: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        existingId: Long,
        name: String,
        brand: String,
        modelTag: String,
        formFactor: DeviceFormFactor,
        supportsDualBuds: Boolean,
        accentColorArgb: Long,
        glowIntensity: Float,
        macAddress: String?,
        customPhotoUri: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var name by remember(editingDevice) { mutableStateOf(editingDevice?.name ?: "") }
    var brand by remember(editingDevice) { mutableStateOf(editingDevice?.brand ?: "") }
    var modelTag by remember(editingDevice) { mutableStateOf(editingDevice?.modelTag ?: "") }
    var formFactor by remember(editingDevice) {
        mutableStateOf(editingDevice?.formFactor ?: DeviceFormFactor.STEM_BUDS)
    }
    var supportsDualBuds by remember(editingDevice) {
        mutableStateOf(editingDevice?.supportsDualBuds ?: false)
    }
    var accentArgb by remember(editingDevice) {
        mutableLongStateOf(editingDevice?.accentColorArgb ?: DeviceAccentPresets.all.first().accentArgb)
    }
    var glowIntensity by remember(editingDevice) {
        mutableFloatStateOf(editingDevice?.glowIntensity ?: 0.8f)
    }
    var macAddress by remember(editingDevice) { mutableStateOf(editingDevice?.macAddress ?: "") }
    var customPhotoUri by remember(editingDevice) { mutableStateOf(editingDevice?.customPhotoUri) }

    val liveBrandMatch by remember(name, macAddress) {
        derivedStateOf {
            if (name.trim().length >= 2) {
                BrandIdentifierCatalog.identify(name, macAddress.ifBlank { null })
            } else {
                null
            }
        }
    }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val safeUri = InputSanitizer.sanitizePhotoUri(uri?.toString(), context.filesDir)
        if (uri != null && safeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            customPhotoUri = safeUri
        }
    }

    // Zero-permission SAF picker for animated GIFs (auto-adds to the GIF Library)
    val gifPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onQuickImportGif(uri, name.trim(), formFactor) { importedFileUri ->
                customPhotoUri = importedFileUri
            }
        }
    }

    val activeAccent by animateColorAsState(
        targetValue = Color(accentArgb),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "builder_active_accent"
    )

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
                        text = if (editingDevice == null) "Add Headphones" else "Edit Device Profile",
                        style = MaterialTheme.typography.headlineSmall,
                        color = StudioWhite
                    )
                    Text(
                        text = "Auto-identifies 40+ audio brands as you type",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Close builder", tint = TechnicalSlate)
                }
            }

            // Live Preview Stage
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(156.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                activeAccent.copy(alpha = 0.16f),
                                OledObsidian
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                activeAccent.copy(alpha = 0.55f),
                                MachinedBorder
                            )
                        ),
                        shape = RoundedCornerShape(24.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                HardwareMockupDisplay(
                    formFactor = formFactor,
                    accentColor = activeAccent,
                    glowIntensity = glowIntensity,
                    customPhotoUri = customPhotoUri,
                    animateLevitation = true,
                    modifier = Modifier.size(138.dp)
                )
            }

            // Device Name Input
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(InputSanitizer.MAX_NAME_LENGTH) },
                label = { Text("Headphone / Earbud Name") },
                placeholder = { Text("e.g. Sony WH-1000XM5 or Nothing Ear") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_device_name_input"),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = activeAccent,
                    unfocusedBorderColor = MachinedBorder,
                    focusedContainerColor = MatteElevated,
                    unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                    focusedTextColor = StudioWhite,
                    unfocusedTextColor = StudioWhite,
                    focusedLabelColor = activeAccent,
                    unfocusedLabelColor = TechnicalSlate,
                    focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                    cursorColor = activeAccent
                )
            )

            // Instant Brand Auto-Identification Chip
            liveBrandMatch?.takeIf { it.isExactCatalogMatch }?.let { match ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(activeAccent.copy(alpha = 0.13f))
                        .border(1.dp, activeAccent.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .clickable {
                            brand = match.brand
                            modelTag = match.modelTag
                            formFactor = match.formFactor
                            supportsDualBuds = match.supportsDualBuds
                            accentArgb = match.suggestedAccentArgb
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("apply_brand_match_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = activeAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Column {
                            Text(
                                text = "Brand Identified: ${match.brand}",
                                style = MaterialTheme.typography.titleMedium,
                                color = StudioWhite
                            )
                            Text(
                                text = "${match.formFactor.displayName} • Tap to apply mockup & glow",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TechnicalSlate
                            )
                        }
                    }
                    Text(
                        text = "APPLY",
                        style = MaterialTheme.typography.labelMedium,
                        color = activeAccent
                    )
                }
            }

            // Brand & Model Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = brand,
                    onValueChange = { brand = it.take(InputSanitizer.MAX_BRAND_LENGTH) },
                    label = { Text("Brand") },
                    placeholder = { Text("Auto / Custom") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("manual_brand_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = activeAccent,
                        unfocusedBorderColor = MachinedBorder,
                        focusedContainerColor = MatteElevated,
                        unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                        focusedTextColor = StudioWhite,
                        unfocusedTextColor = StudioWhite,
                        focusedLabelColor = activeAccent,
                        unfocusedLabelColor = TechnicalSlate,
                        focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                        unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                        cursorColor = activeAccent
                    )
                )
                OutlinedTextField(
                    value = modelTag,
                    onValueChange = { modelTag = it.take(InputSanitizer.MAX_MODEL_TAG_LENGTH) },
                    label = { Text("Series / Tag") },
                    placeholder = { Text("ANC / Pro") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = activeAccent,
                        unfocusedBorderColor = MachinedBorder,
                        focusedContainerColor = MatteElevated,
                        unfocusedContainerColor = MatteElevated.copy(alpha = 0.72f),
                        focusedTextColor = StudioWhite,
                        unfocusedTextColor = StudioWhite,
                        focusedLabelColor = activeAccent,
                        unfocusedLabelColor = TechnicalSlate,
                        focusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                        unfocusedPlaceholderColor = TechnicalSlate.copy(alpha = 0.7f),
                        cursorColor = activeAccent
                    )
                )
            }

            // Form Factor Mockup Picker
            Text(
                text = "HARDWARE MOCKUP STYLE",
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
                    val selected = formFactor == factor
                    FilterChip(
                        selected = selected,
                        onClick = {
                            formFactor = factor
                            supportsDualBuds = factor.supportsDualBudsByDefault
                        },
                        label = { Text(factor.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = activeAccent.copy(alpha = 0.2f),
                            selectedLabelColor = activeAccent,
                            containerColor = MatteElevated,
                            labelColor = StudioWhite
                        )
                    )
                }
            }

            // Optional Custom Photo or Animated GIF via zero-permission pickers
            Text(
                text = "CUSTOM PHOTO OR MODEL GIF",
                style = MaterialTheme.typography.labelSmall,
                color = TechnicalSlate
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("builder_pick_photo_button"),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.45f))
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoLibrary,
                        contentDescription = null,
                        tint = activeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Photo",
                        color = StudioWhite
                    )
                }
                OutlinedButton(
                    onClick = { runCatching { gifPickerLauncher.launch(arrayOf("image/gif")) } },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("builder_upload_gif_button"),
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.65f))
                ) {
                    Icon(
                        imageVector = Icons.Default.GifBox,
                        contentDescription = null,
                        tint = activeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Upload GIF",
                        color = StudioWhite
                    )
                }
                if (customPhotoUri != null) {
                    OutlinedButton(
                        onClick = { customPhotoUri = null },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MachinedBorder)
                    ) {
                        Text("3D", color = TechnicalSlate)
                    }
                }
            }

            // Quick inline picker for saved model GIFs in the library (lazy + 160px downsampled)
            if (gifLibrary.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(
                        items = gifLibrary,
                        key = { it.id }
                    ) { asset ->
                        val selectedGif = customPhotoUri == asset.fileUri
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(MatteElevated)
                                .border(
                                    width = if (selectedGif) 1.5.dp else 1.dp,
                                    color = if (selectedGif) activeAccent else MachinedBorder,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    customPhotoUri = if (selectedGif) null else asset.fileUri
                                }
                                .padding(6.dp)
                                .testTag("builder_gif_pick_${asset.id}")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(66.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(OledObsidian)
                            ) {
                                AnimatedGifImage(
                                    uriString = asset.fileUri,
                                    contentDescription = asset.title,
                                    animate = true,
                                    centerCrop = true,
                                    maxDecodeDim = 160,
                                    modifier = Modifier.size(66.dp)
                                )
                            }
                            Text(
                                text = asset.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selectedGif) activeAccent else StudioWhite,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Link to Real Paired Bluetooth Hardware if available
            if (bondedHardware.isNotEmpty()) {
                Text(
                    text = "BIND TO PAIRED BLUETOOTH HARDWARE",
                    style = MaterialTheme.typography.labelSmall,
                    color = TechnicalSlate
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    bondedHardware.forEach { hw ->
                        val selected = macAddress.equals(hw.macAddress, ignoreCase = true)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                macAddress = if (selected) "" else hw.macAddress
                                if (name.isBlank()) name = hw.name
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Bluetooth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(hw.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = activeAccent.copy(alpha = 0.22f),
                                selectedLabelColor = activeAccent
                            )
                        )
                    }
                }
            }

            // Dual Earbuds Toggle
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
                        text = "Left / Right Earbuds Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioWhite
                    )
                    Text(
                        text = "Display Left & Right earbud battery meters",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }
                Switch(
                    checked = supportsDualBuds,
                    onCheckedChange = { supportsDualBuds = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = activeAccent.contrastOnAccent(),
                        checkedTrackColor = activeAccent,
                        uncheckedThumbColor = TechnicalSlate,
                        uncheckedTrackColor = OledObsidian,
                        uncheckedBorderColor = MachinedBorder
                    )
                )
            }

            // Automatic Live Battery Detection Indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(activeAccent.copy(alpha = 0.10f))
                    .border(1.dp, activeAccent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.BluetoothConnected,
                    contentDescription = null,
                    tint = activeAccent,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Automatic Live Battery Sync",
                        style = MaterialTheme.typography.titleMedium,
                        color = StudioWhite
                    )
                    Text(
                        text = "Battery percentage auto-detects live from Bluetooth telemetry when your headset connects.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TechnicalSlate
                    )
                }
            }

            // Glowing Accent Swatches
            Text(
                text = "DEVICE GLOW ACCENT THEME",
                style = MaterialTheme.typography.labelSmall,
                color = TechnicalSlate
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DeviceAccentPresets.all.forEach { preset ->
                    val swatchColor = Color(preset.accentArgb)
                    val selected = accentArgb == preset.accentArgb
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(swatchColor)
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) StudioWhite else MachinedBorder,
                                shape = CircleShape
                            )
                            .semantics {
                                contentDescription = "${preset.name} accent color"
                                this.selected = selected
                            }
                            .clickable(role = Role.RadioButton) { accentArgb = preset.accentArgb },
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = null,
                                tint = swatchColor.contrastOnAccent(),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = {
                    onSave(
                        editingDevice?.id ?: 0L,
                        name,
                        brand,
                        modelTag,
                        formFactor,
                        supportsDualBuds,
                        accentArgb,
                        glowIntensity,
                        macAddress.ifBlank { null },
                        customPhotoUri
                    )
                },
                enabled = name.trim().isNotEmpty(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_manual_device_button"),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = activeAccent,
                    contentColor = activeAccent.contrastOnAccent(),
                    disabledContainerColor = MatteElevated,
                    disabledContentColor = TechnicalSlate
                )
            ) {
                Text(
                    text = if (editingDevice == null) "Save & Launch Pairing Card" else "Update Device Profile",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
