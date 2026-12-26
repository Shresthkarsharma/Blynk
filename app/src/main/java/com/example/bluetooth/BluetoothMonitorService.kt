package com.example.bluetooth

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.popup.FloatingOverlayWindowManager

/**
 * Lightweight connectedDevice foreground service that keeps a dynamic BluetoothEventReceiver
 * registered while the user is on the Home Screen or inside other apps, bypassing Android 8+
 * implicit broadcast limits for A2DP, HFP, and BATTERY_LEVEL_CHANGED events.
 */
class BluetoothMonitorService : Service() {

    private val standardReceiver = BluetoothEventReceiver()
    private val vendorReceiver = BluetoothEventReceiver()
    private var standardReceiverRegistered = false
    private var vendorReceiverRegistered = false

    override fun onCreate() {
        super.onCreate()
        if (BluetoothBatteryReader.hasBluetoothConnectPermission(this)) {
            startSilentForeground()
            registerReceiverSafely()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (!BluetoothBatteryReader.hasBluetoothConnectPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startSilentForeground()
        registerReceiverSafely()
        return START_STICKY
    }

    override fun onDestroy() {
        if (standardReceiverRegistered) {
            runCatching { unregisterReceiver(standardReceiver) }
            standardReceiverRegistered = false
        }
        if (vendorReceiverRegistered) {
            runCatching { unregisterReceiver(vendorReceiver) }
            vendorReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerReceiverSafely() {
        // Bluetooth system broadcasts originate from com.android.bluetooth (UID 1002), which requires
        // RECEIVER_EXPORTED on Android 13–16 for dynamic receivers; BluetoothEventReceiver independently
        // verifies bonded devices and live system profile state.
        if (!standardReceiverRegistered) {
            standardReceiverRegistered = runCatching {
                ContextCompat.registerReceiver(
                    this,
                    standardReceiver,
                    BluetoothEventReceiver.createStandardIntentFilter(),
                    ContextCompat.RECEIVER_EXPORTED
                )
                true
            }.getOrDefault(false)
        }
        if (!vendorReceiverRegistered) {
            vendorReceiverRegistered = runCatching {
                ContextCompat.registerReceiver(
                    this,
                    vendorReceiver,
                    BluetoothEventReceiver.createVendorHeadsetIntentFilter(),
                    ContextCompat.RECEIVER_EXPORTED
                )
                true
            }.getOrDefault(false)
        }
    }

    private fun startSilentForeground() {
        val channelId = CHANNEL_ID
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            if (nm != null && nm.getNotificationChannel(channelId) == null) {
                val channel = NotificationChannel(
                    channelId,
                    "Bluetooth Popup Listener",
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = "Keeps floating Bluetooth popup cards ready on your Home Screen and over other apps."
                    setShowBadge(false)
                    enableLights(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }

        val launchIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_SKIP_SPLASH, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_blynk)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Ready for Bluetooth popup cards")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setSilent(true)
            .setOngoing(true)
            .setContentIntent(launchIntent)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            stopSelf()
        }
    }

    companion object {
        private const val CHANNEL_ID = "blynk_bt_monitor"
        private const val NOTIFICATION_ID = 4107

        fun canStartFromCurrentContext(context: Context, fromExemptContext: Boolean = false): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
            if (fromExemptContext || BluetoothEventBus.isAppForeground) return true
            val canDraw = FloatingOverlayWindowManager.canDrawOverlays(context)
            // From Android 15 (API 35) up, SYSTEM_ALERT_WINDOW only exempts background FGS starts
            // when the app also currently has a visible overlay window.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                return canDraw && FloatingOverlayWindowManager.isOverlayActive
            }
            return canDraw
        }

        fun ensureRunning(context: Context, fromExemptContext: Boolean = false): Boolean {
            val appContext = context.applicationContext
            if (!BluetoothBatteryReader.hasBluetoothConnectPermission(appContext)) return false
            if (!canStartFromCurrentContext(appContext, fromExemptContext)) return false
            val intent = Intent(appContext, BluetoothMonitorService::class.java)
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(appContext, intent)
                } else {
                    appContext.startService(intent)
                }
                true
            } catch (_: SecurityException) {
                false
            } catch (_: IllegalStateException) {
                // Covers ForegroundServiceStartNotAllowedException (API 31+) safely on API 24+.
                false
            }
        }
    }
}
