package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.bluetooth.BluetoothBatteryReader
import com.example.bluetooth.PopupTriggerReason
import com.example.data.db.AuraPodDatabase
import com.example.data.model.ConnectionStatus
import com.example.data.model.DeviceProfile
import com.example.security.InputSanitizer
import com.example.ui.popup.PopupCardActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class AuraPodWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val LOW_BATTERY_COLOR = 0xFFFB4B5E.toInt()
        private const val DEFAULT_ACCENT_COLOR = 0xFF9D6CFF.toInt()
        private const val STUDIO_WHITE = 0xFFFFFFFF.toInt()
        private const val SLATE_MUTED = 0xFFA69EC2.toInt()

        private val debounceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private val debounceLock = Any()
        private var pendingDebounceJob: Job? = null

        /**
         * Trailing-edge debounce for app-initiated widget updates so rapid slider drags
         * coalesce cleanly and the final value is always delivered to the widget.
         */
        fun requestWidgetUpdate(context: Context, force: Boolean = false) {
            val appContext = context.applicationContext
            if (force) {
                synchronized(debounceLock) {
                    pendingDebounceJob?.cancel()
                    pendingDebounceJob = null
                }
                dispatchUpdateBroadcast(appContext)
                return
            }

            synchronized(debounceLock) {
                pendingDebounceJob?.cancel()
                pendingDebounceJob = debounceScope.launch {
                    delay(350L)
                    dispatchUpdateBroadcast(appContext)
                }
            }
        }

        private fun dispatchUpdateBroadcast(appContext: Context) {
            runCatching {
                val appWidgetManager = AppWidgetManager.getInstance(appContext)
                val ids = appWidgetManager.getAppWidgetIds(
                    ComponentName(appContext, AuraPodWidgetProvider::class.java)
                )
                if (ids.isEmpty()) return

                val intent = Intent(appContext, AuraPodWidgetProvider::class.java).apply {
                    `package` = appContext.packageName
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(intent)
            }
        }

        fun canPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            return runCatching {
                AppWidgetManager.getInstance(context.applicationContext).isRequestPinAppWidgetSupported
            }.getOrDefault(false)
        }

        fun requestPinWidget(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
            return runCatching {
                val manager = AppWidgetManager.getInstance(context.applicationContext)
                if (!manager.isRequestPinAppWidgetSupported) return false
                val provider = ComponentName(context.applicationContext, AuraPodWidgetProvider::class.java)
                manager.requestPinAppWidget(provider, null, null)
            }.getOrDefault(false)
        }
    }

    // Never throttle onUpdate: system-initiated updates (including newly placed widgets) must always render.
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (appWidgetIds.isEmpty()) return
        updateWidgetsAsync(context, appWidgetManager, appWidgetIds)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateWidgetsAsync(context, appWidgetManager, intArrayOf(appWidgetId))
    }

    private fun updateWidgetsAsync(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                withTimeoutOrNull(7_000L) {
                    val dao = AuraPodDatabase.getInstance(appContext).deviceDao()
                    val btPerm = BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)
                    val btEnabled = btPerm && BluetoothBatteryReader.isBluetoothEnabled(appContext)
                    val snapshot = if (btEnabled) {
                        BluetoothBatteryReader.getConnectedProfileSnapshot(appContext)
                    } else {
                        null
                    }
                    val liveConnectedMacs = if (btEnabled) {
                        BluetoothBatteryReader.getBondedAudioDevices(appContext, preloadedSnapshot = snapshot)
                            .filter { it.isConnected }
                            .map { it.macAddress }
                            .toSet()
                    } else if (btPerm) {
                        emptySet()
                    } else {
                        null
                    }
                    val canMarkDisconnected = !btEnabled || snapshot?.coreAudioProfilesCompleted == true
                    val devices = dao.getAllDevicesSnapshot().map { device ->
                        val mac = device.macAddress
                        if (liveConnectedMacs != null && mac != null && device.connectionStatus != ConnectionStatus.PAIRING) {
                            val isLiveConnected = mac in liveConnectedMacs
                            val liveStatus = when {
                                isLiveConnected -> ConnectionStatus.CONNECTED
                                canMarkDisconnected -> ConnectionStatus.DISCONNECTED
                                else -> device.connectionStatus
                            }
                            if (liveStatus != device.connectionStatus) {
                                dao.updateConnectionStatus(device.id, liveStatus.name, System.currentTimeMillis())
                                device.copy(
                                    connectionStatusName = liveStatus.name,
                                    isCharging = if (liveStatus == ConnectionStatus.DISCONNECTED) false else device.isCharging
                                )
                            } else {
                                device
                            }
                        } else {
                            device
                        }
                    }

                    val activeDevice = devices.firstOrNull { it.connectionStatus == ConnectionStatus.CONNECTED }
                        ?: devices.firstOrNull()

                    appWidgetIds.forEach { widgetId ->
                        val options = runCatching { manager.getAppWidgetOptions(widgetId) }.getOrNull()
                        val minHeight = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 110) ?: 110
                        val minWidth = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250) ?: 250
                        val isCompact = minHeight < 95 || minWidth < 190

                        val views = if (isCompact) {
                            buildCompactViews(appContext, activeDevice)
                        } else {
                            buildExpandedViews(appContext, activeDevice)
                        }
                        runCatching { manager.updateAppWidget(widgetId, views) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Prevent widget provider background crashes on transient DB or binder failures.
            } finally {
                runCatching { pendingResult.finish() }
            }
        }
    }

    private fun buildCompactViews(context: Context, device: DeviceProfile?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_aurapod_compact)
        val accent = device?.accentColorArgb?.toInt() ?: DEFAULT_ACCENT_COLOR

        if (device == null) {
            views.setTextViewText(R.id.widget_brand, "BLYNK")
            views.setTextColor(R.id.widget_brand, DEFAULT_ACCENT_COLOR)
            views.setTextViewText(R.id.widget_device_name, context.getString(R.string.widget_no_device))
            views.setTextViewText(R.id.widget_primary_battery, "--")
            views.setTextColor(R.id.widget_primary_battery, SLATE_MUTED)
        } else {
            val safeBrand = InputSanitizer.sanitizeLabel(device.brand, InputSanitizer.MAX_BRAND_LENGTH)
                .ifBlank { "BLYNK" }
            val safeName = InputSanitizer.sanitizeLabel(device.name, InputSanitizer.MAX_NAME_LENGTH)
                .ifBlank { "Headphones" }
            val battery = InputSanitizer.clampBattery(device.effectiveBattery)
            val batteryColor = if (battery != null && battery < device.lowBatteryThreshold) {
                LOW_BATTERY_COLOR
            } else {
                accent
            }
            views.setTextViewText(R.id.widget_brand, safeBrand.uppercase())
            views.setTextColor(R.id.widget_brand, accent)
            views.setTextViewText(R.id.widget_device_name, safeName)
            views.setTextViewText(R.id.widget_primary_battery, battery?.let { "$it%" } ?: "--")
            views.setTextColor(R.id.widget_primary_battery, batteryColor)
        }

        views.setOnClickPendingIntent(R.id.widget_root, createClickPendingIntent(context, device))
        return views
    }

    private fun buildExpandedViews(context: Context, device: DeviceProfile?): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_aurapod_expanded)
        val accent = device?.accentColorArgb?.toInt() ?: DEFAULT_ACCENT_COLOR

        if (device == null) {
            views.setTextViewText(R.id.widget_brand, "BLYNK")
            views.setTextColor(R.id.widget_brand, DEFAULT_ACCENT_COLOR)
            views.setTextViewText(R.id.widget_device_name, context.getString(R.string.widget_no_device))
            views.setTextViewText(R.id.widget_status_pill, "TAP TO SYNC")
            views.setTextColor(R.id.widget_status_pill, SLATE_MUTED)

            views.setViewVisibility(R.id.widget_tile_right, View.GONE)
            views.setTextViewText(R.id.widget_left_label, "CONNECTED BATTERY")
            views.setTextViewText(R.id.widget_left_value, "--")
            views.setTextColor(R.id.widget_left_value, SLATE_MUTED)
        } else {
            val safeBrand = InputSanitizer.sanitizeLabel(device.brand, InputSanitizer.MAX_BRAND_LENGTH)
                .ifBlank { "BLYNK" }
            val safeName = InputSanitizer.sanitizeLabel(device.name, InputSanitizer.MAX_NAME_LENGTH)
                .ifBlank { "Headphones" }
            views.setTextViewText(R.id.widget_brand, safeBrand.uppercase())
            views.setTextColor(R.id.widget_brand, accent)
            views.setTextViewText(R.id.widget_device_name, safeName)

            val statusText = when (device.connectionStatus) {
                ConnectionStatus.CONNECTED -> "CONNECTED"
                ConnectionStatus.PAIRING -> "PAIRED"
                ConnectionStatus.DISCONNECTED -> "STANDBY"
            }
            val statusColor = if (device.connectionStatus == ConnectionStatus.DISCONNECTED) SLATE_MUTED else accent
            views.setTextViewText(R.id.widget_status_pill, statusText)
            views.setTextColor(R.id.widget_status_pill, statusColor)

            if (device.hasSplitCellTelemetry) {
                val left = InputSanitizer.clampBattery(device.leftBattery)
                val right = InputSanitizer.clampBattery(device.rightBattery)

                views.setViewVisibility(R.id.widget_tile_right, if (right != null) View.VISIBLE else View.GONE)

                views.setTextViewText(R.id.widget_left_label, if (left != null) "LEFT" else "BATTERY")
                views.setTextViewText(R.id.widget_left_value, (left ?: device.effectiveBattery)?.let { "$it%" } ?: "--")
                views.setTextColor(R.id.widget_left_value, valueColor(left ?: device.effectiveBattery, device.lowBatteryThreshold, accent))

                if (right != null) {
                    views.setTextViewText(R.id.widget_right_label, "RIGHT")
                    views.setTextViewText(R.id.widget_right_value, "$right%")
                    views.setTextColor(R.id.widget_right_value, valueColor(right, device.lowBatteryThreshold, accent))
                }
            } else {
                views.setViewVisibility(R.id.widget_tile_right, View.GONE)
                val primary = InputSanitizer.clampBattery(device.effectiveBattery)
                views.setTextViewText(R.id.widget_left_label, device.singleConnectedBatteryLabel)
                views.setTextViewText(R.id.widget_left_value, primary?.let { "$it%" } ?: "--")
                views.setTextColor(R.id.widget_left_value, valueColor(primary, device.lowBatteryThreshold, accent))
            }
        }

        views.setOnClickPendingIntent(R.id.widget_root, createClickPendingIntent(context, device))
        return views
    }

    private fun valueColor(level: Int?, threshold: Int, normalColor: Int): Int = when {
        level == null -> SLATE_MUTED
        level < threshold -> LOW_BATTERY_COLOR
        else -> normalColor
    }

    private fun createClickPendingIntent(context: Context, device: DeviceProfile?): PendingIntent {
        val intent = if (device != null) {
            val tapReason = when (device.connectionStatus) {
                ConnectionStatus.CONNECTED -> PopupTriggerReason.CONNECTED
                ConnectionStatus.PAIRING -> PopupTriggerReason.PAIRING
                ConnectionStatus.DISCONNECTED -> PopupTriggerReason.DISCONNECTED
            }
            PopupCardActivity.createIntent(
                context = context,
                deviceId = device.id,
                reason = tapReason
            )
        } else {
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
            }
        }
        val safeCode = (((device?.id ?: 0L) and 0x7FFF).toInt()) + 500
        return PendingIntent.getActivity(
            context,
            safeCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
