package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.core.Snapshot
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP

/** Overall verdict used by the Home pill. Pure function of the latest snapshot and the user's thresholds. */
private fun verdict(s: Snapshot, warn: Float, crit: Float, ping: Int): Pair<String, androidx.compose.ui.graphics.Color> {
    val t = s.battery.tempC ?: s.thermal.batteryTempC
    return when {
        (t != null && t >= crit) || s.thermal.status >= 4 -> Pair("KRİTİK", XP.Crit)
        (t != null && t >= warn) || s.thermal.status >= 2 || s.mem.lowMemory ||
            (s.net.vpnActive && (s.net.latencyMedianMs ?: 0f) >= ping) ||
            (!s.battery.charging && s.battery.pct <= 15) -> Pair("DİKKAT", XP.Warn)
        else -> Pair("İYİ", XP.Ok)
    }
}

@Composable
fun HomeScreen(hub: MonitorHub, go: (Int) -> Unit) {
    val snap by hub.snapshot.collectAsStateWithLifecycle()
    val alerts by hub.alertLog.collectAsStateWithLifecycle()
    val diag by hub.diagnosis.collectAsStateWithLifecycle()
    val p = hub.prefs

    ScreenColumn("Home", "Genel sistem durumu") {
        val s = snap
        if (s == null) {
            XCard("Durum") { Note("İlk ölçüm bekleniyor…") }
            return@ScreenColumn
        }
        val (vText, vColor) = verdict(s, p.tempWarnC, p.tempCritC, p.pingWarnMs)
        val temp = s.battery.tempC ?: s.thermal.batteryTempC
        val cpuValue = s.cpu.systemLoadPct ?: s.cpu.selfCpuPct

        XCard("Sistem") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(vText, vColor)
                Spacer(Modifier.width(10.dp))
                Text2("Termal: ${s.thermal.statusName} · RAM %${"%.0f".format(s.mem.usedPct)}")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Gauge(if (s.cpu.systemLoadPct != null) "CPU" else "CPU (X-PULSE)", cpuValue, 100f, "%", XP.Red, size = 76.dp)
                Gauge("GPU", s.gpu.busyPct, 100f, "%", XP.Red, size = 76.dp)
                Gauge("RAM", s.mem.usedPct, 100f, "%", XP.Warn, size = 76.dp)
                Gauge("Sıcaklık", temp, 60f, "°C", tempColor(temp, p.tempWarnC, p.tempCritC), size = 76.dp)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Gauge("Pil", s.battery.pct.toFloat(), 100f, "%", if (s.battery.pct <= 15) XP.Crit else XP.Ok, size = 76.dp)
                Gauge("Ping", s.net.latencyMedianMs, 300f, "ms", if ((s.net.latencyMedianMs ?: 0f) >= p.pingWarnMs) XP.Warn else XP.Ok, size = 76.dp)
            }
            if (s.cpu.systemLoadPct == null) Unavailable("Sistem CPU yükü Android tarafından uygulamalara kapalı; CPU göstergesi X-PULSE'ın kendi kullanımıdır.")
            if (s.gpu.busyPct == null) Unavailable("GPU yük yüzdesi root olmadan okunamıyor (model: ${s.gpu.renderer ?: "bilinmiyor"}).")
        }

        XCard("VPN") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(if (s.net.vpnActive) "VPN AÇIK" else "VPN KAPALI", if (s.net.vpnActive) XP.Ok else XP.TextDim)
                Spacer(Modifier.width(10.dp))
                Text2("Bağlantı: ${s.net.transport}" + (s.net.underlying?.let { " (altında $it)" } ?: ""))
            }
            XButton("Ağ detayı", { go(4) }, primary = false)
        }

        XCard("Roblox modu") {
            val r = s.robloxForeground
            when {
                !s.usageAccess -> {
                    Unavailable("Roblox'un açık olduğunu anlamak için 'Kullanım erişimi' izni gerekli.")
                    XButton("Ayarlar sekmesi", { go(6) }, primary = false)
                }
                r == true -> { StatusPill("ROBLOX ÖN PLANDA", XP.Red); Note("Oturum kaydediliyor. Ping ölçümü sıklaştı.") }
                else -> Note("Roblox şu an ön planda değil.")
            }
        }

        XCard("Müzik") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(if (s.musicActive) "ÇALIYOR" else "ÇALMIYOR", if (s.musicActive) XP.Ok else XP.TextDim)
                Spacer(Modifier.width(10.dp))
                val d = diag
                Text2(if (d != null) "Son kesinti: ${fmtTime(d.ts)}" else "Kesinti kaydı yok")
            }
            XButton("Audio Rescue", { go(3) }, primary = false)
        }

        XCard("Uyarılar") {
            if (alerts.isEmpty()) Note("Aktif uyarı yok. Eşikler Ayarlar'da.")
            alerts.take(3).forEach { a ->
                val c = when (a.severity) { 3 -> XP.Crit; 2 -> XP.Warn; else -> XP.TextDim }
                Row(verticalAlignment = Alignment.Top) {
                    StatusPill(fmtTime(a.ts), c)
                    Spacer(Modifier.width(8.dp))
                    Column { Text2(a.title, XP.Text); Note(a.text) }
                }
            }
        }
        Note("Ölçüm aralığı: ${s.intervalMs / 1000} sn${if (s.safeMode) " (Safe Mode)" else ""}. Arayüz kapanınca ölçüm durur (servis açık değilse).")
    }
}
