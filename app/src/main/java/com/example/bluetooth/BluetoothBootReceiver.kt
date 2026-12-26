package com.example.bluetooth

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.widget.AuraPodWidgetProvider

/**
 * Restores widget state and restarts the Bluetooth monitor service after reboot or app update
 * when background foreground-service start is permitted (e.g. overlay permission granted or pre-S).
 */
class BluetoothBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }
        val appContext = context.applicationContext
        AuraPodWidgetProvider.requestWidgetUpdate(appContext, force = true)
        BluetoothMonitorService.ensureRunning(appContext, fromExemptContext = false)
    }
}
