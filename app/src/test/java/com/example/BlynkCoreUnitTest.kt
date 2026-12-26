package com.example

import androidx.compose.ui.graphics.Color
import com.example.bluetooth.BluetoothBatteryReader
import com.example.bluetooth.BluetoothDeviceTriggerFilter
import com.example.data.catalog.BrandIdentifierCatalog
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceAccentPresets
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.security.CooldownLimiter
import com.example.security.InputSanitizer
import com.example.sensor.AmbientLightAdapter
import com.example.sensor.AmbientLightZone
import com.example.sensor.contrastOnAccent
import com.example.ui.theme.BlynkViolet
import com.example.ui.theme.LowBatteryEmber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlynkCoreUnitTest {

    @Test
    fun inputSanitizer_stripsControlZeroWidthBidiBeforeWhitespaceCollapse() {
        val dirty = "  AirPods\u0000\u202E   Pro\t\n2  "
        assertEquals("AirPods Pro 2", InputSanitizer.sanitizeLabel(dirty, 48))
        assertEquals("AirPo", InputSanitizer.sanitizeLabel(dirty, 5))
        assertEquals("Air Pods", InputSanitizer.sanitizeLabel("Air \u200B\u200C\u200D\u200E\u200F Pods\uFEFF", 48))
        assertEquals("", InputSanitizer.sanitizeLabel(null, 48))
    }

    @Test
    fun inputSanitizer_validatesMacAddresses() {
        assertEquals("AA:BB:CC:DD:EE:FF", InputSanitizer.sanitizeMacAddress(" aa:bb:cc:dd:ee:ff "))
        assertNull(InputSanitizer.sanitizeMacAddress("AA:BB:CC:DD:EE"))
        assertNull(InputSanitizer.sanitizeMacAddress("GG:BB:CC:DD:EE:FF"))
        assertNull(InputSanitizer.sanitizeMacAddress(null))
    }

    @Test
    fun inputSanitizer_barePathConfinementRejectsTraversalAndOutsidePaths() {
        val validInternal = "/data/user/0/com.example/files/device_photos/photo_123.jpg"
        assertEquals(validInternal, InputSanitizer.sanitizePhotoUri(validInternal))
        assertNull(InputSanitizer.sanitizePhotoUri("/data/user/0/com.example/files/device_photos/../secret.db"))
        assertNull(InputSanitizer.sanitizePhotoUri("/tmp/fake/device_photos/photo_123.jpg"))
        assertNull(InputSanitizer.sanitizePhotoUri("/etc/passwd"))
    }

    @Test
    fun inputSanitizer_clampsNumericBoundsSafely() {
        assertEquals(0.78f, InputSanitizer.clampGlow(Float.NaN), 0.0001f)
        assertEquals(0.78f, InputSanitizer.clampGlow(Float.POSITIVE_INFINITY), 0.0001f)
        assertEquals(0.15f, InputSanitizer.clampGlow(-2f), 0.0001f)
        assertEquals(1.0f, InputSanitizer.clampGlow(5f), 0.0001f)

        assertEquals(10, InputSanitizer.clampThreshold(2))
        assertEquals(35, InputSanitizer.clampThreshold(99))
        assertEquals(20, InputSanitizer.clampThreshold(20))

        assertNull(InputSanitizer.clampBattery(-1))
        assertNull(InputSanitizer.clampBattery(101))
        assertEquals(0, InputSanitizer.clampBattery(0))
        assertEquals(100, InputSanitizer.clampBattery(100))
    }

    @Test
    fun cooldownLimiter_enforcesWindowAndEvictsOnlyOldestKeys() {
        var now = 1_000L
        val limiter = CooldownLimiter(defaultCooldownMs = 500L, maxTrackedKeys = 2) { now }

        assertTrue(limiter.tryAcquire("A"))
        assertFalse(limiter.tryAcquire("A"))
        now += 499L
        assertFalse(limiter.tryAcquire("A"))
        now += 1L
        assertTrue(limiter.tryAcquire("A")) // A recorded at t=1500

        now += 100L
        assertTrue(limiter.tryAcquire("B")) // B recorded at t=1600

        now += 50L
        // Exceeding maxTrackedKeys while active evicts only oldest key ("A"), keeping "B" throttled.
        assertTrue(limiter.tryAcquire("C")) // C recorded at t=1650
        assertFalse(limiter.tryAcquire("B"))
        assertFalse(limiter.tryAcquire("C"))

        // Explicitly clearing a key allows immediate re-acquisition (used on connect <-> disconnect transitions).
        limiter.clearKey("B")
        assertTrue(limiter.tryAcquire("B"))
    }

    @Test
    fun ambientLightAdapter_mapsZonesAndHandlesNonFiniteLux() {
        assertEquals(AmbientLightZone.NIGHT_COMFORT, AmbientLightAdapter.computeState(2f).zone)
        assertEquals(AmbientLightZone.DIM_STUDIO, AmbientLightAdapter.computeState(60f).zone)
        assertEquals(AmbientLightZone.INDOOR_BALANCED, AmbientLightAdapter.computeState(300f).zone)
        assertEquals(AmbientLightZone.DAYLIGHT_BOOST, AmbientLightAdapter.computeState(1_500f).zone)

        val fallback = AmbientLightAdapter.computeState(Float.NaN)
        assertEquals(80f, fallback.lux, 0.01f)
        assertEquals(AmbientLightZone.DIM_STUDIO, fallback.zone)
    }

    @Test
    fun contrastOnAccent_meetsWcagAaForAllPresetsAndSemanticAccents() {
        val candidates = DeviceAccentPresets.all.map { Color(it.accentArgb) } + listOf(BlynkViolet, LowBatteryEmber)
        candidates.forEach { bg ->
            val fg = bg.contrastOnAccent()
            val ratio = AmbientLightAdapter.wcagContrastRatio(bg, fg)
            assertTrue("Expected >= 4.5 contrast ratio for $bg, got $ratio", ratio >= 4.5f)
        }
    }

    @Test
    fun brandIdentifierCatalog_matchesKnownHardwareAndGenericFallback() {
        val airPodsMax = BrandIdentifierCatalog.identify("AirPods Max")
        assertTrue(airPodsMax.isExactCatalogMatch)
        assertEquals("Apple", airPodsMax.brand)
        assertEquals(DeviceFormFactor.OVER_EAR, airPodsMax.formFactor)
        assertFalse(airPodsMax.supportsDualBuds)

        val sonyBuds = BrandIdentifierCatalog.identify("WF-1000XM5")
        assertTrue(sonyBuds.isExactCatalogMatch)
        assertEquals("Sony", sonyBuds.brand)
        assertEquals(DeviceFormFactor.COMPACT_BUDS, sonyBuds.formFactor)
        assertTrue(sonyBuds.supportsDualBuds)

        val unknown = BrandIdentifierCatalog.identify("Custom Studio Speaker")
        assertFalse(unknown.isExactCatalogMatch)
        assertEquals(DeviceFormFactor.OVER_EAR, unknown.formFactor)
        assertEquals(0xFF9D6CFF, unknown.suggestedAccentArgb)
    }

    @Test
    fun deviceProfile_computesBatteryFreshnessAndSplitCellState() {
        val now = 10_000_000L
        val disconnected = DeviceProfile(
            name = "WF-1000XM5",
            brand = "Sony",
            supportsDualBuds = true,
            primaryBattery = 64,
            connectionStatusName = ConnectionStatus.DISCONNECTED.name,
            batteryUpdatedAt = now - (180L * 60_000L)
        )
        assertFalse(disconnected.hasSplitCellTelemetry)
        assertEquals("LAST KNOWN BATTERY", disconnected.singleConnectedBatteryLabel)
        assertEquals("LAST KNOWN · 3h ago", disconnected.batteryFreshnessLabel(now))

        val unavailable = disconnected.copy(primaryBattery = null)
        assertEquals("BATTERY UNAVAILABLE", unavailable.batteryFreshnessLabel(now))

        val lowConnected = disconnected.copy(
            primaryBattery = 15,
            lowBatteryThreshold = 25,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )
        assertTrue(lowConnected.isLowBattery)
        assertEquals("LOW CHARGE · 3h ago", lowConnected.batteryFreshnessLabel(now))
        assertEquals("LOW CHARGE", lowConnected.copy(batteryUpdatedAt = null).batteryFreshnessLabel(now))
        assertEquals("CONNECTED BATTERY", lowConnected.singleConnectedBatteryLabel)

        val split = disconnected.copy(
            primaryBattery = null,
            leftBattery = 80,
            rightBattery = 75,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )
        assertTrue(split.hasSplitCellTelemetry)
        assertEquals(75, split.effectiveBattery)
        assertEquals("Updated 3h ago", split.batteryFreshnessLabel(now))
        assertEquals("CONNECTED", split.copy(batteryUpdatedAt = null).batteryFreshnessLabel(now))
    }

    @Test
    fun hfpVendorBatteryParser_decodesBatteryAndChargingTelemetry() {
        assertEquals(
            80,
            BluetoothBatteryReader.parseHfpVendorBatteryArgs("+IPHONEACCEV", arrayOf(1, 1, 7))
        )
        val dockedApple = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+IPHONEACCEV",
            arrayOf("2", "2", "1", "1", "9")
        )
        assertEquals(100, dockedApple?.batteryLevel)
        assertEquals(true, dockedApple?.isCharging)

        val undockedApple = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+IPHONEACCEV",
            arrayOf(2, 1, 4, 2, 0)
        )
        assertEquals(50, undockedApple?.batteryLevel)
        assertEquals(false, undockedApple?.isCharging)

        // AOSP Plantronics AT+XEVENT=BATTERY,<Level>,<NumberOfLevel>,<MinutesOfTalk>,<IsCharging>
        val fullChargingPlantronics = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+XEVENT",
            arrayOf("BATTERY", "4", "5", "120", "1")
        )
        assertEquals(100, fullChargingPlantronics?.batteryLevel)
        assertEquals(true, fullChargingPlantronics?.isCharging)

        // MinutesOfTalk = "1" in args[3] must NOT be misread as charging when IsCharging (args[4]) is "0".
        val dischargingPlantronics = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+XEVENT",
            arrayOf("BATTERY", "2", "5", "1", "0")
        )
        assertEquals(50, dischargingPlantronics?.batteryLevel)
        assertEquals(false, dischargingPlantronics?.isCharging)

        val emptyPlantronics = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+XEVENT",
            arrayOf("BATTERY", "0", "5", "0", "0")
        )
        assertEquals(0, emptyPlantronics?.batteryLevel)
        assertEquals(false, emptyPlantronics?.isCharging)

        val missingChargingFlagPlantronics = BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
            "+XEVENT",
            arrayOf("BATTERY", "3", "4", "60")
        )
        assertEquals(100, missingChargingFlagPlantronics?.batteryLevel)
        assertNull(missingChargingFlagPlantronics?.isCharging)

        assertNull(
            BluetoothBatteryReader.parseHfpVendorTelemetryArgs(
                "+XEVENT",
                arrayOf("BATTERY", "5", "5", "60", "0")
            )
        )

        assertNull(BluetoothBatteryReader.parseHfpVendorBatteryArgs("+IPHONEACCEV", arrayOf(1, 1, 99)))
        assertNull(BluetoothBatteryReader.parseHfpVendorBatteryArgs("+UNKNOWN", arrayOf(1, 1, 5)))

        val mac = "AA:BB:CC:DD:EE:42"
        BluetoothBatteryReader.recordPublicTelemetry(mac, batteryLevel = 72, isCharging = true, nowMs = 5_000L)
        val cached = BluetoothBatteryReader.getCachedPublicTelemetry(mac, nowMs = 6_000L)
        assertEquals(72, cached?.batteryLevel)
        assertEquals(true, cached?.isCharging)
        BluetoothBatteryReader.clearPublicChargingOnDisconnect(mac)
        assertEquals(false, BluetoothBatteryReader.getCachedPublicTelemetry(mac, nowMs = 7_000L)?.isCharging)
    }

    @Test
    fun gifValidationAndLibrarySecurity_enforceHeaderAndPathRules() {
        assertTrue(InputSanitizer.isValidGifHeader("GIF89a...".toByteArray(Charsets.US_ASCII)))
        assertTrue(InputSanitizer.isValidGifHeader("GIF87a...".toByteArray(Charsets.US_ASCII)))
        assertFalse(InputSanitizer.isValidGifHeader("\u0089PNG\r\n\u001A\n".toByteArray(Charsets.ISO_8859_1)))
        assertFalse(InputSanitizer.isValidGifHeader("GIF8".toByteArray(Charsets.US_ASCII)))

        val validGifPath = "/data/user/0/com.example/files/gif_library/gif_123.gif"
        assertEquals(validGifPath, InputSanitizer.sanitizePhotoUri(validGifPath))
        assertTrue(InputSanitizer.isGifUri(validGifPath))
        assertNull(InputSanitizer.sanitizePhotoUri("/data/user/0/com.example/files/gif_library/../secret.db"))
        assertFalse(InputSanitizer.isGifUri("/data/user/0/com.example/files/device_photos/photo_123.jpg"))

        val asset = GifAnimationAsset(
            title = "Sony XM5 Orbit",
            modelKeyword = "WH-1000XM5",
            formFactorName = DeviceFormFactor.OVER_EAR.name,
            fileUri = validGifPath,
            fileSizeBytes = 1_572_864L
        )
        assertTrue(asset.matchesModel("Sony WH-1000XM5"))
        assertFalse(asset.matchesModel("AirPods Pro"))
        assertEquals("1.5 MB", asset.formattedSize)
    }

    @Test
    fun bluetoothDeviceTriggerFilter_respectsSpecificDeviceRules() {
        val enabledByMac = DeviceProfile(
            id = 1L,
            macAddress = "AA:BB:CC:DD:EE:01",
            name = "Sony WH-1000XM5",
            brand = "Sony",
            autoPopupEnabled = true
        )
        val mutedByMac = DeviceProfile(
            id = 2L,
            macAddress = "AA:BB:CC:DD:EE:02",
            name = "Car Audio",
            brand = "Generic",
            autoPopupEnabled = false
        )
        val manualByName = DeviceProfile(
            id = 3L,
            macAddress = null,
            name = "Nothing Ear",
            brand = "Nothing",
            autoPopupEnabled = true
        )
        val saved = listOf(enabledByMac, mutedByMac, manualByName)

        // Saved & enabled device triggers even if OS class didn't flag it as audio
        val d1 = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = "aa:bb:cc:dd:ee:01",
            deviceName = "WH-1000XM5",
            isLikelyAudioDevice = false,
            savedDevices = saved,
            specificDevicesOnly = true
        )
        assertTrue(d1.shouldTrackEvent)
        assertTrue(d1.shouldTriggerPopup)
        assertEquals(1L, d1.matchedProfile?.id)

        // Saved & muted device tracks battery/status silently without triggering popup
        val d2 = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = "AA:BB:CC:DD:EE:02",
            deviceName = "Car Audio",
            isLikelyAudioDevice = true,
            savedDevices = saved,
            specificDevicesOnly = false
        )
        assertTrue(d2.shouldTrackEvent)
        assertFalse(d2.shouldTriggerPopup)

        // Unbound manual device matches by Bluetooth name in specific-devices-only mode
        val d3 = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = "AA:BB:CC:DD:EE:03",
            deviceName = "nothing ear",
            isLikelyAudioDevice = true,
            savedDevices = saved,
            specificDevicesOnly = true
        )
        assertTrue(d3.shouldTrackEvent)
        assertTrue(d3.shouldTriggerPopup)
        assertEquals(3L, d3.matchedProfile?.id)

        // Unknown audio device is blocked when specificDevicesOnly is enabled, allowed when disabled
        val blockedUnknown = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = "AA:BB:CC:DD:EE:99",
            deviceName = "Guest Buds",
            isLikelyAudioDevice = true,
            savedDevices = saved,
            specificDevicesOnly = true
        )
        assertFalse(blockedUnknown.shouldTrackEvent)
        assertFalse(blockedUnknown.shouldTriggerPopup)

        val allowedUnknown = BluetoothDeviceTriggerFilter.evaluate(
            macAddress = "AA:BB:CC:DD:EE:99",
            deviceName = "Guest Buds",
            isLikelyAudioDevice = true,
            savedDevices = saved,
            specificDevicesOnly = false
        )
        assertTrue(allowedUnknown.shouldTrackEvent)
        assertTrue(allowedUnknown.shouldTriggerPopup)
    }
}
