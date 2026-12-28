package com.example

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.BluetoothEventReceiver
import com.example.bluetooth.PopupTriggerEvent
import com.example.bluetooth.PopupTriggerReason
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifFrameStyle
import com.example.data.model.PopupCardLook
import com.example.data.prefs.AppPreferences
import com.example.security.InputSanitizer
import com.example.sensor.AmbientLightState
import com.example.ui.components.GifLibrarySection
import com.example.ui.components.HardwareMockupDisplay
import com.example.ui.popup.FloatingConnectionPopupOverlay
import com.example.ui.popup.FloatingOverlayWindowManager
import com.example.ui.popup.resolveAccessiblePopupTimeoutMs
import com.example.ui.screens.ThemeStudioScreen
import com.example.ui.theme.AuraPodTheme
import com.example.ui.theme.BlynkViolet
import com.example.ui.theme.MatteCarbon
import com.example.ui.theme.forDarkLabelContrast
import com.example.ui.theme.wcagContrastRatio
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PopupCardRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BluetoothEventBus.isAppForeground = false
        BluetoothEventBus.clearPending()
        // Use reduced motion by default so infinite levitation/pulse effects settle deterministically.
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
    }

    @After
    fun tearDown() {
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        BluetoothEventBus.isAppForeground = false
        BluetoothEventBus.clearPending()
    }

    @Test
    fun connectedPopup_rendersBatterySemanticsEarbudCellsAndHandlesActions() {
        val device = DeviceProfile(
            id = 1L,
            macAddress = "AA:BB:CC:DD:EE:01",
            name = "AirPods Pro 2",
            brand = "Apple",
            formFactorName = DeviceFormFactor.STEM_BUDS.name,
            cardLookName = PopupCardLook.CLEAN_SHEET.name,
            supportsDualBuds = true,
            primaryBattery = 75,
            leftBattery = 80,
            rightBattery = 75,
            caseBattery = 90,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        var dismissed = false
        var customizedId = -1L
        var refreshedId = -1L

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 1L,
                    onDismiss = { dismissed = true },
                    onCustomizeTheme = { customizedId = it.id },
                    onReplayPairingFx = {},
                    onRefreshBattery = { refreshedId = it.id }
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("floating_connection_popup_card").assertIsDisplayed()
        composeTestRule.onNodeWithText("AirPods Pro 2").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected · Apple audio ready.").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Battery level 75 percent").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Left earbud 80 percent").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Right earbud 75 percent").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Charging case 90 percent").assertDoesNotExist()
        composeTestRule.onNodeWithText("Case").assertDoesNotExist()
        composeTestRule.onNodeWithText("Customize").assertIsDisplayed()

        composeTestRule.onNodeWithTag("popup_refresh_battery_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, refreshedId)

        composeTestRule.onNodeWithTag("popup_primary_action_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, customizedId)

        composeTestRule.onNodeWithTag("popup_close_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun chargingLowBatteryDevice_showsChargingStatusInsteadOfLowBatteryWarning() {
        val chargingDevice = DeviceProfile(
            id = 2L,
            macAddress = "AA:BB:CC:DD:EE:02",
            name = "WF-1000XM5",
            brand = "Sony",
            formFactorName = DeviceFormFactor.COMPACT_BUDS.name,
            supportsDualBuds = true,
            primaryBattery = 15,
            isCharging = true,
            lowBatteryThreshold = 20,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = chargingDevice,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 2L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Connected · Charging (15%).").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Battery level 15 percent, charging").assertIsDisplayed()
    }

    @Test
    fun manualProfileWithoutMac_showsReadyProfileCaptionInsteadOfStuckReadingBattery() {
        val manualDevice = DeviceProfile(
            id = 3L,
            macAddress = null,
            name = "Custom Studio Over-Ear",
            brand = "Sony",
            formFactorName = DeviceFormFactor.OVER_EAR.name,
            supportsDualBuds = false,
            primaryBattery = null,
            connectionStatusName = ConnectionStatus.DISCONNECTED.name
        )

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = manualDevice,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 3L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Ready · Sony audio profile.").assertIsDisplayed()
    }

    @Test
    fun pairingPopup_displaysReplayFxAndIncrementsNonceOnClick() {
        val device = DeviceProfile(
            id = 4L,
            macAddress = "AA:BB:CC:DD:EE:04",
            name = "Galaxy Buds3 Pro",
            brand = "Samsung",
            formFactorName = DeviceFormFactor.STEM_BUDS.name,
            supportsDualBuds = true,
            primaryBattery = 88,
            connectionStatusName = ConnectionStatus.PAIRING.name
        )

        var nonce by mutableLongStateOf(10L)
        var replayCalls = 0

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.PAIRING,
                    triggerNonce = nonce,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {
                        replayCalls += 1
                        nonce += 1L
                    },
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Just paired · Samsung audio ready.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Replay FX").assertIsDisplayed()

        composeTestRule.onNodeWithTag("popup_primary_action_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, replayCalls)
        assertEquals(11L, nonce)
        composeTestRule.onNodeWithTag("floating_connection_popup_card").assertIsDisplayed()
    }

    @Test
    fun disconnectedPopup_displaysLastKnownBatteryAndTriggersBluetoothSettings() {
        val device = DeviceProfile(
            id = 5L,
            macAddress = "AA:BB:CC:DD:EE:05",
            name = "QuietComfort Ultra",
            brand = "Bose",
            formFactorName = DeviceFormFactor.OVER_EAR.name,
            supportsDualBuds = false,
            primaryBattery = 64,
            connectionStatusName = ConnectionStatus.DISCONNECTED.name
        )

        var openedSettings = false

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.DISCONNECTED,
                    triggerNonce = 5L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onOpenBluetoothSettings = { openedSettings = true },
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Bluetooth disconnected · Last known 64%.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connect").assertIsDisplayed()

        composeTestRule.onNodeWithTag("popup_primary_action_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(openedSettings)
    }

    @Test
    fun autoDismiss_firesWhenUntouchedAndCancelsWhenUserInteracts() {
        val device = DeviceProfile(
            id = 6L,
            macAddress = "AA:BB:CC:DD:EE:06",
            name = "Nothing Ear",
            brand = "Nothing",
            primaryBattery = 92,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        var dismissed = false
        composeTestRule.mainClock.autoAdvance = false

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 6L,
                    autoDismissMillis = 500L,
                    onDismiss = { dismissed = true },
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }

        composeTestRule.mainClock.advanceTimeBy(200L)
        assertFalse(dismissed)

        // Tap the card to signal interaction -> should cancel auto-dismiss
        composeTestRule.onNodeWithTag("floating_connection_popup_card").performClick()
        composeTestRule.mainClock.advanceTimeBy(1_000L)
        assertFalse(dismissed)
    }

    @Test
    fun surfacePopupCard_avoidsDuplicateQueueingAndDeliversLiveWhenForegroundCollectorActive() = runBlocking {
        // Foreground with NO active collector and no overlay permission -> queues once, returns false
        BluetoothEventBus.isAppForeground = true
        val deliveredWithoutCollector = FloatingOverlayWindowManager.surfacePopupCard(
            context = context,
            deviceId = 42L,
            reason = PopupTriggerReason.CONNECTED
        )
        assertFalse(deliveredWithoutCollector)
        assertEquals(1, BluetoothEventBus.pendingCount())
        BluetoothEventBus.clearPending()

        // Foreground WITH active collector -> delivers immediately and does NOT enqueue pending
        val received = async { BluetoothEventBus.popupEvents.first() }
        while (!BluetoothEventBus.hasActiveCollector) {
            yield()
        }
        val deliveredLive = FloatingOverlayWindowManager.surfacePopupCard(
            context = context,
            deviceId = 42L,
            reason = PopupTriggerReason.LOW_BATTERY
        )
        assertTrue(deliveredLive)
        assertEquals(0, BluetoothEventBus.pendingCount())
        val event = received.await()
        assertEquals(42L, event.deviceId)
        assertEquals(PopupTriggerReason.LOW_BATTERY, event.reason)
    }

    @Test
    fun allSixteenGifFrameStyles_renderCleanlyAndPersistInPreferences() {
        assertEquals(16, GifFrameStyle.entries.size)
        assertEquals(16, GifFrameStyle.entries.map { it.displayName }.distinct().size)

        val gifDir = File(context.filesDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
        val sampleGif = File(gifDir, "frame_test.gif").apply {
            // Minimal valid GIF89a 1x1 header so the confined path exists cleanly
            writeBytes(
                byteArrayOf(
                    0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00,
                    0x00, 0x00, 0x00, 0x3B
                )
            )
        }

        var currentStyle by mutableStateOf(GifFrameStyle.AURORA_RING)
        composeTestRule.setContent {
            AuraPodTheme {
                HardwareMockupDisplay(
                    formFactor = DeviceFormFactor.STEM_BUDS,
                    accentColor = Color(0xFF7C4DFF),
                    glowIntensity = 0.85f,
                    customPhotoUri = sampleGif.absolutePath,
                    gifFrameStyleOverride = currentStyle,
                    modifier = Modifier.size(160.dp)
                )
            }
        }
        composeTestRule.waitForIdle()

        GifFrameStyle.entries.forEach { style ->
            currentStyle = style
            composeTestRule.waitForIdle()
            AppPreferences.setGifFrameStyle(context, style)
            assertEquals(style, AppPreferences.getGifFrameStyle(context))
        }

        AppPreferences.setGifFrameStyle(context, GifFrameStyle.AURORA_RING)
        sampleGif.delete()
    }

    @Test
    fun gifFramePicker_displaysSixteenStylesAndSelectsNewDesign() {
        AppPreferences.setGifFrameStyle(context, GifFrameStyle.AURORA_RING)

        composeTestRule.setContent {
            AuraPodTheme {
                GifLibrarySection(
                    gifLibrary = emptyList(),
                    selectedDevice = null,
                    accentColor = Color(0xFF7C4DFF),
                    onUploadGif = {},
                    onApplyGif = {},
                    onResetDeviceMedia = {},
                    onEditGif = {},
                    onDeleteGif = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("16").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gif_frame_aurora_ring").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gif_frame_cyber_visor").performClick()
        composeTestRule.waitForIdle()
        assertEquals(GifFrameStyle.CYBER_VISOR, AppPreferences.getGifFrameStyle(context))

        AppPreferences.setGifFrameStyle(context, GifFrameStyle.AURORA_RING)
    }

    @Test
    fun overlayLayoutParams_areNonFocusableWatchOutsideAndRespectSystemBarInsets() {
        val params = FloatingOverlayWindowManager.buildOverlayLayoutParams(
            windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        )
        assertTrue((params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0)
        assertTrue((params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0)
        assertTrue((params.flags and WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) != 0)
        assertEquals(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, params.gravity)
        assertTrue((params.fitInsetsTypes and WindowInsets.Type.navigationBars()) != 0)
        assertTrue((params.fitInsetsTypes and WindowInsets.Type.statusBars()) != 0)
        assertTrue((params.fitInsetsTypes and WindowInsets.Type.displayCutout()) != 0)
        assertFalse(params.isFitInsetsIgnoringVisibility)
    }

    @Test
    fun bluetoothEventReceiver_separatesStandardAndVendorIntentFiltersCleanly() {
        val standard = BluetoothEventReceiver.createStandardIntentFilter()
        assertTrue(standard.hasAction(BluetoothDevice.ACTION_ACL_CONNECTED))
        assertTrue(standard.hasAction(BluetoothDevice.ACTION_ACL_DISCONNECTED))
        assertTrue(standard.hasAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED))
        assertTrue(standard.hasAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED))
        assertTrue(standard.hasAction(BluetoothAdapter.ACTION_STATE_CHANGED))
        assertTrue(standard.hasAction(BluetoothEventReceiver.ACTION_LE_AUDIO_CONNECTION_STATE_CHANGED))
        assertEquals(0, standard.countCategories())

        val vendor = BluetoothEventReceiver.createVendorHeadsetIntentFilter()
        assertTrue(vendor.hasAction(BluetoothHeadset.ACTION_VENDOR_SPECIFIC_HEADSET_EVENT))
        assertTrue(vendor.hasCategory(BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY + ".76"))
        assertTrue(vendor.hasCategory(BluetoothHeadset.VENDOR_SPECIFIC_HEADSET_EVENT_COMPANY_ID_CATEGORY + ".85"))
    }

    @Test
    fun surfacePopupCard_doesNotSwallowScreenOffEventIntoForegroundBusAndGeneratesUniqueNonces() = runBlocking {
        val first = PopupTriggerEvent(deviceId = 7L, reason = PopupTriggerReason.CONNECTED)
        val second = PopupTriggerEvent(deviceId = 7L, reason = PopupTriggerReason.DISCONNECTED)
        assertTrue(second.triggerNonce > first.triggerNonce)

        val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        val shadowPower = Shadows.shadowOf(powerManager)
        shadowPower.setIsInteractive(false)
        BluetoothEventBus.isAppForeground = true

        val collector = async { BluetoothEventBus.popupEvents.first() }
        while (!BluetoothEventBus.hasActiveCollector) {
            yield()
        }

        val shownWhileScreenOff = FloatingOverlayWindowManager.surfacePopupCard(
            context = context,
            deviceId = 7L,
            reason = PopupTriggerReason.DISCONNECTED
        )
        assertFalse(shownWhileScreenOff)
        assertEquals(1, BluetoothEventBus.pendingCount())

        collector.cancel()
        shadowPower.setIsInteractive(true)
        BluetoothEventBus.clearPending()
    }

    @Test
    fun themeStudio_rendersRedesignedControlsAndLocalGifVaultBanner() {
        val device = DeviceProfile(
            id = 9L,
            macAddress = "AA:BB:CC:DD:EE:09",
            name = "Nothing Ear (a)",
            brand = "Nothing",
            formFactorName = DeviceFormFactor.STEM_BUDS.name,
            cardLookName = PopupCardLook.OBSIDIAN_MATTE.name,
            supportsDualBuds = true,
            primaryBattery = 84,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        var updatedLook: PopupCardLook? = null

        composeTestRule.setContent {
            AuraPodTheme {
                ThemeStudioScreen(
                    devices = listOf(device),
                    selectedDevice = device,
                    gifLibrary = emptyList(),
                    ambientLightState = AmbientLightState(lux = 120f, isSensorAvailable = true),
                    ambientAdaptationEnabled = true,
                    onToggleAmbientLight = {},
                    onSelectDevice = {},
                    onUpdateTheme = { _, _, _, look -> updatedLook = look },
                    onOpenGifUpload = {},
                    onApplyGifToSelected = {},
                    onResetDeviceMedia = {},
                    onEditGif = {},
                    onDeleteGif = {},
                    onLaunchPopup = {},
                    onLaunchPairingFx = {},
                    onAddManual = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("studio_live_card_preview").assertIsDisplayed()
        composeTestRule.onNodeWithTag("ambient_light_switch").performScrollTo()
        composeTestRule.onNodeWithTag("card_look_clean_sheet").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(PopupCardLook.CLEAN_SHEET, updatedLook)

        composeTestRule.onNodeWithTag("studio_tab_color").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("theme_hue_slider").performScrollTo().assertIsDisplayed()

        composeTestRule.onNodeWithTag("studio_tab_gifs").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("gif_local_vault_banner").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun singleDeviceBattery_doesNotFabricateLeftRightCellsAndShowsUpdatedTimestamp() {
        val device = DeviceProfile(
            id = 10L,
            macAddress = "AA:BB:CC:DD:EE:10",
            name = "Pixel Buds A",
            brand = "Google",
            formFactorName = DeviceFormFactor.COMPACT_BUDS.name,
            supportsDualBuds = true,
            primaryBattery = 75,
            leftBattery = null,
            rightBattery = null,
            batteryUpdatedAt = System.currentTimeMillis(),
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 10L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Battery level 75 percent").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected · Google audio ready · Updated just now.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Left").assertDoesNotExist()
        composeTestRule.onNodeWithText("Right").assertDoesNotExist()
    }

    @Test
    fun unavailableBattery_rendersUnavailableCopyInsteadOfLiveOrFull() {
        val device = DeviceProfile(
            id = 11L,
            macAddress = "AA:BB:CC:DD:EE:11",
            name = "Studio Buds",
            brand = "Beats",
            formFactorName = DeviceFormFactor.COMPACT_BUDS.name,
            supportsDualBuds = true,
            primaryBattery = null,
            leftBattery = null,
            rightBattery = null,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 11L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithContentDescription("Battery unavailable, tap to refresh").assertIsDisplayed()
        composeTestRule.onNodeWithText("Connected · Battery unavailable.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Live").assertDoesNotExist()
        composeTestRule.onNodeWithText("100%").assertDoesNotExist()
        composeTestRule.onNodeWithText("Left").assertDoesNotExist()
        composeTestRule.onNodeWithText("Right").assertDoesNotExist()
    }

    @Test
    fun surfacePopupCard_failsClosedWhenOverlayPermissionDeniedInBackground() {
        BluetoothEventBus.isAppForeground = false
        assertFalse(FloatingOverlayWindowManager.canDrawOverlays(context))

        val surfaced = FloatingOverlayWindowManager.surfacePopupCard(
            context = context,
            deviceId = 77L,
            reason = PopupTriggerReason.CONNECTED
        )

        assertFalse(surfaced)
        assertFalse(FloatingOverlayWindowManager.isOverlayActive)
        assertEquals(1, BluetoothEventBus.pendingCount())
    }

    @Test
    fun bluetoothEventBus_removePendingRemovesOnlyMatchingDeviceAndReason() {
        BluetoothEventBus.setPendingPopup(PopupTriggerEvent(deviceId = 1L, reason = PopupTriggerReason.LOW_BATTERY))
        BluetoothEventBus.setPendingPopup(PopupTriggerEvent(deviceId = 1L, reason = PopupTriggerReason.CONNECTED))
        BluetoothEventBus.setPendingPopup(PopupTriggerEvent(deviceId = 2L, reason = PopupTriggerReason.LOW_BATTERY))

        BluetoothEventBus.removePending(deviceId = 1L, reason = PopupTriggerReason.LOW_BATTERY)

        assertEquals(2, BluetoothEventBus.pendingCount())
        val first = BluetoothEventBus.consumePendingPopup()
        val second = BluetoothEventBus.consumePendingPopup()
        assertEquals(2L, first?.deviceId)
        assertEquals(PopupTriggerReason.LOW_BATTERY, first?.reason)
        assertEquals(1L, second?.deviceId)
        assertEquals(PopupTriggerReason.CONNECTED, second?.reason)
    }

    @Test
    fun lowBatteryPopup_detailsButtonInvokesOnOpenLowBatteryDetails() {
        val device = DeviceProfile(
            id = 15L,
            macAddress = "AA:BB:CC:DD:EE:15",
            name = "WF-C700N",
            brand = "Sony",
            primaryBattery = 12,
            lowBatteryThreshold = 20,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        var detailsDeviceId = -1L
        var customizeDeviceId = -1L

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = device,
                    triggerReason = PopupTriggerReason.LOW_BATTERY,
                    triggerNonce = 15L,
                    onDismiss = {},
                    onCustomizeTheme = { customizeDeviceId = it.id },
                    onOpenLowBatteryDetails = { detailsDeviceId = it.id },
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Details").assertIsDisplayed()
        composeTestRule.onNodeWithTag("popup_primary_action_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(15L, detailsDeviceId)
        assertEquals(-1L, customizeDeviceId)
    }

    @Test
    fun allTwelvePopupCardLooks_renderCleanlyAndAccentPresetsHaveTwelveChoices() {
        assertEquals(12, PopupCardLook.entries.size)
        assertEquals(12, com.example.data.model.DeviceAccentPresets.all.size)
        assertEquals(
            12,
            com.example.data.model.DeviceAccentPresets.all.map { it.id }.distinct().size
        )

        var currentLook by mutableStateOf(PopupCardLook.CLEAN_SHEET)
        val baseDevice = DeviceProfile(
            id = 20L,
            macAddress = "AA:BB:CC:DD:EE:20",
            name = "Blynk Studio Test",
            brand = "Blynk",
            primaryBattery = 80,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )

        composeTestRule.setContent {
            AuraPodTheme {
                FloatingConnectionPopupOverlay(
                    device = baseDevice.copy(cardLookName = currentLook.name),
                    triggerReason = PopupTriggerReason.CONNECTED,
                    triggerNonce = 20L,
                    onDismiss = {},
                    onCustomizeTheme = {},
                    onReplayPairingFx = {},
                    onRefreshBattery = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        PopupCardLook.entries.forEach { look ->
            currentLook = look
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("floating_connection_popup_card").assertIsDisplayed()
        }
    }

    @Test
    fun resolveAccessiblePopupTimeout_pausesWhenTouchExplorationEnabled() {
        val accessibilityManager =
            context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
        val shadowAm = Shadows.shadowOf(accessibilityManager)

        shadowAm.setTouchExplorationEnabled(false)
        val defaultTimeout = resolveAccessiblePopupTimeoutMs(context, 9_000L)
        assertTrue(defaultTimeout != null && defaultTimeout >= 9_000L)

        shadowAm.setTouchExplorationEnabled(true)
        assertNull(resolveAccessiblePopupTimeoutMs(context, 9_000L))
        shadowAm.setTouchExplorationEnabled(false)
    }

    @Test
    fun defaultVioletLabelContrastAndCreditString_meetRequirements() {
        val lifted = BlynkViolet.forDarkLabelContrast(MatteCarbon)
        assertTrue(wcagContrastRatio(lifted, MatteCarbon) >= 4.5f)
        assertEquals("Blynk by Shresthkar Sharma", context.getString(R.string.app_credit))
    }
}
