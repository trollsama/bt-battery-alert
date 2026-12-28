package com.btbattery.alert

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        if (!Prefs.isServiceEnabled(context)) return
        if (!BatteryMonitorService.hasBluetoothConnectPermission(context)) return

        try {
            BatteryMonitorService.start(context)
        } catch (_: Exception) {
            // Avoid crashing if background foreground-service start is restricted on boot.
        }
    }
}
