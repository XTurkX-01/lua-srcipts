package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP

@Composable
fun NetworkScreen(hub: MonitorHub) {
    val snap by hub.snapshot.collectAsStateWithLifecycle()
    val hist by hub.history.collectAsStateWithLifecycle()
    val p = hub.prefs

    ScreenColumn("Network", "VPN Watch · Network Route Monitor") {
        val s = snap
        if (s == null) { XCard("Durum") { Note("İlk ölçüm bekleniyor…") }; return@ScreenColumn }
        val n = s.net

        // ---- VPN Watch ----
        XCard("VPN Watch", hint = "Ölçülen: Android'in ağ durumu (VPN taşıyıcısı var mı, altındaki gerçek bağlantı, arayüz, DNS). VPN uygulamasının adını ve sunucusunu Android uygulamalara vermez.") {
            KV("VPN", if (n.vpnActive) "AÇIK" else "KAPALI", if (n.vpnActive) XP.Ok else XP.TextDim)
            KV("Aktif ağ", n.transport)
            if (n.vpnActive) KV("VPN'in altındaki bağlantı", n.underlying ?: "belirlenemedi")
            KV("Arayüz", n.iface ?: "—")
            KV("MTU", n.mtu?.toString() ?: "—")
            KV("DNS", if (n.dns.isEmpty()) "—" else n.dns.joinToString(", "))

            // transitions inside the live window (~3 min at 2 s)
            val flags = hist.map { it.net.vpnActive }
            val drops = flags.zipWithNext().count { (a, b) -> a && !b }
            val ups = flags.zipWithNext().count { (a, b) -> !a && b }
            KV("Bu pencerede VPN kopma / bağlanma", "$drops / $ups", if (drops > 0) XP.Warn else XP.Text)
            if (!n.vpnActive && s.robloxForeground == true) Note("Roblox açık ama VPN kapalı.")
        }

        // ---- Network Route Monitor ----
        XCard("Network Route Monitor", hint = "Ölçülen: TCP bağlantı süresi (1.1.1.1, 8.8.8.8, roblox.com :443). Bu, ICMP ping değil; VPN dahil gerçek yolun gecikmesidir. Oyun sunucusunun kendisi ölçülmez.") {
            n.latencies.forEach { l ->
                val ms = l.ms
                KV(l.target, if (ms != null) "%.0f ms".format(ms) else "başarısız (${l.error ?: "?"})",
                    if (ms == null) XP.Crit else if (ms >= p.pingWarnMs) XP.Warn else XP.Ok)
            }
            if (n.latencies.isEmpty()) Note("Henüz ölçüm yok. Safe Mode açıksa ölçüm seyrek yapılır; 'Şimdi ölç'e bas.")
            KV("Ortanca gecikme", n.latencyMedianMs?.let { "%.0f ms".format(it) } ?: "—")

            // Jitter / loss from distinct probes in the live window
            val series = hist.map { it.net.latencyMedianMs }.zipWithNext().filter { (a, b) -> a != b }.mapNotNull { it.second }
            if (series.size >= 3) {
                val jitter = series.zipWithNext().map { (a, b) -> kotlin.math.abs(b - a) }.average()
                KV("Titreşim (jitter)", "%.0f ms".format(jitter), if (jitter > 40) XP.Warn else XP.Text)
            }
            val failedRounds = hist.map { it.net.latencies }.filter { it.isNotEmpty() }.distinct().count { r -> r.all { it.ms == null } }
            KV("Bu pencerede tamamen başarısız tur", "$failedRounds", if (failedRounds > 0) XP.Warn else XP.Text)
            LineChart(hist.map { it.net.latencyMedianMs }, minY = 0f, unit = " ms")
            XButton("Şimdi ölç", { hub.probeNow() })
        }

        XCard("Bağlantı bilgisi", hint = "Android'in bildirdiği tahmini değerler; gerçek hız testi değildir.") {
            KV("Tahmini indirme", n.downKbps?.let { "${it / 1000} Mbps" } ?: "—")
            KV("Tahmini yükleme", n.upKbps?.let { "${it / 1000} Mbps" } ?: "—")
            KV("Varsayılan rota", n.defaultRoute ?: "—")
            if (n.rssi != null) KV("Sinyal gücü", "${n.rssi} dBm") else Unavailable("Sinyal gücü (Android bu ağ için bildirmiyor).")
        }
        Spacer(Modifier.height(2.dp))
    }
}
