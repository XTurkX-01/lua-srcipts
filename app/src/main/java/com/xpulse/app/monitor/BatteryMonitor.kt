package com.xpulse.app.monitor

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.xpulse.app.core.BatteryInfo
import com.xpulse.app.core.MemInfo

class BatteryMonitor(private val ctx: Context) {
    private val bm = ctx.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager

    // (elapsedRealtime, pct) while discharging; used for drain-rate estimate
    private val dischargeLog = ArrayList<Pair<Long, Int>>()

    fun read(): BatteryInfo {
        val i: Intent? = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) (level * 100f / scale).toInt() else bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val plugged = when (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Kablosuz"
            else -> "Yok"
        }
        val temp = i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val tempC = if (temp == null || temp == Int.MIN_VALUE || temp == 0) null else temp / 10f
        val volt = i?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val health = when (i?.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) ?: 0) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "İyi"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Aşırı ısınma"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Bozuk"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Aşırı voltaj"
            BatteryManager.BATTERY_HEALTH_COLD -> "Soğuk"
            else -> "Bilinmiyor"
        }
        var cycles: Int? = null
        if (Build.VERSION.SDK_INT >= 34 && i != null) {
            val c = i.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)
            if (c > 0) cycles = c
        }
        val cur = try {
            val raw = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            if (raw == 0 || raw == Int.MIN_VALUE) null else Math.abs(raw) / 1000
        } catch (e: Exception) {
            null
        }

        val now = SystemClock.elapsedRealtime()
        if (charging) {
            dischargeLog.clear()
        } else if (dischargeLog.isEmpty() || dischargeLog.last().second != pct) {
            dischargeLog.add(Pair(now, pct))
            if (dischargeLog.size > 40) dischargeLog.removeAt(0)
        }
        var drain: Float? = null
        if (dischargeLog.size >= 2) {
            val first = dischargeLog.first()
            val last = dischargeLog.last()
            val hours = (last.first - first.first) / 3_600_000f
            if (hours >= 0.1f && first.second >= last.second) drain = (first.second - last.second) / hours
        }

        return BatteryInfo(
            pct = pct,
            charging = charging,
            plugged = plugged,
            tempC = tempC,
            voltageMv = if (volt > 0) volt else null,
            currentMa = cur,
            health = health,
            cycleCount = cycles,
            powerSave = pm.isPowerSaveMode,
            drainPctPerHour = drain
        )
    }
}

class MemoryMonitor(ctx: Context) {
    private val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager

    fun read(): MemInfo {
        val mi = android.app.ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        val total = mi.totalMem / (1024 * 1024)
        val avail = mi.availMem / (1024 * 1024)
        val used = if (total > 0) 100f * (total - avail) / total else 0f
        return MemInfo(total, avail, used, mi.lowMemory)
    }
}
