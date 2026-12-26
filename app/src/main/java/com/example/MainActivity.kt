package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.PopupTriggerReason
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightState
import com.example.ui.ActivePopupState
import com.example.ui.AppTab
import com.example.ui.AuraPodUiState
import com.example.ui.AuraPodViewModel
import com.example.ui.components.BlynkStartupOverlay
import com.example.ui.components.GifUploadEditSheet
import com.example.ui.components.ManualDeviceBuilderSheet
import com.example.ui.popup.FloatingConnectionPopupOverlay
import com.example.ui.popup.FloatingOverlayWindowManager
import com.example.ui.screens.AlertsScreen
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.theme.AuraPodTheme
import com.example.ui.theme.BlynkViolet
import com.example.ui.theme.DeepVioletWash
import com.example.ui.theme.MachinedBorder
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.MatteElevated
import com.example.ui.theme.Motion
import com.example.ui.theme.OledObsidian
import com.example.ui.theme.SpecularHighlight
import com.example.ui.theme.StudioWhite
import com.example.ui.theme.TechnicalSlate
import com.example.ui.theme.pressScale
import com.example.ui.theme.rememberReducedMotion

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_THEME_DEVICE_ID = "extra_open_theme_device_id"
        const val EXTRA_OPEN_LOW_BATTERY_DEVICE_ID = "extra_open_low_battery_device_id"
        const val EXTRA_OPEN_ALERTS_DEVICE_ID = "extra_open_alerts_device_id"
        const val EXTRA_SKIP_SPLASH = "extra_skip_splash"
    }

    private val viewModel: AuraPodViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Hand off directly from the OS splash to our crisp 550ms pulse without double-splashing.
            splashScreen.setOnExitAnimationListener { splashView -> splashView.remove() }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        val launchedFromDeepLink = isSkipSplashIntent(intent)
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val ambientLightState by viewModel.ambientLightState.collectAsStateWithLifecycle()
            val baseAccent = uiState.selectedDevice?.let { Color(it.accentColorArgb) } ?: BlynkViolet
            val baseGlow = uiState.selectedDevice?.glowIntensity ?: 0.8f
            val adaptedTheme = remember(
                baseAccent,
                baseGlow,
                ambientLightState,
                uiState.ambientLightAdaptationEnabled
            ) {
                AmbientLightAdapter.adaptVisuals(
                    baseAccent = baseAccent,
                    baseGlow = baseGlow,
                    ambientState = ambientLightState,
                    isAdaptationEnabled = uiState.ambientLightAdaptationEnabled
                )
            }

            AuraPodTheme(accentColor = adaptedTheme.accentColor) {
                AuraPodRootApp(
                    uiState = uiState,
                    ambientLightState = ambientLightState,
                    activeAccent = MaterialTheme.colorScheme.primary,
                    ambientGlow = adaptedTheme.glowIntensity,
                    skipInitialSplash = launchedFromDeepLink,
                    viewModel = viewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        BluetoothEventBus.isAppForeground = true
        FloatingOverlayWindowManager.dismiss()
        viewModel.refreshSystemStatus()
    }

    override fun onPause() {
        super.onPause()
        BluetoothEventBus.isAppForeground = false
    }

    private fun isSkipSplashIntent(intent: Intent?): Boolean = runCatching {
        val themeId = intent?.getLongExtra(EXTRA_OPEN_THEME_DEVICE_ID, -1L) ?: -1L
        val lowBattId = intent?.getLongExtra(EXTRA_OPEN_LOW_BATTERY_DEVICE_ID, -1L) ?: -1L
        val alertsId = intent?.getLongExtra(EXTRA_OPEN_ALERTS_DEVICE_ID, -1L) ?: -1L
        val skip = intent?.getBooleanExtra(EXTRA_SKIP_SPLASH, false) ?: false
        themeId > 0L || lowBattId > 0L || alertsId > 0L || skip
    }.getOrDefault(false)

    private fun handleIncomingIntent(intent: Intent?) {
        val themeDeviceId = runCatching {
            intent?.getLongExtra(EXTRA_OPEN_THEME_DEVICE_ID, -1L) ?: -1L
        }.getOrDefault(-1L)
        if (themeDeviceId > 0L) {
            viewModel.openThemeStudioFor(themeDeviceId)
            return
        }
        val alertsDeviceId = runCatching {
            intent?.getLongExtra(EXTRA_OPEN_ALERTS_DEVICE_ID, -1L) ?: -1L
        }.getOrDefault(-1L)
        if (alertsDeviceId > 0L) {
            viewModel.openAlertsFor(alertsDeviceId)
            return
        }
        val lowBatteryDeviceId = runCatching {
            intent?.getLongExtra(EXTRA_OPEN_LOW_BATTERY_DEVICE_ID, -1L) ?: -1L
        }.getOrDefault(-1L)
        if (lowBatteryDeviceId > 0L) {
            viewModel.openLowBatteryPopupFor(lowBatteryDeviceId)
        }
    }
}

