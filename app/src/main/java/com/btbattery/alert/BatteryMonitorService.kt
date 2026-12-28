package com.btbattery.alert

import android.Manifest
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class BatteryMonitorService : Service() {

    private var receiverRegistered = false

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action ?: return
            val device = extractBluetoothDevice(intent) ?: return
            val mac = device.address ?: return
            val name = safeDeviceName(device)
            val threshold = Prefs.getEffectiveThreshold(context, mac)

            when (action) {
                ACTION_BATTERY_LEVEL_CHANGED -> {
                    val level = intent.getIntExtra(EXTRA_BATTERY_LEVEL, -1)
                    if (level in 0..100) {
                        val shouldNotify = DeviceBatteryStore.updateBattery(mac, name, level, threshold)
                        if (shouldNotify) {
                            NotificationHelper.postLowBatteryNotification(context, name, mac, level)
                        }
                        updateServiceNotification()
                    }
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    val level = getBatteryLevelReflection(device).takeIf { it in 0..100 }
                    val shouldNotify = DeviceBatteryStore.onConnected(mac, name, level, threshold)
                    if (shouldNotify && level != null) {
                        NotificationHelper.postLowBatteryNotification(context, name, mac, level)
                    }
                    updateServiceNotification()
                }

                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    DeviceBatteryStore.onDisconnected(mac, name)
                    updateServiceNotification()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        NotificationHelper.ensureChannels(this)

        if (!hasBluetoothConnectPermission(this)) {
            DeviceBatteryStore.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = NotificationHelper.buildServiceNotification(
            this,
            DeviceBatteryStore.connectedCount()
        )
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NotificationHelper.SERVICE_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
            }
        } catch (_: SecurityException) {
            DeviceBatteryStore.setServiceRunning(false)
            stopSelf()
            return START_NOT_STICKY
        }

        DeviceBatteryStore.setServiceRunning(true)
        registerBluetoothReceiver()
        seedConnectedDevices()
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterBluetoothReceiver()
        DeviceBatteryStore.setServiceRunning(false)
        super.onDestroy()
    }

    private fun registerBluetoothReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_BATTERY_LEVEL_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(bluetoothReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(bluetoothReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun unregisterBluetoothReceiver() {
        if (!receiverRegistered) return
        try {
            unregisterReceiver(bluetoothReceiver)
        } catch (_: IllegalArgumentException) {
            // Already unregistered.
        }
        receiverRegistered = false
    }

    private fun seedConnectedDevices() {
        if (!hasBluetoothConnectPermission(this)) return
        val btManager = getSystemService(BluetoothManager::class.java) ?: return
        val adapter = btManager.adapter ?: return
        val bonded = try {
            adapter.bondedDevices
        } catch (_: SecurityException) {
            null
        } ?: return

        for (device in bonded) {
            if (isDeviceConnectedReflection(device)) {
                val mac = device.address ?: continue
                val name = safeDeviceName(device)
                val threshold = Prefs.getEffectiveThreshold(this, mac)
                val level = getBatteryLevelReflection(device).takeIf { it in 0..100 }
                val shouldNotify = DeviceBatteryStore.onConnected(mac, name, level, threshold)
                if (shouldNotify && level != null) {
                    NotificationHelper.postLowBatteryNotification(this, name, mac, level)
                }
            }
        }
        updateServiceNotification()
    }

    private fun updateServiceNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationHelper.buildServiceNotification(
            this,
            DeviceBatteryStore.connectedCount()
        )
        try {
            manager.notify(NotificationHelper.SERVICE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Ignore if notification permission is missing.
        }
    }

    private fun safeDeviceName(device: BluetoothDevice): String {
        return try {
            device.name?.takeIf { it.isNotBlank() } ?: device.address
        } catch (_: SecurityException) {
            device.address
        }
    }

    private fun extractBluetoothDevice(intent: Intent): BluetoothDevice? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
    }

    private fun getBatteryLevelReflection(device: BluetoothDevice): Int {
        return try {
            val method = device.javaClass.getMethod("getBatteryLevel")
            (method.invoke(device) as? Int) ?: -1
        } catch (_: Exception) {
            -1
        }
    }

    private fun isDeviceConnectedReflection(device: BluetoothDevice): Boolean {
        return try {
            val method = device.javaClass.getMethod("isConnected")
            (method.invoke(device) as? Boolean) ?: false
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        const val ACTION_BATTERY_LEVEL_CHANGED =
            "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        const val EXTRA_BATTERY_LEVEL =
            "android.bluetooth.device.extra.BATTERY_LEVEL"

        fun hasBluetoothConnectPermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
                    PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        }

        fun start(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, BatteryMonitorService::class.java)
            context.stopService(intent)
        }
    }
}
