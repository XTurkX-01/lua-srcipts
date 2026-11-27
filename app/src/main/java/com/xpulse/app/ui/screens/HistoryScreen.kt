package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xpulse.app.core.AlertEvent
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.data.HistoryPoint
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val RANGES = listOf("1 sa" to 3_600_000L, "6 sa" to 6 * 3_600_000L, "24 sa" to 24 * 3_600_000L, "7 gün" to 7 * 86_400_000L)

@Composable
fun HistoryScreen(hub: MonitorHub) {
    var rangeIdx by remember { mutableIntStateOf(1) }
    var confirmClear by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    val points by produceState(emptyList<HistoryPoint>(), rangeIdx, refresh) {
        while (true) {
            value = withContext(Dispatchers.IO) { hub.db.samplesSince(System.currentTimeMillis() - RANGES[rangeIdx].second) }
            delay(15_000)
        }
    }
    val alerts by produceState(emptyList<AlertEvent>(), refresh) {
        while (true) {
            value = withContext(Dispatchers.IO) { hub.db.recentAlerts(40) }
            delay(15_000)
        }
    }

    ScreenColumn("History", "Load History · Smart Alert kaydı") {
        XCard("Load History", hint = "Kayıt: 30 sn'de bir özet örnek (CPU, sıcaklık, pil, RAM, ping, VPN, Roblox). Yalnızca bu telefonda, 14 gün saklanır.") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RANGES.forEachIndexed { i, (label, _) ->
                    XButton(label, { rangeIdx = i }, primary = i == rangeIdx)
                }
            }
            if (!hub.prefs.historyEnabled) Unavailable("Geçmiş kaydı Ayarlar'da kapalı.")
            if (points.size < 2) {
                Note("Bu aralıkta yeterli kayıt yok. Uygulama açıkken veya izleme servisi çalışırken kayıt biriken veri burada görünür.")
            } else {
                val temps = points.mapNotNull { it.tempC }
                val pings = points.mapNotNull { it.pingMs }
                KV("Kayıt sayısı", "${points.size}")
                KV("Sıcaklık ort / maks", if (temps.isEmpty()) "—" else "%.1f / %.1f °C".format(temps.average(), temps.max()))
                KV("Ping ort / maks", if (pings.isEmpty()) "—" else "%.0f / %.0f ms".format(pings.average(), pings.max()))
                KV("Pil", "%${points.first().batPct} → %${points.last().batPct}")
                KV("Roblox örnekleri", "${points.count { it.roblox }}")
                KV("VPN açık örnekleri", "${points.count { it.vpn }}")

                Text2("Sıcaklık (°C)", XP.Text)
                LineChart(points.map { it.tempC }, minY = 20f, maxY = 50f, unit = "°C")
                Text2("Ping (ms)", XP.Text)
                LineChart(points.map { it.pingMs }, minY = 0f, unit = " ms")
                Text2("X-PULSE CPU / sistem CPU (%)", XP.Text)
                LineChart(points.map { it.cpuSys ?: it.cpuSelf }, minY = 0f, maxY = 100f, unit = "%")
                Text2("Pil (%)", XP.Text)
                LineChart(points.map { it.batPct.toFloat() }, minY = 0f, maxY = 100f, unit = "%", height = 70.dp)
                Text2("RAM kullanımı (%)", XP.Text)
                LineChart(points.map { it.memPct }, minY = 0f, maxY = 100f, unit = "%", height = 70.dp)
            }
        }

        XCard("Smart Alert kaydı", hint = "Eşikleri aşınca bildirim verir; aynı uyarı 5 dk içinde tekrarlanmaz. Eşikler Ayarlar'da.") {
            if (alerts.isEmpty()) Note("Kayıtlı uyarı yok.")
            alerts.forEach { a ->
                val c = when (a.severity) { 3 -> XP.Crit; 2 -> XP.Warn; else -> XP.TextDim }
                Row(verticalAlignment = Alignment.Top) {
                    StatusPill(fmtDateTime(a.ts), c)
                    Spacer(Modifier.width(8.dp))
                    Column { Text2(a.title, XP.Text); Note(a.text) }
                }
            }
        }

        XCard("Veri") {
            if (!confirmClear) {
                XButton("Tüm geçmişi sil", { confirmClear = true }, primary = false)
            } else {
                Note("Örnekler, oturumlar, uyarılar ve ses olayları kalıcı olarak silinir.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    XButton("Evet, sil", { hub.clearHistory(); confirmClear = false; refresh++ })
                    XButton("Vazgeç", { confirmClear = false }, primary = false)
                }
            }
        }
    }
}
