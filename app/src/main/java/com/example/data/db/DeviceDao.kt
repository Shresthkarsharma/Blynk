package com.example.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.DeviceProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface DeviceDao {

    @Query(
        """
        SELECT * FROM device_profiles
        ORDER BY
            CASE connectionStatusName
                WHEN 'CONNECTED' THEN 0
                WHEN 'PAIRING' THEN 1
                ELSE 2
            END ASC,
            lastSyncedAt DESC
        """
    )
    fun observeAllDevices(): Flow<List<DeviceProfile>>

    @Query("SELECT * FROM device_profiles WHERE id = :id LIMIT 1")
    fun observeDeviceById(id: Long): Flow<DeviceProfile?>

    @Query("SELECT * FROM device_profiles ORDER BY lastSyncedAt DESC")
    suspend fun getAllDevicesSnapshot(): List<DeviceProfile>

    @Query("SELECT * FROM device_profiles WHERE id = :id LIMIT 1")
    suspend fun getDeviceById(id: Long): DeviceProfile?

    @Query("SELECT * FROM device_profiles WHERE macAddress = :mac LIMIT 1")
    suspend fun getDeviceByMac(mac: String): DeviceProfile?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertDeviceIgnore(device: DeviceProfile): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDevice(device: DeviceProfile): Long

    @Update
    suspend fun updateDevice(device: DeviceProfile)

    @Query("DELETE FROM device_profiles WHERE id = :id")
    suspend fun deleteDeviceById(id: Long)

    @Query(
        """
        UPDATE device_profiles
        SET accentColorArgb = :accentArgb,
            glowIntensity = :glowIntensity,
            cardLookName = :cardLookName
        WHERE id = :id
        """
    )
    suspend fun updateDeviceTheme(
        id: Long,
        accentArgb: Long,
        glowIntensity: Float,
        cardLookName: String
    )

    @Query("UPDATE device_profiles SET customPhotoUri = :customPhotoUri WHERE id = :id")
    suspend fun updateDeviceMedia(id: Long, customPhotoUri: String?)

    @Query("UPDATE device_profiles SET customPhotoUri = NULL WHERE customPhotoUri = :mediaUri")
    suspend fun clearMediaUriReferences(mediaUri: String)

    @Query(
        """
        UPDATE device_profiles
        SET lowBatteryAlertsEnabled = :enabled,
            lowBatteryThreshold = :threshold,
            lowBatteryAlertDispatched = 0
        WHERE id = :id
        """
    )
    suspend fun updateAlertSettings(id: Long, enabled: Boolean, threshold: Int)

    @Query("UPDATE device_profiles SET lowBatteryAlertDispatched = :dispatched WHERE id = :id")
    suspend fun updateLowBatteryAlertDispatched(id: Long, dispatched: Boolean)

    @Query("UPDATE device_profiles SET autoPopupEnabled = :enabled WHERE id = :id")
    suspend fun updateAutoPopupEnabled(id: Long, enabled: Boolean)

    @Query("SELECT * FROM device_profiles WHERE macAddress IS NULL AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) LIMIT 1")
    suspend fun findUnboundDeviceByName(name: String): DeviceProfile?

    @Query("UPDATE device_profiles SET macAddress = :macAddress WHERE id = :id AND macAddress IS NULL")
    suspend fun bindMacToDevice(id: Long, macAddress: String)

    @Query("UPDATE device_profiles SET macAddress = NULL WHERE id = :id")
    suspend fun clearMacAddress(id: Long)

    @Transaction
    suspend fun saveDeviceSafely(device: DeviceProfile): Long {
        val mac = device.macAddress
        val existingByMac = mac?.let { getDeviceByMac(it) }
        val resolvedId = when {
            device.id > 0L -> device.id
            existingByMac != null -> existingByMac.id
            else -> 0L
        }
        if (resolvedId > 0L && existingByMac != null && existingByMac.id != resolvedId) {
            clearMacAddress(existingByMac.id)
        }
        val toSave = device.copy(id = resolvedId)
        return if (toSave.id == 0L) {
            insertDevice(toSave)
        } else {
            updateDevice(toSave)
            toSave.id
        }
    }

    @Query(
        """
        UPDATE device_profiles
        SET name = :name,
            connectionStatusName = :connectionStatusName,
            primaryBattery = :primaryBattery,
            leftBattery = :leftBattery,
            rightBattery = :rightBattery,
            caseBattery = :caseBattery,
            isCharging = :isCharging,
            lowBatteryAlertDispatched = :lowBatteryAlertDispatched,
            lastSyncedAt = :lastSyncedAt,
            batteryUpdatedAt = :batteryUpdatedAt
        WHERE id = :id
        """
    )
    suspend fun updateBluetoothTelemetry(
        id: Long,
        name: String,
        connectionStatusName: String,
        primaryBattery: Int?,
        leftBattery: Int?,
        rightBattery: Int?,
        caseBattery: Int?,
        isCharging: Boolean,
        lowBatteryAlertDispatched: Boolean,
        lastSyncedAt: Long,
        batteryUpdatedAt: Long?
    )

    @Query(
        """
        UPDATE device_profiles
        SET connectionStatusName = :connectionStatusName,
            isCharging = CASE WHEN :connectionStatusName = 'DISCONNECTED' THEN 0 ELSE isCharging END,
            lastSyncedAt = :lastSyncedAt
        WHERE id = :id
        """
    )
    suspend fun updateConnectionStatus(id: Long, connectionStatusName: String, lastSyncedAt: Long)

    @Transaction
    suspend fun upsertBluetoothDevice(
        macAddress: String,
        newProfileBuilder: () -> DeviceProfile,
        resolvedNameFor: (DeviceProfile) -> String,
        connectionStatusName: String,
        primaryBattery: Int?,
        leftBattery: Int?,
        rightBattery: Int?,
        caseBattery: Int?,
        isCharging: Boolean? = null,
        batteryUpdatedAtMs: Long? = null,
        nowMs: Long
    ): DeviceProfile {
        val existing = getDeviceByMac(macAddress)
        if (existing != null) {
            return applyTelemetryUpdate(
                existing = existing,
                name = resolvedNameFor(existing),
                connectionStatusName = connectionStatusName,
                primaryBattery = primaryBattery,
                leftBattery = leftBattery,
                rightBattery = rightBattery,
                caseBattery = caseBattery,
                isCharging = isCharging,
                batteryUpdatedAtMs = batteryUpdatedAtMs,
                nowMs = nowMs
            )
        }

        val candidate = newProfileBuilder()
        val insertedId = insertDeviceIgnore(candidate)
        if (insertedId != -1L) {
            return candidate.copy(id = insertedId)
        }

        val racedExisting = getDeviceByMac(macAddress) ?: return candidate
        return applyTelemetryUpdate(
            existing = racedExisting,
            name = resolvedNameFor(racedExisting),
            connectionStatusName = connectionStatusName,
            primaryBattery = primaryBattery,
            leftBattery = leftBattery,
            rightBattery = rightBattery,
            caseBattery = caseBattery,
            isCharging = isCharging,
            batteryUpdatedAtMs = batteryUpdatedAtMs,
            nowMs = nowMs
        )
    }

    private suspend fun applyTelemetryUpdate(
        existing: DeviceProfile,
        name: String,
        connectionStatusName: String,
        primaryBattery: Int?,
        leftBattery: Int?,
        rightBattery: Int?,
        caseBattery: Int?,
        isCharging: Boolean?,
        batteryUpdatedAtMs: Long?,
        nowMs: Long
    ): DeviceProfile {
        val hasFreshBattery = primaryBattery != null || leftBattery != null || rightBattery != null || caseBattery != null
        val resolvedPrimary = primaryBattery ?: existing.primaryBattery
        val isLegacyMirroredSingle = primaryBattery != null &&
            leftBattery == null &&
            rightBattery == null &&
            caseBattery == null &&
            existing.caseBattery == null &&
            existing.leftBattery != null &&
            existing.leftBattery == existing.rightBattery
        val resolvedLeft = if (isLegacyMirroredSingle) null else (leftBattery ?: existing.leftBattery)
        val resolvedRight = if (isLegacyMirroredSingle) null else (rightBattery ?: existing.rightBattery)
        val resolvedCase = caseBattery ?: existing.caseBattery
        val resolvedCharging = if (connectionStatusName == "DISCONNECTED") {
            false
        } else {
            isCharging ?: existing.isCharging
        }
        val lowest = listOfNotNull(resolvedPrimary, resolvedLeft, resolvedRight).minOrNull()
        val resetAlertFlag = if (lowest != null && lowest >= existing.lowBatteryThreshold + 5) {
            false
        } else {
            existing.lowBatteryAlertDispatched
        }
        val nextBatteryTime = if (hasFreshBattery) (batteryUpdatedAtMs ?: nowMs) else existing.batteryUpdatedAt

        updateBluetoothTelemetry(
            id = existing.id,
            name = name,
            connectionStatusName = connectionStatusName,
            primaryBattery = resolvedPrimary,
            leftBattery = resolvedLeft,
            rightBattery = resolvedRight,
            caseBattery = resolvedCase,
            isCharging = resolvedCharging,
            lowBatteryAlertDispatched = resetAlertFlag,
            lastSyncedAt = nowMs,
            batteryUpdatedAt = nextBatteryTime
        )
        return existing.copy(
            name = name,
            connectionStatusName = connectionStatusName,
            primaryBattery = resolvedPrimary,
            leftBattery = resolvedLeft,
            rightBattery = resolvedRight,
            caseBattery = resolvedCase,
            isCharging = resolvedCharging,
            lowBatteryAlertDispatched = resetAlertFlag,
            lastSyncedAt = nowMs,
            batteryUpdatedAt = nextBatteryTime
        )
    }
}
