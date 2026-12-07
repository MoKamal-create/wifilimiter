package com.example.wifilimiter

import android.content.Context
import java.time.LocalDate

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("wifi_limiter", Context.MODE_PRIVATE)

    var ssid: String
        get() = sp.getString("ssid", "") ?: ""
        set(v) = sp.edit().putString("ssid", v).apply()

    /** الحد اليومي بالميجابايت */
    var limitMb: Long
        get() = sp.getLong("limitMb", 1024)
        set(v) = sp.edit().putLong("limitMb", v).apply()

    /** 0 = قطع كامل ، 1 = تقليل السرعة (تقريبي) */
    var mode: Int
        get() = sp.getInt("mode", 0)
        set(v) = sp.edit().putInt("mode", v).apply()

    /** الاستهلاك اليومي بالبايت */
    var used: Long
        get() = sp.getLong("used", 0)
        set(v) = sp.edit().putLong("used", v).apply()

    var day: String
        get() = sp.getString("day", "") ?: ""
        set(v) = sp.edit().putString("day", v).apply()

    var reached: Boolean
        get() = sp.getBoolean("reached", false)
        set(v) = sp.edit().putBoolean("reached", v).apply()

    var enabled: Boolean
        get() = sp.getBoolean("enabled", false)
        set(v) = sp.edit().putBoolean("enabled", v).apply()

    /** يصفّر العداد تلقائيًا مع بداية يوم جديد */
    fun rollDay() {
        val today = LocalDate.now().toString()
        if (day != today) {
            day = today
            used = 0
            reached = false
        }
    }

    fun resetToday() {
        used = 0
        reached = false
    }
}
