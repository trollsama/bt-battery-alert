package com.btbattery.alert

import android.content.Context

object Prefs {
    private const val PREFS_NAME = "bt_battery_prefs"
    private const val KEY_THRESHOLD = "low_battery_threshold"
    private const val KEY_DEVICE_THRESHOLD_PREFIX = "device_threshold_"
    private const val KEY_SERVICE_ENABLED = "service_enabled"
    const val DEFAULT_THRESHOLD = 20

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThreshold(context: Context): Int =
        prefs(context).getInt(KEY_THRESHOLD, DEFAULT_THRESHOLD).coerceIn(1, 99)

    fun setThreshold(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_THRESHOLD, value.coerceIn(1, 99)).apply()
    }

    fun getDeviceThreshold(context: Context, mac: String): Int? {
        val sp = prefs(context)
        val key = KEY_DEVICE_THRESHOLD_PREFIX + mac
        return if (sp.contains(key)) sp.getInt(key, DEFAULT_THRESHOLD).coerceIn(1, 99) else null
    }

    fun setDeviceThreshold(context: Context, mac: String, value: Int) {
        prefs(context).edit()
            .putInt(KEY_DEVICE_THRESHOLD_PREFIX + mac, value.coerceIn(1, 99))
            .apply()
    }

    fun clearDeviceThreshold(context: Context, mac: String) {
        prefs(context).edit()
            .remove(KEY_DEVICE_THRESHOLD_PREFIX + mac)
            .apply()
    }

    fun getEffectiveThreshold(context: Context, mac: String): Int =
        getDeviceThreshold(context, mac) ?: getThreshold(context)

    fun isServiceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SERVICE_ENABLED, false)

    fun setServiceEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
    }
}
