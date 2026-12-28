package com.btbattery.alert

import android.content.Context

object Prefs {
    private const val PREFS_NAME = "bt_battery_prefs"
    private const val KEY_THRESHOLD = "low_battery_threshold"
    private const val KEY_SERVICE_ENABLED = "service_enabled"
    const val DEFAULT_THRESHOLD = 20

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThreshold(context: Context): Int =
        prefs(context).getInt(KEY_THRESHOLD, DEFAULT_THRESHOLD).coerceIn(1, 99)

    fun setThreshold(context: Context, value: Int) {
        prefs(context).edit().putInt(KEY_THRESHOLD, value.coerceIn(1, 99)).apply()
    }

    fun isServiceEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SERVICE_ENABLED, false)

    fun setServiceEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_SERVICE_ENABLED, enabled).apply()
    }
}
