package com.xpulse.app.monitor

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import com.xpulse.app.core.ThermalInfo
import java.io.File

/**
 * Thermal data from public APIs only. Nothing here changes or disables any thermal protection.
 */
class ThermalMonitor(ctx: Context) {
    private val pm = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
    private var lastHeadroomAt = -1L
    private var lastHeadroom: Float? = null
    private var zonePaths: List<Pair<String, File>>? = null

    fun read(batteryTempC: Float?): ThermalInfo {
        val status = try { pm.currentThermalStatus } catch (e: Exception) { 0 }
        val now = SystemClock.elapsedRealtime()
        if (Build.VERSION.SDK_INT >= 30 && (lastHeadroomAt < 0 || now - lastHeadroomAt > 10_000)) {
            lastHeadroomAt = now
            lastHeadroom = try {
                val h = pm.getThermalHeadroom(10)
                if (h.isNaN()) null else h
            } catch (e: Exception) {
                null
            }
        }
        return ThermalInfo(
            status = status,
            statusName = statusName(status),
            headroom = lastHeadroom,
            batteryTempC = batteryTempC,
            zones = readZones()
        )
    }

    private fun readZones(): List<Pair<String, Float>> {
        if (zonePaths == null) {
            val found = ArrayList<Pair<String, File>>()
            try {
                val dirs = File("/sys/class/thermal").listFiles { f -> f.name.startsWith("thermal_zone") }
                dirs?.sortedBy { it.name }?.forEach { d ->
                    val t = File(d, "temp")
                    if (t.canRead()) {
                        val type = try { File(d, "type").readText().trim() } catch (e: Exception) { d.name }
                        found.add(Pair(type, t))
                    }
                }
            } catch (e: Exception) {
                // sysfs not listable
            }
            zonePaths = found.take(12)
        }
        val out = ArrayList<Pair<String, Float>>()
        for ((name, f) in zonePaths!!) {
            try {
                val raw = f.readText().trim().toFloat()
                val c = if (raw > 1000f) raw / 1000f else raw
                if (c in -20f..150f) out.add(Pair(name, c))
            } catch (e: Exception) {
                // skip unreadable zone
            }
        }
        return out
    }

    companion object {
        fun statusName(s: Int): String = when (s) {
            0 -> "Normal"
            1 -> "Hafif"
            2 -> "Orta"
            3 -> "Ciddi"
            4 -> "Kritik"
            5 -> "Acil"
            6 -> "Kapanma"
            else -> "?"
        }
    }
}
