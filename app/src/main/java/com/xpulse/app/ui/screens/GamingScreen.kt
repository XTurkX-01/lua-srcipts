package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.data.SessionStats
import com.xpulse.app.monitor.AppUsage
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun GamingScreen(hub: MonitorHub) {
    val ctx = LocalContext.current
    val snap by hub.snapshot.collectAsStateWithLifecycle()
    val p = hub.prefs

    val sessions by produceState(emptyList<SessionStats>(), hub) {
        while (true) {
            value = withContext(Dispatchers.IO) { hub.db.recentSessions(8) }
            delay(10_000)
        }
    }
    val apps by produceState(emptyList<AppUsage>(), hub) {
        while (true) {
            value = withContext(Dispatchers.IO) { hub.usage.topApps(8) }
            delay(30_000)
        }
    }

    ScreenColumn("Gaming", "Roblox Mode · Game Session · App Watch") {
        val s = snap
        val robloxInstalled = remember(p.robloxPkg) {
            try { ctx.packageManager.getPackageInfo(p.robloxPkg, 0); true } catch (e: Exception) { false }
        }

        // ---- Roblox Mode ----
        XCard("Roblox Mode", hint = "Ölçülen: Roblox'un ön planda olup olmadığı (Kullanım erişimi ile) ve oyuna hazırlık kontrolü. Oyunu değiştirmez, başka uygulamayı kapatmaz.") {
            KV("Paket", p.robloxPkg)
            KV("Yüklü", if (robloxInstalled) "evet" else "bulunamadı", if (robloxInstalled) XP.Ok else XP.Warn)
            if (s == null) {
                Note("Ölçüm bekleniyor…")
            } else if (!s.usageAccess) {
                Unavailable("Roblox'un ön planda olduğunu tespit etmek için 'Kullanım erişimi' izni gerekli.")
                XButton("Kullanım erişimini aç", { Permissions.openUsageAccess(ctx) })
            } else {
                KV("Roblox durumu", if (s.robloxForeground == true) "ÖN PLANDA" else "açık değil", if (s.robloxForeground == true) XP.Red else XP.TextDim)
            }
            if (robloxInstalled) XButton("Roblox'u aç", { Permissions.openLauncherOf(ctx, p.robloxPkg) }, primary = false)
        }

        // ---- Hazırlık kontrolü ----
        XCard("Oyun öncesi kontrol", hint = "Her satır gerçek bir ölçüme dayanır.") {
            if (s == null) {
                Note("Ölçüm bekleniyor…")
            } else {
                val temp = s.battery.tempC ?: s.thermal.batteryTempC
                Check("Sıcaklık", temp?.let { it < p.tempWarnC } , temp?.let { "%.1f °C".format(it) } ?: "okunamadı")
                Check("Termal durum", s.thermal.status < 2, s.thermal.statusName)
                Check("Boş RAM", s.mem.availMb >= 1500, "${s.mem.availMb} MB (1500 MB üstü iyi)")
                Check("Pil", s.battery.charging || s.battery.pct > 25, "%${s.battery.pct}" + if (s.battery.charging) " şarjda" else "")
                Check("Pil tasarrufu kapalı", !s.battery.powerSave, if (s.battery.powerSave) "açık: arka plan kısıtlanır" else "kapalı")
                Check("İnternet", s.net.connected, s.net.transport)
                val ping = s.net.latencyMedianMs
                Check("Gecikme", ping?.let { it < p.pingWarnMs }, ping?.let { "%.0f ms".format(it) } ?: "ölçülmedi")
                Check("Kullanım erişimi", s.usageAccess, if (s.usageAccess) "verildi" else "verilmedi")
                val mp = p.musicPkg
                if (mp.isNotBlank()) {
                    Check("Müzik uygulaması pil muafiyeti", hub.audio.ignoresBatteryOpt(mp), hub.audio.appLabel(mp))
                } else {
                    Note("Müzik uygulaması seçilmedi (Audio sekmesi).")
                }
            }
        }

        // ---- Game Session ----
        XCard("Game Session", hint = "Roblox ön plandayken otomatik başlar, çıkınca biter. Veriler 30 sn'de bir kaydedilir ve yalnızca bu telefonda tutulur.") {
            if (hub.inSession) StatusPill("OTURUM AKTİF", XP.Red)
            if (!(s?.usageAccess ?: false)) Unavailable("Oturum takibi için Kullanım erişimi gerekir.")
            if (sessions.isEmpty()) Note("Henüz kayıtlı oturum yok.")
            sessions.forEach { st ->
                val end = st.session.end
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text2(fmtDateTime(st.session.start) + " · " + (if (end == null) "devam ediyor" else fmtDur(end - st.session.start)), XP.Text)
                    Note(
                        "Sıcaklık ort/maks: ${st.avgTemp?.let { "%.1f".format(it) } ?: "—"}/${st.maxTemp?.let { "%.1f".format(it) } ?: "—"} °C · " +
                            "Ping ort/maks: ${st.avgPing?.let { "%.0f".format(it) } ?: "—"}/${st.maxPing?.let { "%.0f".format(it) } ?: "—"} ms · " +
                            "Pil: ${st.batStart?.let { "%$it" } ?: "—"} → ${st.batEnd?.let { "%$it" } ?: "—"} · ${st.samples} örnek"
                    )
                }
            }
        }

        // ---- App Watch ----
        XCard("App Watch", hint = "Ölçülen: son 24 saatte ön planda kalma süresi (UsageStats). CPU/RAM'i uygulama bazında Android uygulamalara göstermez.") {
            if (s == null || !s.usageAccess) {
                Unavailable("Uygulama listesi için Kullanım erişimi gerekir.")
            } else {
                KV("Şu an ön planda", s.foregroundPkg ?: "ana ekran / bilinmiyor")
                if (apps.isEmpty()) Note("Son 24 saatte 1 dakikadan uzun kullanılan uygulama bulunamadı.")
                apps.forEach { a -> KV(a.label, fmtDur(a.foregroundMin * 60_000L)) }
            }
        }
    }
}

@Composable
private fun Check(label: String, ok: Boolean?, detail: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val (txt, c) = when (ok) {
            true -> Pair("TAMAM", XP.Ok)
            false -> Pair("DİKKAT", XP.Warn)
            null -> Pair("?", XP.TextDim)
        }
        StatusPill(txt, c)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text2(label, XP.Text)
            Note(detail)
        }
    }
}
