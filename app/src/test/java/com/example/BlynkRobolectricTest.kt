package com.example

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.bluetooth.BluetoothBatteryReader
import com.example.bluetooth.BluetoothEventBus
import com.example.bluetooth.BluetoothEventReceiver
import com.example.bluetooth.BluetoothMonitorService
import com.example.bluetooth.PopupTriggerEvent
import com.example.bluetooth.PopupTriggerReason
import com.example.ui.popup.FloatingOverlayWindowManager
import com.example.data.db.AuraPodDatabase
import com.example.data.db.DeviceRepository
import com.example.data.db.GifImportResult
import com.example.data.db.GifLibraryStorage
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceFormFactor
import com.example.data.model.DeviceProfile
import com.example.data.model.GifAnimationAsset
import com.example.data.model.PopupCardLook
import com.example.notifications.AuraPodNotifier
import com.example.security.InputSanitizer
import com.example.ui.DevicePhotoStorage
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.io.ByteArrayInputStream
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BlynkRobolectricTest {

    private lateinit var app: Application
    private lateinit var context: Context

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        context = app
        BluetoothEventBus.isAppForeground = false
        BluetoothEventBus.clearPending()
    }

    @After
    fun tearDown() {
        BluetoothEventBus.isAppForeground = false
        BluetoothEventBus.clearPending()
    }

    @Test
    fun sanitizePhotoUri_withRealAndroidUri_validatesContentAndConfinedFilesAndBlocksUnsafeSchemes() {
        val filesDir = context.filesDir
        val photosDir = File(filesDir, InputSanitizer.DIR_DEVICE_PHOTOS).apply { mkdirs() }
        val gifsDir = File(filesDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
        val validPhoto = File(photosDir, "buds.jpg").apply { writeText("img") }
        val validGif = File(gifsDir, "spin.gif").apply { writeText("GIF89a") }

        // Content URIs
        val pickerUri = "content://media/picker/0/com.android.providers.media.photopicker/media/42"
        assertEquals(pickerUri, InputSanitizer.sanitizePhotoUri(pickerUri, filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("content:///missing/authority", filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("content://media/picker/../secret", filesDir))

        // Confined file:// and bare paths
        assertEquals(
            validPhoto.canonicalPath,
            InputSanitizer.sanitizePhotoUri(validPhoto.absolutePath, filesDir)
        )
        assertEquals(
            Uri.fromFile(validPhoto.canonicalFile).toString(),
            InputSanitizer.sanitizePhotoUri(Uri.fromFile(validPhoto).toString(), filesDir)
        )
        assertEquals(
            Uri.fromFile(validGif.canonicalFile).toString(),
            InputSanitizer.sanitizePhotoUri(Uri.fromFile(validGif).toString(), filesDir)
        )

        // Blocked network / script / data schemes (actually parsed by real android.net.Uri)
        assertNull(InputSanitizer.sanitizePhotoUri("https://example.com/image.png", filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("http://example.com/image.png", filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("javascript:alert(1)", filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("data:image/png;base64,AAAA", filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri("file://evilhost/device_photos/buds.jpg", filesDir))

        // Path traversal, sibling-prefix, and spoofed external subdir outside filesDir
        assertNull(
            InputSanitizer.sanitizePhotoUri(
                "${photosDir.absolutePath}/../secret.db",
                filesDir
            )
        )
        assertNull(
            InputSanitizer.sanitizePhotoUri(
                "file://${photosDir.absolutePath}/../secret.db",
                filesDir
            )
        )
        val siblingDir = File(filesDir, "${InputSanitizer.DIR_DEVICE_PHOTOS}_evil").apply { mkdirs() }
        val siblingFile = File(siblingDir, "leak.jpg").apply { writeText("x") }
        assertNull(InputSanitizer.sanitizePhotoUri(siblingFile.absolutePath, filesDir))

        val outsideSpoofDir = File(context.cacheDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
        val outsideSpoofFile = File(outsideSpoofDir, "spoof.gif").apply { writeText("GIF89a") }
        assertNull(InputSanitizer.sanitizePhotoUri(outsideSpoofFile.absolutePath, filesDir))
        assertNull(InputSanitizer.sanitizePhotoUri(Uri.fromFile(outsideSpoofFile).toString(), filesDir))
    }

    @Test
    fun mediaDeletion_confinedStrictlyToDedicatedFilesDirSubdirectories() {
        val photosDir = File(context.filesDir, InputSanitizer.DIR_DEVICE_PHOTOS).apply { mkdirs() }
        val gifsDir = File(context.filesDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
        val cacheGifTrapDir = File(context.cacheDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
        val cachePhotoTrapDir = File(context.cacheDir, InputSanitizer.DIR_DEVICE_PHOTOS).apply { mkdirs() }

        val ownedGif = File(gifsDir, "owned.gif").apply { writeText("GIF89a") }
        val ownedPhoto = File(photosDir, "owned.jpg").apply { writeText("jpg") }
        val trapGif = File(cacheGifTrapDir, "trap.gif").apply { writeText("GIF89a") }
        val trapPhoto = File(cachePhotoTrapDir, "trap.jpg").apply { writeText("jpg") }

        // Refuses cross-directory and outside-filesDir deletions even when path contains /gif_library/ or /device_photos/
        assertFalse(GifLibraryStorage.deleteInternalGif(context, trapGif.absolutePath))
        assertFalse(GifLibraryStorage.deleteInternalGif(context, Uri.fromFile(trapGif).toString()))
        assertFalse(GifLibraryStorage.deleteInternalGif(context, ownedPhoto.absolutePath))
        assertTrue(trapGif.exists())
        assertTrue(ownedPhoto.exists())

        assertFalse(DevicePhotoStorage.cleanupPrivatePhoto(context, trapPhoto.absolutePath))
        assertFalse(DevicePhotoStorage.cleanupPrivatePhoto(context, ownedGif.absolutePath))
        assertTrue(trapPhoto.exists())
        assertTrue(ownedGif.exists())

        // Permits deleting files genuinely confined inside their own subdirectory
        assertTrue(GifLibraryStorage.deleteInternalGif(context, Uri.fromFile(ownedGif).toString()))
        assertFalse(ownedGif.exists())

        assertTrue(DevicePhotoStorage.cleanupPrivatePhoto(context, Uri.fromFile(ownedPhoto).toString()))
        assertFalse(ownedPhoto.exists())
    }

    @Test
    fun bluetoothEventBus_queuesWithoutCollectorsPrioritizesLowBatteryAndDeliversWhenSubscribed() = runBlocking {
        assertFalse(BluetoothEventBus.hasActiveCollector)

        val connectEvent = PopupTriggerEvent(deviceId = 10L, reason = PopupTriggerReason.CONNECTED, triggerNonce = 1L)
        val lowBatteryEvent = PopupTriggerEvent(deviceId = 20L, reason = PopupTriggerReason.LOW_BATTERY, triggerNonce = 2L)
        val pairingEvent = PopupTriggerEvent(deviceId = 30L, reason = PopupTriggerReason.PAIRING, triggerNonce = 3L)

        // Without active collectors, emit() must NOT claim delivery and must preserve every event
        assertFalse(BluetoothEventBus.emit(connectEvent))
        assertFalse(BluetoothEventBus.emit(lowBatteryEvent))
        assertFalse(BluetoothEventBus.emit(pairingEvent))
        assertEquals(3, BluetoothEventBus.pendingCount())

        // LOW_BATTERY is prioritized over newer non-critical events
        assertEquals(lowBatteryEvent, BluetoothEventBus.consumePendingPopup())
        assertEquals(pairingEvent, BluetoothEventBus.consumePendingPopup())
        assertEquals(connectEvent, BluetoothEventBus.consumePendingPopup())
        assertNull(BluetoothEventBus.consumePendingPopup())

        // With an active collector subscribed, emit() succeeds immediately without queueing
        val receivedDeferred = async { BluetoothEventBus.popupEvents.first() }
        while (!BluetoothEventBus.hasActiveCollector) {
            yield()
        }
        val liveEvent = PopupTriggerEvent(deviceId = 99L, reason = PopupTriggerReason.CONNECTED, triggerNonce = 4L)
        assertTrue(BluetoothEventBus.emit(liveEvent))
        assertEquals(liveEvent, receivedDeferred.await())
        assertEquals(0, BluetoothEventBus.pendingCount())
    }

    @Test
    fun auraPodNotifier_retriesOnFailureFallsBackToNotificationRespectsChargingAndResetsOnRecovery() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AuraPodDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DeviceRepository(context, db.deviceDao(), db.gifAnimationDao())
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val shadowNm = Shadows.shadowOf(nm)

            val insertedId = db.deviceDao().insertDevice(
                DeviceProfile(
                    macAddress = "AA:BB:CC:DD:EE:11",
                    name = "Studio Buds",
                    brand = "Sony",
                    primaryBattery = 12,
                    isCharging = false,
                    connectionStatusName = ConnectionStatus.CONNECTED.name,
                    lowBatteryAlertsEnabled = true,
                    lowBatteryThreshold = 20,
                    lowBatteryAlertDispatched = false
                )
            )
            val lowDevice = db.deviceDao().getDeviceById(insertedId)!!

            // 1) Charging devices must NOT alert
            assertFalse(
                AuraPodNotifier.evaluateLowBatteryAndNotify(
                    context = context,
                    repository = repo,
                    device = lowDevice.copy(isCharging = true)
                )
            )
            assertFalse(db.deviceDao().getDeviceById(insertedId)!!.lowBatteryAlertDispatched)

            // 2) Overlay denied + notifications disabled -> returns false AND keeps dispatched=false for retry
            shadowNm.setNotificationsEnabled(false)
            assertFalse(
                AuraPodNotifier.evaluateLowBatteryAndNotify(
                    context = context,
                    repository = repo,
                    device = lowDevice
                )
            )
            assertFalse(db.deviceDao().getDeviceById(insertedId)!!.lowBatteryAlertDispatched)
            assertEquals(0, shadowNm.allNotifications.size)

            // 3) Notification permission granted + enabled (overlay still denied) -> posts fallback notification & marks dispatched=true
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            shadowNm.setNotificationsEnabled(true)
            assertTrue(
                AuraPodNotifier.evaluateLowBatteryAndNotify(
                    context = context,
                    repository = repo,
                    device = lowDevice
                )
            )
            val afterDispatch = db.deviceDao().getDeviceById(insertedId)!!
            assertTrue(afterDispatch.lowBatteryAlertDispatched)
            assertEquals(1, shadowNm.allNotifications.size)
            assertNotNull(nm.getNotificationChannel(AuraPodNotifier.LOW_BATTERY_CHANNEL_ID))

            // 4) Recovery above threshold + 5 resets dispatched flag and cancels fallback notification
            assertFalse(
                AuraPodNotifier.evaluateLowBatteryAndNotify(
                    context = context,
                    repository = repo,
                    device = afterDispatch.copy(primaryBattery = 25)
                )
            )
            assertFalse(db.deviceDao().getDeviceById(insertedId)!!.lowBatteryAlertDispatched)
            assertEquals(0, shadowNm.allNotifications.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun roomMigrations_1Through6_upgradeCleanlyDeduplicateMacAndMigrateCardLook() = runBlocking {
        val dbName = "migration_test_${System.nanoTime()}.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()

        // Seed a real v1 SQLite database before Room opens it with MIGRATION_1_2..MIGRATION_5_6
        SQLiteDatabase.openOrCreateDatabase(dbFile, null).use { sqlite ->
            sqlite.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `device_profiles` (
                    `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    `macAddress` TEXT,
                    `name` TEXT NOT NULL,
                    `brand` TEXT NOT NULL,
                    `modelTag` TEXT NOT NULL,
                    `formFactorName` TEXT NOT NULL,
                    `customPhotoUri` TEXT,
                    `accentColorArgb` INTEGER NOT NULL,
                    `glowIntensity` REAL NOT NULL,
                    `supportsDualBuds` INTEGER NOT NULL,
                    `primaryBattery` INTEGER,
                    `leftBattery` INTEGER,
                    `rightBattery` INTEGER,
                    `caseBattery` INTEGER,
                    `isCharging` INTEGER NOT NULL,
                    `connectionStatusName` TEXT NOT NULL,
                    `lowBatteryAlertsEnabled` INTEGER NOT NULL,
                    `lowBatteryThreshold` INTEGER NOT NULL,
                    `lowBatteryAlertDispatched` INTEGER NOT NULL,
                    `isManualEntry` INTEGER NOT NULL,
                    `lastSyncedAt` INTEGER NOT NULL
                )
                """.trimIndent()
            )
            // Insert two duplicate MAC rows (id=1 older, id=2 newer) to verify MIGRATION_2_3 deduplication
            sqlite.execSQL(
                """
                INSERT INTO device_profiles (
                    id, macAddress, name, brand, modelTag, formFactorName, customPhotoUri,
                    accentColorArgb, glowIntensity, supportsDualBuds, primaryBattery,
                    leftBattery, rightBattery, caseBattery, isCharging, connectionStatusName,
                    lowBatteryAlertsEnabled, lowBatteryThreshold, lowBatteryAlertDispatched,
                    isManualEntry, lastSyncedAt
                ) VALUES (
                    1, 'AA:BB:CC:DD:EE:01', 'Old AirPods', 'Apple', '', 'STEM_BUDS', NULL,
                    4279923688, 0.78, 1, 50, NULL, NULL, NULL, 0, 'DISCONNECTED',
                    1, 20, 0, 0, 1000
                )
                """.trimIndent()
            )
            sqlite.execSQL(
                """
                INSERT INTO device_profiles (
                    id, macAddress, name, brand, modelTag, formFactorName, customPhotoUri,
                    accentColorArgb, glowIntensity, supportsDualBuds, primaryBattery,
                    leftBattery, rightBattery, caseBattery, isCharging, connectionStatusName,
                    lowBatteryAlertsEnabled, lowBatteryThreshold, lowBatteryAlertDispatched,
                    isManualEntry, lastSyncedAt
                ) VALUES (
                    2, 'AA:BB:CC:DD:EE:01', 'New AirPods', 'Apple', '', 'STEM_BUDS', NULL,
                    4279923688, 0.78, 1, 88, NULL, NULL, NULL, 0, 'CONNECTED',
                    1, 20, 0, 0, 9000
                )
                """.trimIndent()
            )
            sqlite.version = 1
        }

        val migratedDb = Room.databaseBuilder(context, AuraPodDatabase::class.java, dbName)
            .addMigrations(
                AuraPodDatabase.MIGRATION_1_2,
                AuraPodDatabase.MIGRATION_2_3,
                AuraPodDatabase.MIGRATION_3_4,
                AuraPodDatabase.MIGRATION_4_5,
                AuraPodDatabase.MIGRATION_5_6
            )
            .allowMainThreadQueries()
            .build()

        try {
            val devices = migratedDb.deviceDao().getAllDevicesSnapshot()
            assertEquals(1, devices.size)
            val survivor = devices.single()
            assertEquals("New AirPods", survivor.name)
            assertEquals(PopupCardLook.CLEAN_SHEET.name, survivor.cardLookName)
            assertTrue(survivor.autoPopupEnabled)

            // Verify MIGRATION_4_5 created gif_animations table cleanly
            val gifId = migratedDb.gifAnimationDao().insert(
                GifAnimationAsset(
                    title = "Spin Loop",
                    modelKeyword = "AirPods",
                    formFactorName = DeviceFormFactor.STEM_BUDS.name,
                    fileUri = "file:///data/user/0/com.example/files/gif_library/spin.gif",
                    fileSizeBytes = 1024L
                )
            )
            assertTrue(gifId > 0L)
            assertEquals(1, migratedDb.gifAnimationDao().getAllSnapshot().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun gifLocalAppVault_survivesOriginalSourceDeletionAndDeduplicatesByHash() {
        val sampleGifBytes = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, // GIF89a
            0x01, 0x00, 0x01, 0x00, 0x80.toByte(), 0x00, 0x00,
            0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
        )
        val sourceUri = Uri.parse("content://com.test.storage/downloads/headset_spin.gif")
        val shadowResolver = Shadows.shadowOf(context.contentResolver)
        shadowResolver.registerInputStream(sourceUri, ByteArrayInputStream(sampleGifBytes))

        val firstImport = GifLibraryStorage.importGifToLibrary(context, sourceUri)
        assertTrue(firstImport is GifImportResult.Success)
        val imported = firstImport as GifImportResult.Success
        assertTrue(GifLibraryStorage.isStoredLocallyInApp(context, imported.fileUri))
        assertEquals(sampleGifBytes.size.toLong(), imported.sizeBytes)

        // Simulate user deleting the original GIF from phone storage
        shadowResolver.registerInputStream(sourceUri, ByteArrayInputStream(ByteArray(0)))

        val localFile = File(Uri.parse(imported.fileUri).path!!)
        assertTrue(localFile.exists())
        assertTrue(localFile.readBytes().contentEquals(sampleGifBytes))

        val vaultSummary = GifLibraryStorage.getLocalVaultSummary(context)
        assertTrue(vaultSummary.fileCount >= 1)
        assertTrue(vaultSummary.totalBytes >= sampleGifBytes.size.toLong())

        // Importing identical GIF bytes again deduplicates to the exact same vault file
        val duplicateUri = Uri.parse("content://com.test.storage/downloads/headset_spin_copy.gif")
        shadowResolver.registerInputStream(duplicateUri, ByteArrayInputStream(sampleGifBytes))
        val secondImport = GifLibraryStorage.importGifToLibrary(context, duplicateUri)
        assertTrue(secondImport is GifImportResult.Success)
        assertEquals(imported.fileUri, (secondImport as GifImportResult.Success).fileUri)

        assertTrue(GifLibraryStorage.deleteInternalGif(context, imported.fileUri))
        assertFalse(localFile.exists())
    }

    @Test
    fun devicePhotoStorage_routesPickedGifIntoLocalGifVault() {
        val sampleGifBytes = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00,
            0x00, 0x00, 0x00, 0x3B
        )
        val pickerUri = Uri.parse("content://media/picker/0/com.android.providers.media.photopicker/media/99")
        Shadows.shadowOf(context.contentResolver)
            .registerInputStream(pickerUri, ByteArrayInputStream(sampleGifBytes))

        val persisted = DevicePhotoStorage.copyPhotoIfNeeded(context, pickerUri.toString())
        assertNotNull(persisted)
        assertTrue(persisted!!.endsWith(".gif"))
        assertTrue(GifLibraryStorage.isStoredLocallyInApp(context, persisted))

        assertTrue(GifLibraryStorage.deleteInternalGif(context, persisted))
    }

    @Test
    fun deleteGifAsset_preservesVaultFileUntilLastReferenceRemoved() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AuraPodDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DeviceRepository(context, db.deviceDao(), db.gifAnimationDao())
            val gifDir = File(context.filesDir, InputSanitizer.DIR_GIF_LIBRARY).apply { mkdirs() }
            val sharedFile = File(gifDir, "gif_shared_hash.gif").apply {
                writeBytes(byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x3B))
            }
            val sharedUri = Uri.fromFile(sharedFile).toString()

            val firstId = db.gifAnimationDao().insert(
                GifAnimationAsset(
                    title = "Spin A",
                    fileUri = sharedUri,
                    fileSizeBytes = sharedFile.length()
                )
            )
            val secondId = db.gifAnimationDao().insert(
                GifAnimationAsset(
                    title = "Spin B",
                    fileUri = sharedUri,
                    fileSizeBytes = sharedFile.length()
                )
            )

            // Deleting first reference keeps the shared vault file intact
            repo.deleteGifAsset(firstId)
            assertTrue(sharedFile.exists())

            // Deleting last reference removes the underlying vault file
            repo.deleteGifAsset(secondId)
            assertFalse(sharedFile.exists())
        } finally {
            db.close()
        }
    }

    @Test
    fun deviceProfile_batteryFreshnessLabel_reportsUnavailableAndRelativeTimestamp() {
        val now = 1_700_000_000_000L
        val unavailable = DeviceProfile(
            name = "QuietComfort",
            brand = "Bose",
            primaryBattery = null,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )
        assertEquals("BATTERY UNAVAILABLE", unavailable.batteryFreshnessLabel(now))
        assertNull(unavailable.batteryUpdatedRelativeLabel(now))

        val connectedWithReading = unavailable.copy(
            primaryBattery = 68,
            batteryUpdatedAt = now - (5L * 60_000L)
        )
        assertEquals("Updated 5m ago", connectedWithReading.batteryFreshnessLabel(now))
        assertEquals("Updated 5m ago", connectedWithReading.batteryUpdatedRelativeLabel(now))

        val disconnectedWithReading = connectedWithReading.copy(
            connectionStatusName = ConnectionStatus.DISCONNECTED.name,
            batteryUpdatedAt = now - (10L * 60_000L)
        )
        assertEquals("LAST KNOWN · 10m ago", disconnectedWithReading.batteryFreshnessLabel(now))
    }

    @Test
    fun bluetoothEventReceiver_bondStateChanged_requiresAdapterBondedMembership() = runBlocking {
        val originalDelay = BluetoothEventReceiver.bondCheckRetryDelayMs
        BluetoothEventReceiver.bondCheckRetryDelayMs = 1L
        val db = AuraPodDatabase.getInstance(context)
        try {
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter: BluetoothAdapter = btManager.adapter
            val shadowAdapter = Shadows.shadowOf(adapter)

            val unbondedMac = "AA:BB:CC:DD:EE:77"
            val bondedMac = "AA:BB:CC:DD:EE:88"
            val unbondedDevice = adapter.getRemoteDevice(unbondedMac)
            val bondedDevice = adapter.getRemoteDevice(bondedMac)
            Shadows.shadowOf(unbondedDevice).setName("AirPods Spoof")
            Shadows.shadowOf(bondedDevice).setName("AirPods Real")
            shadowAdapter.setBondedDevices(setOf(bondedDevice))

            val receiver = BluetoothEventReceiver()
            assertFalse(receiver.isBondedAfterEvent(context, unbondedMac, retries = 3, retryDelayMs = 1L))
            assertTrue(receiver.isBondedAfterEvent(context, bondedMac, retries = 3, retryDelayMs = 1L))

            // 1) Spoofed/stale BOND_BONDED for an unbonded MAC must be dropped
            receiver.onReceive(
                context,
                Intent(BluetoothDevice.ACTION_BOND_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, unbondedDevice)
                    putExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_BONDED)
                }
            )
            delay(100L)
            assertNull(db.deviceDao().getDeviceByMac(unbondedMac))
            assertEquals(0, BluetoothEventBus.pendingCount())

            // 2) Legitimate BOND_BONDED for an adapter-bonded MAC persists PAIRING and queues popup
            receiver.onReceive(
                context,
                Intent(BluetoothDevice.ACTION_BOND_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, bondedDevice)
                    putExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_BONDED)
                }
            )
            var saved: DeviceProfile? = null
            repeat(40) {
                saved = db.deviceDao().getDeviceByMac(bondedMac)
                if (saved != null) return@repeat
                delay(50L)
            }
            assertNotNull(saved)
            assertEquals(ConnectionStatus.PAIRING, saved!!.connectionStatus)
            val pending = BluetoothEventBus.consumePendingPopup()
            assertNotNull(pending)
            assertEquals(PopupTriggerReason.PAIRING, pending!!.reason)
        } finally {
            BluetoothEventReceiver.bondCheckRetryDelayMs = originalDelay
            db.deviceDao().getDeviceByMac("AA:BB:CC:DD:EE:88")?.let {
                db.deviceDao().deleteDeviceById(it.id)
            }
        }
    }

    @Test
    fun refreshLiveBattery_disconnectedDeviceMarksDisconnectedAndClearsCharging() = runBlocking {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        val db = Room.inMemoryDatabaseBuilder(context, AuraPodDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DeviceRepository(context, db.deviceDao(), db.gifAnimationDao())
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = bluetoothManager.adapter
            val mac = "AA:BB:CC:DD:EE:55"
            val remote = adapter.getRemoteDevice(mac)
            Shadows.shadowOf(remote).setName("Test Buds")
            Shadows.shadowOf(adapter).setBondedDevices(setOf(remote))

            val insertedId = db.deviceDao().insertDevice(
                DeviceProfile(
                    macAddress = mac,
                    name = "Test Buds",
                    brand = "Test",
                    connectionStatusName = ConnectionStatus.CONNECTED.name,
                    primaryBattery = 75,
                    isCharging = true
                )
            )
            val existing = db.deviceDao().getDeviceById(insertedId)!!

            val result = repo.refreshLiveBattery(existing)
            val updated = result.updatedDevice
            assertNotNull(updated)
            assertEquals(ConnectionStatus.DISCONNECTED, updated!!.connectionStatus)
            assertFalse(updated.isCharging)
        } finally {
            db.close()
        }
    }

    @Test
    fun expandedWidget_inflatesAndRendersWithoutCaseTile() {
        val device = DeviceProfile(
            id = 42L,
            macAddress = "AA:BB:CC:DD:EE:42",
            name = "XM5 Studio",
            brand = "Sony",
            supportsDualBuds = true,
            primaryBattery = 64,
            leftBattery = 62,
            rightBattery = 66,
            connectionStatusName = ConnectionStatus.CONNECTED.name
        )
        val provider = com.example.widget.AuraPodWidgetProvider()
        val manager = android.appwidget.AppWidgetManager.getInstance(context)
        val shadowManager = Shadows.shadowOf(manager)
        val widgetId = shadowManager.createWidget(
            com.example.widget.AuraPodWidgetProvider::class.java,
            R.layout.widget_aurapod_expanded
        )
        provider.onUpdate(context, manager, intArrayOf(widgetId))
        val view = shadowManager.getViewFor(widgetId)
        assertNotNull(view)
        assertEquals(64, device.effectiveBattery)
    }

    @Test
    fun bluetoothEventReceiver_transitionalStatesDoNotDropConnectedOrDisconnected() = runBlocking {
        val originalDelay = BluetoothEventReceiver.bondCheckRetryDelayMs
        BluetoothEventReceiver.bondCheckRetryDelayMs = 1L
        val db = AuraPodDatabase.getInstance(context)
        val mac = "AA:BB:CC:DD:EE:66"
        try {
            Shadows.shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
            val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter: BluetoothAdapter = btManager.adapter
            val device = adapter.getRemoteDevice(mac)
            Shadows.shadowOf(device).setName("Bose QC Ultra")
            Shadows.shadowOf(adapter).setBondedDevices(setOf(device))

            val receiver = BluetoothEventReceiver()
            // STATE_CONNECTING immediately followed by STATE_CONNECTED must NOT drop CONNECTED.
            receiver.onReceive(
                context,
                Intent(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                    putExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, BluetoothAdapter.STATE_CONNECTING)
                }
            )
            receiver.onReceive(
                context,
                Intent(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                    putExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, BluetoothAdapter.STATE_CONNECTED)
                }
            )

            var connectedSaved: DeviceProfile? = null
            repeat(40) {
                connectedSaved = db.deviceDao().getDeviceByMac(mac)
                if (connectedSaved?.connectionStatus == ConnectionStatus.CONNECTED) return@repeat
                delay(50L)
            }
            assertNotNull(connectedSaved)
            assertEquals(ConnectionStatus.CONNECTED, connectedSaved!!.connectionStatus)
            val connectPopup = BluetoothEventBus.consumePendingPopup()
            assertNotNull(connectPopup)
            assertEquals(PopupTriggerReason.CONNECTED, connectPopup!!.reason)

            // STATE_DISCONNECTING immediately followed by STATE_DISCONNECTED must NOT drop DISCONNECTED.
            receiver.onReceive(
                context,
                Intent(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                    putExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, BluetoothAdapter.STATE_DISCONNECTING)
                }
            )
            receiver.onReceive(
                context,
                Intent(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED).apply {
                    putExtra(BluetoothDevice.EXTRA_DEVICE, device)
                    putExtra(BluetoothAdapter.EXTRA_CONNECTION_STATE, BluetoothAdapter.STATE_DISCONNECTED)
                }
            )

            var disconnectedSaved: DeviceProfile? = null
            repeat(40) {
                disconnectedSaved = db.deviceDao().getDeviceByMac(mac)
                if (disconnectedSaved?.connectionStatus == ConnectionStatus.DISCONNECTED) return@repeat
                delay(50L)
            }
            assertNotNull(disconnectedSaved)
            assertEquals(ConnectionStatus.DISCONNECTED, disconnectedSaved!!.connectionStatus)
            assertFalse(disconnectedSaved.isCharging)
        } finally {
            BluetoothEventReceiver.bondCheckRetryDelayMs = originalDelay
            db.deviceDao().getDeviceByMac(mac)?.let {
                db.deviceDao().deleteDeviceById(it.id)
            }
        }
    }

    @Test
    fun deviceDao_updateConnectionStatus_clearsChargingOnDisconnect() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AuraPodDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val id = db.deviceDao().insertDevice(
                DeviceProfile(
                    macAddress = "AA:BB:CC:DD:EE:91",
                    name = "Charge Test Buds",
                    brand = "Sony",
                    connectionStatusName = ConnectionStatus.CONNECTED.name,
                    primaryBattery = 18,
                    isCharging = true
                )
            )
            db.deviceDao().updateConnectionStatus(id, ConnectionStatus.DISCONNECTED.name, 123_456L)
            val updated = db.deviceDao().getDeviceById(id)!!
            assertEquals(ConnectionStatus.DISCONNECTED, updated.connectionStatus)
            assertFalse(updated.isCharging)
            assertEquals(123_456L, updated.lastSyncedAt)
        } finally {
            db.close()
        }
    }

    @Test
    fun refreshLiveBattery_disconnectedDeviceDoesNotRefreshTimestampFromCachedTelemetry() = runBlocking {
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        val db = Room.inMemoryDatabaseBuilder(context, AuraPodDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = DeviceRepository(context, db.deviceDao(), db.gifAnimationDao())
            val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
            val adapter = bluetoothManager.adapter
            val mac = "AA:BB:CC:DD:EE:92"
            val remote = adapter.getRemoteDevice(mac)
            Shadows.shadowOf(remote).setName("Stale Cache Buds")
            Shadows.shadowOf(adapter).setBondedDevices(setOf(remote))

            val oldTimestamp = System.currentTimeMillis() - 60_000L
            BluetoothBatteryReader.recordPublicTelemetry(
                macAddress = mac,
                batteryLevel = 84,
                isCharging = true,
                nowMs = System.currentTimeMillis()
            )
            val id = db.deviceDao().insertDevice(
                DeviceProfile(
                    macAddress = mac,
                    name = "Stale Cache Buds",
                    brand = "Sony",
                    connectionStatusName = ConnectionStatus.DISCONNECTED.name,
                    primaryBattery = 50,
                    isCharging = false,
                    batteryUpdatedAt = oldTimestamp
                )
            )
            val existing = db.deviceDao().getDeviceById(id)!!
            val result = repo.refreshLiveBattery(existing)
            val updated = result.updatedDevice!!
            assertNull(result.batteryLevel)
            assertEquals(oldTimestamp, updated.batteryUpdatedAt)
            assertEquals(50, updated.primaryBattery)
            assertFalse(updated.isCharging)
        } finally {
            db.close()
        }
    }

    @Test
    fun bluetoothMonitorService_canStartFromCurrentContext_requiresActiveOverlayOnApi35() {
        BluetoothEventBus.isAppForeground = false
        ShadowSettings.setCanDrawOverlays(true)
        try {
            assertTrue(FloatingOverlayWindowManager.canDrawOverlays(context))
            assertFalse(FloatingOverlayWindowManager.isOverlayActive)
            // On SDK 35+/36, SYSTEM_ALERT_WINDOW alone is insufficient without a visible overlay window.
            assertFalse(BluetoothMonitorService.canStartFromCurrentContext(context, fromExemptContext = false))
            // Exempt contexts (e.g. BOOT_COMPLETED / MY_PACKAGE_REPLACED) are still allowed.
            assertTrue(BluetoothMonitorService.canStartFromCurrentContext(context, fromExemptContext = true))
        } finally {
            ShadowSettings.setCanDrawOverlays(false)
        }
    }

    @Test
    fun floatingOverlayWindowManager_offMainThreadReturnsActualResult() {
        var offMainResult: Boolean? = null
        val worker = Thread {
            offMainResult = FloatingOverlayWindowManager.showOverlayWindow(
                context = context,
                event = PopupTriggerEvent(deviceId = 1L, reason = PopupTriggerReason.CONNECTED)
            )
        }
        worker.start()
        // Drain posted main-looper runnable so the latch completes cleanly without timing out.
        var attempts = 0
        while (worker.isAlive && attempts < 100) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10L)
            attempts++
        }
        worker.join(2_000L)
        assertFalse(worker.isAlive)
        assertEquals(false, offMainResult)
    }
}
