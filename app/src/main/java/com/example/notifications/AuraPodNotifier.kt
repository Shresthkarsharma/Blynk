package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.bluetooth.PopupTriggerReason
import com.example.data.db.DeviceRepository
import com.example.data.model.DeviceProfile
import com.example.security.InputSanitizer
import com.example.ui.popup.FloatingOverlayWindowManager

/**
 * Evaluates per-device low-battery thresholds and surfaces the floating Low-Battery Popup Card.
 * Marks an alert dispatched ONLY after delivery succeeds, and falls back to a standard system
 * notification whenever the floating overlay cannot be shown (e.g. missing overlay permission
 * or screen off without wake-up).
 */
object AuraPodNotifier {

    const val LOW_BATTERY_CHANNEL_ID = "blynk_low_battery_alerts"
    private const val NOTIFICATION_ID_BASE = 42_000

    fun hasOverlayAlertPermission(context: Context): Boolean =
        FloatingOverlayWindowManager.canDrawOverlays(context)

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeGranted) return false
        return runCatching {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }.getOrDefault(false)
    }

    suspend fun evaluateLowBatteryAndNotify(
        context: Context,
        repository: DeviceRepository,
        device: DeviceProfile
    ): Boolean {
        if (!device.lowBatteryAlertsEnabled) return false
        val lowest = InputSanitizer.clampBattery(device.lowestActiveBattery) ?: return false
        val threshold = InputSanitizer.clampThreshold(device.lowBatteryThreshold)

        if (lowest >= threshold + 5 && device.lowBatteryAlertDispatched) {
            repository.markLowBatteryAlertDispatched(device.id, false)
            cancelLowBatteryNotification(context, device.id)
            return false
        }

        if (lowest < threshold && !device.lowBatteryAlertDispatched && !device.isCharging) {
            val popupShown = FloatingOverlayWindowManager.surfacePopupCard(
                context = context,
                deviceId = device.id,
                reason = PopupTriggerReason.LOW_BATTERY,
                initialDevice = device
            )
            val notified = !popupShown && postLowBatteryNotificationFallback(context, device, lowest)
            if (notified) {
                com.example.bluetooth.BluetoothEventBus.removePending(device.id, PopupTriggerReason.LOW_BATTERY)
            }
            if (popupShown || notified) {
                repository.markLowBatteryAlertDispatched(device.id, true)
                return true
            }
            // Neither overlay nor notification succeeded — leave dispatched=false so future updates retry.
            return false
        }
        return false
    }

    fun postLowBatteryNotificationFallback(
        context: Context,
        device: DeviceProfile,
        batteryPercent: Int
    ): Boolean {
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return false

        val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return false

        ensureLowBatteryChannel(appContext, nm)

        val safeName = InputSanitizer.sanitizeLabel(device.name, InputSanitizer.MAX_NAME_LENGTH)
            .ifBlank { "Bluetooth Audio" }
        val notificationId = notificationIdFor(device.id)

        val contentIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
                putExtra(MainActivity.EXTRA_OPEN_LOW_BATTERY_DEVICE_ID, device.id)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, LOW_BATTERY_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_blynk)
            .setContentTitle("$safeName Low Battery")
            .setContentText("Battery is at $batteryPercent%. Charge soon.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentIntent)
            .build()

        return runCatching {
            nm.notify(notificationId, notification)
            true
        }.getOrDefault(false)
    }

    fun cancelLowBatteryNotification(context: Context, deviceId: Long) {
        val nm = context.applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            ?: return
        runCatching { nm.cancel(notificationIdFor(deviceId)) }
    }

    private fun notificationIdFor(deviceId: Long): Int =
        NOTIFICATION_ID_BASE + ((deviceId and 0x7FFF).toInt())

    private fun ensureLowBatteryChannel(context: Context, nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            nm.getNotificationChannel(LOW_BATTERY_CHANNEL_ID) == null
        ) {
            val channel = NotificationChannel(
                LOW_BATTERY_CHANNEL_ID,
                context.getString(R.string.notif_channel_low_battery),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.notif_channel_low_battery_desc)
                setShowBadge(true)
            }
            nm.createNotificationChannel(channel)
        }
    }
}
