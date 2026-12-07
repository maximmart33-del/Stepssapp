package com.bluesteps.pedometer

import android.content.Context

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("bluesteps_prefs", Context.MODE_PRIVATE)

    var dailyGoal: Int
        get() = prefs.getInt("daily_goal", 10000).coerceIn(500, 100000)
        set(value) = prefs.edit().putInt("daily_goal", value.coerceIn(500, 100000)).apply()

    var showLockNotification: Boolean
        get() = prefs.getBoolean("show_lock_notif", true)
        set(value) = prefs.edit().putBoolean("show_lock_notif", value).apply()

    var lastSensorTotal: Float
        get() = prefs.getFloat("last_sensor_total", -1f)
        set(value) = prefs.edit().putFloat("last_sensor_total", value).apply()

    var lastSensorDate: String
        get() = prefs.getString("last_sensor_date", "") ?: ""
        set(value) = prefs.edit().putString("last_sensor_date", value).apply()
}
