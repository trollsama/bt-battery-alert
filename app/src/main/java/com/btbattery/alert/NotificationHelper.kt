package com.btbattery.alert

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

object NotificationHelper {
    const val CHANNEL_SERVICE = "bt_monitor_service"
    const val CHANNEL_LOW_BATTERY = "low_bt_battery"

    const val SERVICE_NOTIFICATION_ID = 1
    const val TEST_NOTIFICATION_ID = 2

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            "Battery Monitor Service",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Keeps Bluetooth battery monitoring active in the background."
            setShowBadge(false)
        }

        val alertChannel = NotificationChannel(
            CHANNEL_LOW_BATTERY,
            "Low Bluetooth Battery",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts when a connected Bluetooth device drops below your battery threshold."
            enableVibration(true)
        }

        manager.createNotificationChannel(serviceChannel)
        manager.createNotificationChannel(alertChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun mainActivityPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildServiceNotification(context: Context, trackedCount: Int): Notification {
        ensureChannels(context)
        val text = if (trackedCount == 0) {
            "Waiting for Bluetooth devices"
        } else {
            "Monitoring $trackedCount connected device${if (trackedCount == 1) "" else "s"}"
        }
        return Notification.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_battery_alert)
            .setContentTitle("BT Battery Alert")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()
    }

    fun postLowBatteryNotification(
        context: Context,
        deviceName: String,
        mac: String,
        level: Int
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val notification = Notification.Builder(context, CHANNEL_LOW_BATTERY)
            .setSmallIcon(R.drawable.ic_battery_alert)
            .setContentTitle("Low Bluetooth Battery")
            .setContentText("$deviceName is at $level% battery")
            .setAutoCancel(true)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()

        val id = 1000 + ((mac.hashCode() and 0x7FFFFFFF) % 100000)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently.
        }
    }

    fun postTestNotification(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannels(context)

        val notification = Notification.Builder(context, CHANNEL_LOW_BATTERY)
            .setSmallIcon(R.drawable.ic_battery_alert)
            .setContentTitle("Low Bluetooth Battery (Test)")
            .setContentText("Test Headphones is at 15% battery")
            .setAutoCancel(true)
            .setContentIntent(mainActivityPendingIntent(context))
            .build()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return try {
            manager.notify(TEST_NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
