package com.xpulse.app.monitor

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.PackageManager

data class AppUsage(val pkg: String, val label: String, val foregroundMin: Long)

/**
 * Foreground-app detection and per-app foreground time. Needs the user to grant
 * "Usage access" to X-PULSE in Android settings; without it every call reports "unknown".
 */
class UsageMonitor(private val ctx: Context) {
    private val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val resumed = HashMap<String, Boolean>()
    private val lastResumeTs = HashMap<String, Long>()
    private var lastQuery = 0L

    fun hasAccess(): Boolean {
        return try {
            val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            ops.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(),
                ctx.packageName
            ) == AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }

    /** Foreground package, or null when unknown / no access. */
    fun pollForeground(): String? {
        if (!hasAccess()) return null
        return try {
            val now = System.currentTimeMillis()
            // First call looks back 60 min to learn the current foreground app; later calls only read new events.
            val from = if (lastQuery == 0L) now - 60 * 60_000L else lastQuery - 1000L
            val events = usm.queryEvents(from, now)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                val pkg = e.packageName ?: continue
                when (e.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> {
                        resumed[pkg] = true
                        lastResumeTs[pkg] = e.timeStamp
                    }
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> resumed[pkg] = false
                }
            }
            lastQuery = now
            // "" = access granted but no app is currently resumed (home screen / screen off)
            resumed.filter { it.value }.maxByOrNull { lastResumeTs[it.key] ?: 0L }?.key ?: ""
        } catch (e: Exception) {
            null
        }
    }

    /** Top apps by foreground time in the last 24h. Labels fall back to package names when Android hides the app. */
    fun topApps(limit: Int = 10): List<AppUsage> {
        if (!hasAccess()) return emptyList()
        return try {
            val now = System.currentTimeMillis()
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 24 * 3_600_000L, now)
            val pm = ctx.packageManager
            stats.filter { it.totalTimeInForeground > 60_000L }
                .groupBy { it.packageName }
                .map { (pkg, list) -> Pair(pkg, list.sumOf { it.totalTimeInForeground }) }
                .sortedByDescending { it.second }
                .take(limit)
                .map { (pkg, ms) ->
                    val label = try {
                        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                    } catch (e: PackageManager.NameNotFoundException) {
                        pkg
                    }
                    AppUsage(pkg, label, ms / 60_000L)
                }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
