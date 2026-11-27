package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP

@Composable
fun PerformanceScreen(hub: MonitorHub) {
    val snap by hub.snapshot.collectAsStateWithLifecycle()
    val hist by hub.history.collectAsStateWithLifecycle()
    val p = hub.prefs

    ScreenColumn("Performance", "CPU · GPU · Termal · Pil") {
        val s = snap
        if (s == null) { XCard("Durum") { Note("İlk ölçüm bekleniyor…") }; return@ScreenColumn }

        // ---- CPU Monitor ----
        XCard("CPU Monitor", hint = "Ölçülen: X-PULSE sürecinin CPU süresi (gerçek). Sistem yükü ve çekirdek frekansı yalnızca Android izin veriyorsa.") {
            KV("Çekirdek / mimari", "${s.cpu.cores} · ${s.cpu.abi}")
            KV("X-PULSE CPU", s.cpu.selfCpuPct?.let { "%.1f %%".format(it) } ?: "—")
            if (s.cpu.systemLoadPct != null) {
                KV("Sistem CPU yükü", "%.0f %%".format(s.cpu.systemLoadPct))
                LineChart(hist.map { it.cpu.systemLoadPct }, minY = 0f, maxY = 100f, unit = "%")
            } else {
                Unavailable("Sistem geneli CPU yükü. Android 8+ /proc/stat okumasını uygulamalara kapattı; bu cihazda da kapalı.")
                LineChart(hist.map { it.cpu.selfCpuPct }, minY = 0f, unit = "%")
                Note("Grafik: yalnızca X-PULSE'ın kendi CPU kullanımı.")
            }
            val freqs = s.cpu.coreFreqMhz
            if (freqs.any { it != null }) {
                KV("Çekirdek frekansları (MHz)", freqs.joinToString(" · ") { it?.toString() ?: "—" })
            } else {
                Unavailable("Çekirdek frekansları (sysfs erişimi kapalı).")
            }
        }

        // ---- GPU Monitor ----
        XCard("GPU Monitor", hint = "Ölçülen: GPU modeli (OpenGL), ekran yenileme hızı; yük yalnızca okunabilir bir sayaç varsa.") {
            KV("GPU", s.gpu.renderer ?: "okunamadı")
            KV("Üretici", s.gpu.vendor ?: "okunamadı")
            KV("Ekran yenileme", s.gpu.refreshHz?.let { "%.0f Hz".format(it) } ?: "—")
            if (s.gpu.busyPct != null) KV("GPU yükü", "%.0f %%".format(s.gpu.busyPct)) else Unavailable(s.gpu.note)
        }

        // ---- Thermal Guard ----
        XCard("Thermal Guard", hint = "Ölçülen: Android termal durumu, termal pay (headroom), pil sıcaklığı ve okunabilen sensör bölgeleri. X-PULSE termal korumayı değiştirmez.") {
            val temp = s.battery.tempC ?: s.thermal.batteryTempC
            KV("Android termal durumu", s.thermal.statusName, if (s.thermal.status >= 3) XP.Crit else if (s.thermal.status >= 2) XP.Warn else XP.Ok)
            val h = s.thermal.headroom
            if (h != null) {
                KV("Termal pay (10 sn tahmini)", "%.2f".format(h), if (h >= 1f) XP.Crit else if (h >= 0.85f) XP.Warn else XP.Ok)
                Note("1.0 = kısıtlama eşiği. Oyun sırasında 0.85 üstü = yakında yavaşlama.")
            } else {
                Unavailable("Termal pay (bu cihaz / Android sürümü sağlamıyor).")
            }
            KV("Pil sıcaklığı", temp?.let { "%.1f °C".format(it) } ?: "—", tempColor(temp, p.tempWarnC, p.tempCritC))
            KV("Uyarı / kritik eşik", "${p.tempWarnC.toInt()} / ${p.tempCritC.toInt()} °C")
            LineChart(hist.map { it.battery.tempC }, minY = 20f, maxY = 50f, unit = "°C")
            if (s.thermal.zones.isEmpty()) {
                Unavailable("Sensör bölgeleri (/sys/class/thermal) okunamıyor.")
            } else {
                s.thermal.zones.forEach { (n, c) -> KV(n, "%.1f °C".format(c), tempColor(c, 45f, 55f)) }
            }
        }

        // ---- Battery Insight ----
        XCard("Battery Insight", hint = "Ölçülen: BatteryManager değerleri. Kalan süre, son ölçümlerden yapılan tahmindir.") {
            val b = s.battery
            KV("Seviye", "%${b.pct}" + if (b.charging) " (şarj oluyor · ${b.plugged})" else "")
            KV("Sağlık", b.health)
            KV("Voltaj", b.voltageMv?.let { "$it mV" } ?: "—")
            if (b.currentMa != null) {
                KV("Anlık akım", "${b.currentMa} mA")
            } else {
                Unavailable("Anlık akım (cihaz bildirmiyor).")
            }
            if (b.cycleCount != null) KV("Şarj döngüsü", "${b.cycleCount}") else Unavailable("Şarj döngüsü (Android 14+ ve cihaz desteği gerekir).")
            KV("Pil tasarrufu", if (b.powerSave) "açık" else "kapalı")
            val d = b.drainPctPerHour
            if (!b.charging && d != null && d > 0.5f) {
                KV("Tüketim (tahmin)", "%.1f %%/sa".format(d))
                KV("Kalan süre (tahmin)", "%.1f sa".format(b.pct / d))
            } else if (!b.charging) {
                Note("Tüketim tahmini için birkaç dakika veri ve en az birkaç % düşüş gerekir.")
            }
            LineChart(hist.map { it.battery.pct.toFloat() }, minY = 0f, maxY = 100f, unit = "%", height = 60.dp)
        }

        // ---- RAM ----
        XCard("Bellek", hint = "Ölçülen: ActivityManager.getMemoryInfo") {
            KV("Toplam", "${s.mem.totalMb} MB")
            KV("Boş", "${s.mem.availMb} MB")
            KV("Kullanım", "%.0f %%".format(s.mem.usedPct), if (s.mem.lowMemory) XP.Crit else XP.Text)
            if (s.mem.lowMemory) Note("Android düşük bellek modunda: arka plan uygulamaları kapatılabilir.")
            LineChart(hist.map { it.mem.usedPct }, minY = 0f, maxY = 100f, unit = "%", height = 60.dp)
        }
    }
}
