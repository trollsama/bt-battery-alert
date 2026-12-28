package com.btbattery.alert

import android.os.Handler
import android.os.Looper
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

data class DeviceBatteryState(
    val mac: String,
    val name: String,
    val batteryLevel: Int?,
    val connected: Boolean,
    val lastUpdatedMs: Long,
    val notifiedLow: Boolean
)

object DeviceBatteryStore {
    private val devices = ConcurrentHashMap<String, DeviceBatteryState>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    var isServiceRunning: Boolean = false
        private set

    fun setServiceRunning(running: Boolean) {
        isServiceRunning = running
        notifyListeners()
    }

    fun addListener(listener: () -> Unit) {
        listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun snapshot(): List<DeviceBatteryState> =
        devices.values.sortedWith(
            compareByDescending<DeviceBatteryState> { it.connected }
                .thenByDescending { it.lastUpdatedMs }
        )

    fun connectedCount(): Int = devices.values.count { it.connected }

    fun updateBattery(
        mac: String,
        name: String,
        level: Int,
        threshold: Int
    ): Boolean {
        if (level !in 0..100) return false
        val now = System.currentTimeMillis()
        var shouldNotify = false

        devices.compute(mac) { _, existing ->
            val prevNotified = existing?.notifiedLow ?: false
            val nextNotified: Boolean
            if (level < threshold) {
                if (!prevNotified) {
                    shouldNotify = true
                }
                nextNotified = true
            } else if (level > threshold + 5) {
                nextNotified = false
            } else {
                nextNotified = prevNotified
            }

            DeviceBatteryState(
                mac = mac,
                name = name.ifBlank { existing?.name ?: mac },
                batteryLevel = level,
                connected = true,
                lastUpdatedMs = now,
                notifiedLow = nextNotified
            )
        }

        notifyListeners()
        return shouldNotify
    }

    fun onConnected(
        mac: String,
        name: String,
        initialLevel: Int?,
        threshold: Int
    ): Boolean {
        val now = System.currentTimeMillis()
        val validLevel = initialLevel?.takeIf { it in 0..100 }
        var shouldNotify = false

        devices.compute(mac) { _, existing ->
            val nextNotified: Boolean
            if (validLevel != null && validLevel < threshold) {
                shouldNotify = true
                nextNotified = true
            } else {
                nextNotified = false
            }

            DeviceBatteryState(
                mac = mac,
                name = name.ifBlank { existing?.name ?: mac },
                batteryLevel = validLevel ?: existing?.batteryLevel,
                connected = true,
                lastUpdatedMs = now,
                notifiedLow = nextNotified
            )
        }

        notifyListeners()
        return shouldNotify
    }

    fun onDisconnected(mac: String, name: String) {
        val now = System.currentTimeMillis()
        devices.compute(mac) { _, existing ->
            DeviceBatteryState(
                mac = mac,
                name = name.ifBlank { existing?.name ?: mac },
                batteryLevel = existing?.batteryLevel,
                connected = false,
                lastUpdatedMs = now,
                notifiedLow = false
            )
        }
        notifyListeners()
    }

    private fun notifyListeners() {
        mainHandler.post {
            for (listener in listeners) {
                listener()
            }
        }
    }
}