private data class NavItemSpec(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
private fun AuraPodRootApp(
    uiState: AuraPodUiState,
    ambientLightState: AmbientLightState,
    activeAccent: Color,
    ambientGlow: Float,
    skipInitialSplash: Boolean,
    viewModel: AuraPodViewModel
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showStartupSplash by rememberSaveable { mutableStateOf(!skipInitialSplash) }

    LaunchedEffect(uiState.popupState) {
        if (uiState.popupState is ActivePopupState.Visible && showStartupSplash) {
            showStartupSplash = false
        }
    }

    val context = LocalContext.current
    val requiredPermissions = remember {
        buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshSystemStatus()
    }

    val requestPermissionsAction = {
        if (requiredPermissions.isNotEmpty()) {
            permissionLauncher.launch(requiredPermissions)
        } else {
            viewModel.syncPairedBluetoothDevices()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Alert preference is persisted regardless; notification fallback activates when granted.
    }

    val requestNotificationPermissionAction = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val requestOverlayPermissionAction = {
        runCatching {
            context.startActivity(FloatingOverlayWindowManager.createOverlaySettingsIntent(context))
        }
        Unit
    }

    LaunchedEffect(uiState.statusBannerMessage, uiState.statusBannerNonce, uiState.canUndoDelete) {
        val msg = uiState.statusBannerMessage ?: return@LaunchedEffect
        val isUndoable = uiState.canUndoDelete
        val result = snackbarHostState.showSnackbar(
            message = msg,
            actionLabel = if (isUndoable) "Undo" else null,
            withDismissAction = false,
            duration = if (isUndoable) SnackbarDuration.Long else SnackbarDuration.Short
        )
        if (result == SnackbarResult.ActionPerformed && isUndoable) {
            viewModel.undoDeleteDevice()
        } else {
            viewModel.clearBannerMessage(commitPendingDelete = true)
        }
    }

    BackHandler(enabled = uiState.popupState is ActivePopupState.Visible) {
        viewModel.dismissPopup()
    }
    BackHandler(enabled = uiState.popupState is ActivePopupState.Hidden && uiState.activeTab != AppTab.DEVICES) {
        viewModel.selectTab(AppTab.DEVICES)
    }

    val navItems = remember {
        listOf(
            NavItemSpec(AppTab.DEVICES, R.string.nav_devices, Icons.Filled.Headphones, Icons.Outlined.Headphones, "nav_devices"),
            NavItemSpec(AppTab.STUDIO, R.string.nav_studio, Icons.Filled.Palette, Icons.Outlined.Palette, "nav_studio"),
            NavItemSpec(AppTab.ALERTS, R.string.nav_alerts, Icons.Filled.NotificationsActive, Icons.Outlined.NotificationsActive, "nav_alerts")
        )
    }

    val reducedMotion = rememberReducedMotion()
    val smoothBackdropAccentState = animateColorAsState(
        targetValue = activeAccent,
        animationSpec = Motion.ambientSpring(),
        label = "backdrop_ambient_accent"
    )
    val smoothAmbientGlowState = animateFloatAsState(
        targetValue = ambientGlow.coerceIn(0.2f, 1f),
        animationSpec = Motion.ambientSpring(),
        label = "backdrop_ambient_glow"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OledObsidian)
            .drawBehind {
                val glow = smoothAmbientGlowState.value
                val backdropAccent = smoothBackdropAccentState.value
                // Quiet ambient tint at top edge synced to active device
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            backdropAccent.copy(alpha = 0.10f * glow),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, -size.height * 0.08f),
                        radius = size.width * 0.95f
                    ),
                    radius = size.width * 0.95f,
                    center = Offset(size.width * 0.5f, -size.height * 0.08f)
                )
            }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 720.dp

            if (isExpanded) {
                Scaffold(
                    containerColor = Color.Transparent,
                    snackbarHost = {
                        SnackbarHost(snackbarHostState) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MatteElevated,
                                contentColor = StudioWhite,
                                actionColor = activeAccent
                            )
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavigationRail(
                            containerColor = MatteCarbon.copy(alpha = 0.92f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(86.dp)
                        ) {
                            Spacer(Modifier.height(12.dp))
                            navItems.forEach { item ->
                                val selected = uiState.activeTab == item.tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { viewModel.selectTab(item.tab) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = activeAccent,
                                        selectedTextColor = activeAccent,
                                        indicatorColor = activeAccent.copy(alpha = 0.16f),
                                        unselectedIconColor = TechnicalSlate,
                                        unselectedTextColor = TechnicalSlate
                                    ),
                                    modifier = Modifier.testTag(item.testTag)
                                )
                            }
                        }

                        VerticalDivider(color = MachinedBorder, thickness = 1.dp)

                        Box(
                            modifier = Modifier
                                .weight(1.05f)
                                .fillMaxHeight()
                        ) {
                            val primaryTab = if (uiState.activeTab == AppTab.ALERTS) AppTab.ALERTS else AppTab.DEVICES
                            AuraPodTabContent(
                                tab = primaryTab,
                                uiState = uiState,
                                ambientLightState = ambientLightState,
                                onRequestPermissions = requestPermissionsAction,
                                onRequestOverlayPermission = requestOverlayPermissionAction,
                                onRequestNotificationPermission = requestNotificationPermissionAction,
                                viewModel = viewModel
                            )
                        }

                        VerticalDivider(color = MachinedBorder, thickness = 1.dp)

                        Box(
                            modifier = Modifier
                                .weight(0.95f)
                                .fillMaxHeight()
                        ) {
                            AuraPodTabContent(
                                tab = AppTab.STUDIO,
                                uiState = uiState,
                                ambientLightState = ambientLightState,
                                onRequestPermissions = requestPermissionsAction,
                                onRequestOverlayPermission = requestOverlayPermissionAction,
                                onRequestNotificationPermission = requestNotificationPermissionAction,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            } else {
                Scaffold(
                    containerColor = Color.Transparent,
                    bottomBar = {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            OledObsidian.copy(alpha = 0.92f),
                                            OledObsidian
                                        )
                                    )
                                )
                                .navigationBarsPadding()
                                .padding(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            FloatingOledPillDock(
                                items = navItems,
                                selectedTab = uiState.activeTab,
                                accentColor = activeAccent,
                                onSelectTab = { viewModel.selectTab(it) }
                            )
                        }
                    },
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = MatteElevated,
                                contentColor = StudioWhite,
                                actionColor = activeAccent,
                                shape = RoundedCornerShape(16.dp)
                            )
                        }
                    }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        AnimatedContent(
                            targetState = uiState.activeTab,
                            transitionSpec = {
                                if (reducedMotion) {
                                    EnterTransition.None togetherWith ExitTransition.None
                                } else {
                                    val forward = targetState.ordinal >= initialState.ordinal
                                    val enterShift: (Int) -> Int = { width -> if (forward) (width * 0.06f).toInt() else -(width * 0.06f).toInt() }
                                    val exitShift: (Int) -> Int = { width -> if (forward) -(width * 0.04f).toInt() else (width * 0.04f).toInt() }
                                    (fadeIn(Motion.standardTween(delayMillis = 35)) +
                                        slideInHorizontally(Motion.standardTween(delayMillis = 35), enterShift)) togetherWith
                                        (fadeOut(Motion.exitTween()) +
                                            slideOutHorizontally(Motion.exitTween(), exitShift))
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                            label = "tab_content_transition"
                        ) { tab ->
                            AuraPodTabContent(
                                tab = tab,
                                uiState = uiState,
                                ambientLightState = ambientLightState,
                                onRequestPermissions = requestPermissionsAction,
                                onRequestOverlayPermission = requestOverlayPermissionAction,
                                onRequestNotificationPermission = requestNotificationPermissionAction,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }

        if (uiState.showManualBuilder) {
            ManualDeviceBuilderSheet(
                editingDevice = uiState.editingDevice,
                bondedHardware = uiState.bondedHardware,
                gifLibrary = uiState.gifLibrary,
                onQuickImportGif = { sourceUri, modelHint, formFactor, onImported ->
                    viewModel.quickImportGifForBuilder(sourceUri, modelHint, formFactor, onImported)
                },
                onDismiss = { viewModel.closeManualBuilder() },
                onSave = { id, name, brand, tag, factor, dual, argb, glow, mac, photo ->
                    viewModel.saveManualDevice(
                        existingId = id,
                        name = name,
                        brand = brand,
                        modelTag = tag,
                        formFactor = factor,
                        supportsDualBuds = dual,
                        accentColorArgb = argb,
                        glowIntensity = glow,
                        macAddress = mac,
                        customPhotoUri = photo
                    )
                }
            )
        }

        if (uiState.showGifSheet) {
            GifUploadEditSheet(
                editingAsset = uiState.editingGifAsset,
                selectedDevice = uiState.selectedDevice,
                accentColor = activeAccent,
                errorMessage = uiState.gifSheetError,
                onClearError = { viewModel.clearGifSheetError() },
                onDismiss = { viewModel.closeGifUploadSheet() },
                onSaveNewGif = { sourceUri, title, modelKeyword, formFactor, applyNow ->
                    viewModel.uploadGifToLibrary(sourceUri, title, modelKeyword, formFactor, applyNow)
                },
                onUpdateExistingGif = { id, title, modelKeyword, formFactor ->
                    viewModel.updateGifMetadata(id, title, modelKeyword, formFactor)
                }
            )
        }

        val popup = uiState.popupState
        val popupDevice = uiState.activePopupDevice
        if (popup is ActivePopupState.Visible && popupDevice != null) {
            FloatingConnectionPopupOverlay(
                device = popupDevice,
                triggerReason = popup.reason,
                triggerNonce = popup.triggerNonce,
                ambientLightState = ambientLightState,
                ambientAdaptationEnabled = uiState.ambientLightAdaptationEnabled,
                onDismiss = { viewModel.dismissPopup() },
                onCustomizeTheme = { viewModel.openThemeStudioFor(it.id) },
                onOpenLowBatteryDetails = { viewModel.openAlertsFor(it.id) },
                onOpenBluetoothSettings = {
                    viewModel.dismissPopup()
                    runCatching {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    }
                },
                onReplayPairingFx = { viewModel.replayPairingCelebration() },
                onRefreshBattery = { viewModel.refreshLiveBattery(it) }
            )
        }

        if (showStartupSplash) {
            BlynkStartupOverlay(onFinished = { showStartupSplash = false })
        }
    }
}

@Composable
private fun AuraPodTabContent(
    tab: AppTab,
    uiState: AuraPodUiState,
    ambientLightState: AmbientLightState,
    onRequestPermissions: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    viewModel: AuraPodViewModel
) {
    when (tab) {
        AppTab.DEVICES -> DevicesScreen(
            uiState = uiState,
            ambientLightState = ambientLightState,
            onRequestPermissions = onRequestPermissions,
            onRequestOverlayPermission = onRequestOverlayPermission,
            onSyncBluetooth = { viewModel.syncPairedBluetoothDevices() },
            onImportHardware = { viewModel.importSelectedHardware(it) },
            onDismissImportPicker = { viewModel.dismissImportPicker() },
            onAddManual = { viewModel.openManualBuilder() },
            onSelectDevice = { viewModel.selectDevice(it) },
            onLaunchPopup = { viewModel.showPopupFor(it, PopupTriggerReason.CONNECTED) },
            onLaunchPairingFx = { viewModel.showPopupFor(it, PopupTriggerReason.PAIRING) },
            onEditDevice = { viewModel.openManualBuilder(it) },
            onRefreshBattery = { viewModel.refreshLiveBattery(it) },
            onDeleteDevice = { viewModel.deleteDevice(it) }
        )

        AppTab.STUDIO -> ThemeStudioScreen(
            devices = uiState.devices,
            selectedDevice = uiState.selectedDevice,
            gifLibrary = uiState.gifLibrary,
            ambientLightState = ambientLightState,
            ambientAdaptationEnabled = uiState.ambientLightAdaptationEnabled,
            onToggleAmbientLight = { viewModel.toggleAmbientLightAdaptation(it) },
            onSelectDevice = { viewModel.selectDevice(it) },
            onUpdateTheme = { id, argb, glow, look ->
                viewModel.updateDeviceTheme(id, argb, glow, look)
            },
            onOpenGifUpload = { viewModel.openGifUploadSheet() },
            onApplyGifToSelected = { viewModel.applyGifToSelectedDevice(it) },
            onResetDeviceMedia = { viewModel.resetDeviceCustomMedia(it) },
            onEditGif = { viewModel.openGifUploadSheet(it) },
            onDeleteGif = { viewModel.deleteGifFromLibrary(it) },
            onLaunchPopup = { viewModel.showPopupFor(it, PopupTriggerReason.CONNECTED) },
            onLaunchPairingFx = { viewModel.showPopupFor(it, PopupTriggerReason.PAIRING) },
            onAddManual = { viewModel.openManualBuilder() }
        )

        AppTab.ALERTS -> AlertsScreen(
            devices = uiState.devices,
            hasOverlayPermission = uiState.hasOverlayPermission,
            wakeScreenOnConnect = uiState.wakeScreenOnConnectEnabled,
            autoPopupSpecificDevicesOnly = uiState.autoPopupSpecificDevicesOnly,
            onToggleWakeScreen = { viewModel.toggleWakeScreenOnConnect(it) },
            onToggleSpecificDevicesOnly = { viewModel.toggleAutoPopupSpecificDevicesOnly(it) },
            onToggleDeviceAutoPopup = { id, en -> viewModel.updateDeviceAutoPopup(id, en) },
            onRequestOverlayPermission = onRequestOverlayPermission,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onTestHomeOverlay = { viewModel.previewPopupOnHomeScreen(it) },
            onUpdateAlertSettings = { id, en, th -> viewModel.updateAlertSettings(id, en, th) },
            onPreviewLowBatteryPopup = { viewModel.previewLowBatteryPopup(it) },
            onRefreshWidget = { viewModel.refreshWidgetNow() },
            onPinWidgetResult = { succeeded -> viewModel.notifyPinWidgetResult(succeeded) }
        )
    }
}

@Composable
private fun FloatingOledPillDock(
    items: List<NavItemSpec>,
    selectedTab: AppTab,
    accentColor: Color,
    onSelectTab: (AppTab) -> Unit,
    modifier: Modifier = Modifier
) {
    val reducedMotion = rememberReducedMotion()
    val selectedIndex = items.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
    val animatedIndexState = animateFloatAsState(
        targetValue = selectedIndex.toFloat(),
        animationSpec = if (reducedMotion) Motion.fastTween() else Motion.expressiveSpring(),
        label = "dock_sliding_pill_index"
    )
    val smoothAccentState = animateColorAsState(
        targetValue = accentColor,
        animationSpec = Motion.ambientSpring(),
        label = "dock_sliding_pill_accent"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(999.dp))
            .background(MatteCarbon.copy(alpha = 0.96f))
            .border(1.dp, MachinedBorder.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
            .padding(4.dp)
            .drawBehind {
                val count = items.size.coerceAtLeast(1)
                val gapPx = 4.dp.toPx()
                val slotWidth = (size.width - gapPx * (count - 1)) / count
                val indicatorX = animatedIndexState.value * (slotWidth + gapPx)
                val cr = CornerRadius(size.height / 2f, size.height / 2f)
                val pillColor = smoothAccentState.value
                drawRoundRect(
                    color = pillColor.copy(alpha = 0.20f),
                    topLeft = Offset(indicatorX, 0f),
                    size = Size(slotWidth, size.height),
                    cornerRadius = cr
                )
                val strokePx = 1.dp.toPx()
                drawRoundRect(
                    color = pillColor.copy(alpha = 0.34f),
                    topLeft = Offset(indicatorX + strokePx / 2f, strokePx / 2f),
                    size = Size((slotWidth - strokePx).coerceAtLeast(0f), (size.height - strokePx).coerceAtLeast(0f)),
                    cornerRadius = cr,
                    style = Stroke(width = strokePx)
                )
            },
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEach { item ->
            val isSelected = item.tab == selectedTab
            val interactionSource = remember { MutableInteractionSource() }
            val iconTint by animateColorAsState(
                targetValue = if (isSelected) StudioWhite else TechnicalSlate,
                animationSpec = Motion.standardTween(),
                label = "dock_icon_tint"
            )
            val textTint by animateColorAsState(
                targetValue = if (isSelected) StudioWhite else TechnicalSlate,
                animationSpec = Motion.standardTween(),
                label = "dock_text_tint"
            )
            val iconScaleState = animateFloatAsState(
                targetValue = if (isSelected && !reducedMotion) 1.08f else 1f,
                animationSpec = Motion.expressiveSpring(),
                label = "dock_icon_scale"
            )

            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .pressScale(interactionSource, pressedScale = 0.94f)
                    .clip(RoundedCornerShape(999.dp))
                    .semantics { selected = isSelected }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = ripple(bounded = true, color = accentColor),
                        role = Role.Tab,
                        onClick = { onSelectTab(item.tab) }
                    )
                    .testTag(item.testTag),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier
                        .size(19.dp)
                        .graphicsLayer {
                            scaleX = iconScaleState.value
                            scaleY = iconScaleState.value
                        }
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(item.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textTint,
                    maxLines = 1
                )
            }
        }
    }
}
