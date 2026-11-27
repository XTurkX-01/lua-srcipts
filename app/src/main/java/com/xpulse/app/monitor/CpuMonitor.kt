package com.xpulse.app.monitor

import android.os.Build
import android.os.SystemClock
import com.xpulse.app.core.CpuInfo
import java.io.File

/**
 * Real CPU data only:
 *  - system load from /proc/stat when Android allows it (it normally does NOT for apps on Android 8+)
 *  - X-PULSE's own CPU share from Process.getElapsedCpuTime()
 *  - per-core frequency from sysfs when readable
 */
class CpuMonitor {
    private val cores = Runtime.getRuntime().availableProcessors()
    private var procStatReadable: Boolean? = null
    private var lastTotal = -1L
    private var lastIdle = -1L
    private var lastCpuMs = android.os.Process.getElapsedCpuTime()
    private var lastWall = SystemClock.elapsedRealtime()
    private var lastSelf: Float? = null

    fun read(): CpuInfo {
        val sys = readSystemLoad()
        val self = readSelf()
        val freqs = (0 until cores).map { readFreqMhz(it) }
        val note = buildString {
            if (sys == null) append("Sistem CPU yükü okunamıyor: Android 8+ uygulamalara /proc/stat erişimini kapatıyor. ")
            if (freqs.all { it == null }) append("Çekirdek frekansları okunamıyor (sysfs erişimi kısıtlı). ")
            append("X-PULSE kendi CPU kullanımını gerçek olarak ölçer.")
        }
        return CpuInfo(
            cores = cores,
            abi = Build.SUPPORTED_ABIS.firstOrNull() ?: "?",
            systemLoadPct = sys,
            selfCpuPct = self,
            coreFreqMhz = freqs,
            note = note
        )
    }

    private fun readSystemLoad(): Float? {
        if (procStatReadable == false) return null
        return try {
            val line = File("/proc/stat").bufferedReader().use { it.readLine() }
            val parts = line?.trim()?.split(Regex("\\s+"))
            if (parts == null || parts.size < 8 || parts[0] != "cpu") {
                procStatReadable = false
                null
            } else {
                val v = parts.drop(1).take(8).map { it.toLong() }
                val idle = v[3] + v[4]
                val total = v.sum()
                procStatReadable = true
                val res = if (lastTotal < 0) {
                    null
                } else {
                    val dt = total - lastTotal
                    val di = idle - lastIdle
                    if (dt <= 0) null else (100f * (dt - di) / dt).coerceIn(0f, 100f)
                }
                lastTotal = total
                lastIdle = idle
                res
            }
        } catch (e: Exception) {
            procStatReadable = false
            null
        }
    }

    private fun readSelf(): Float? {
        val nowCpu = android.os.Process.getElapsedCpuTime()
        val nowWall = SystemClock.elapsedRealtime()
        val dw = nowWall - lastWall
        if (dw < 300) return lastSelf
        val pct = (100f * (nowCpu - lastCpuMs) / (dw.toFloat() * cores)).coerceIn(0f, 100f)
        lastCpuMs = nowCpu
        lastWall = nowWall
        lastSelf = pct
        return pct
    }

    private fun readFreqMhz(core: Int): Int? {
        return try {
            val f = File("/sys/devices/system/cpu/cpu$core/cpufreq/scaling_cur_freq")
            if (!f.canRead()) null else f.readText().trim().toLong().let { (it / 1000L).toInt() }
        } catch (e: Exception) {
            null
        }
    }
}
