package com.xpulse.app.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences("xpulse", Context.MODE_PRIVATE)

    /** Sampling interval while the app screen is visible. */
    var fgIntervalMs: Long
        get() = sp.getLong("fgInterval", 2_000L)
        set(v) = sp.edit().putLong("fgInterval", v.coerceIn(1_000L, 10_000L)).apply()

    /** Sampling interval in the background (monitor service). Deliberately slow. */
    var bgIntervalMs: Long
        get() = sp.getLong("bgInterval", 10_000L)
        set(v) = sp.edit().putLong("bgInterval", v.coerceIn(5_000L, 60_000L)).apply()

    var tempWarnC: Float
        get() = sp.getFloat("tempWarn", 40f)
        set(v) = sp.edit().putFloat("tempWarn", v.coerceIn(35f, 50f)).apply()

    var tempCritC: Float
        get() = sp.getFloat("tempCrit", 43f)
        set(v) = sp.edit().putFloat("tempCrit", v.coerceIn(38f, 55f)).apply()

    var pingWarnMs: Int
        get() = sp.getInt("pingWarn", 150)
        set(v) = sp.edit().putInt("pingWarn", v.coerceIn(50, 1000)).apply()

    var alertsEnabled: Boolean
        get() = sp.getBoolean("alerts", true)
        set(v) = sp.edit().putBoolean("alerts", v).apply()

    var historyEnabled: Boolean
        get() = sp.getBoolean("history", true)
        set(v) = sp.edit().putBoolean("history", v).apply()

    var robloxPkg: String
        get() = sp.getString("robloxPkg", "com.roblox.client") ?: "com.roblox.client"
        set(v) = sp.edit().putString("robloxPkg", v.trim()).apply()

    /** Package of the music app the user wants watched (empty = any active media session). */
    var musicPkg: String
        get() = sp.getString("musicPkg", "") ?: ""
        set(v) = sp.edit().putString("musicPkg", v.trim()).apply()

    /** Safe Mode: only lowest-frequency, lowest-cost measurements. */
    var safeMode: Boolean
        get() = sp.getBoolean("safe", false)
        set(v) = sp.edit().putBoolean("safe", v).apply()

    var serviceWanted: Boolean
        get() = sp.getBoolean("serviceWanted", false)
        set(v) = sp.edit().putBoolean("serviceWanted", v).apply()
}
