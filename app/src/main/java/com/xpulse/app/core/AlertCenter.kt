package com.xpulse.app.core

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.xpulse.app.R
import com.xpulse.app.data.HistoryDb
import com.xpulse.app.data.Prefs

/**
 * Turns snapshots into alerts. Each alert key has a cooldown so the phone is never spammed.
 * Alerts only inform; X-PULSE never touches thermal or battery protection.
 */
class AlertCenter(private val ctx: Context, private val prefs: Prefs, private val db: HistoryDb) {
    private val lastFired = HashMap<String, Long>()
    private val cooldownMs = 5 * 60_000L

    fun evaluate(s: Snapshot): List<AlertEvent> {
        val out = ArrayList<AlertEvent>()
        val now = s.ts

        val temp = s.battery.tempC ?: s.thermal.batteryTempC
        if (temp != null) {
            if (temp >= prefs.tempCritC) {
                out += AlertEvent(now, "temp_crit", "Telefon çok sıcak", "Pil sıcaklığı %.1f°C. Oyunu bırakıp telefonu soğumaya bırak, kılıfı çıkar.".format(temp), 3)
            } else if (temp >= prefs.tempWarnC) {
                out += AlertEvent(now, "temp_warn", "Sıcaklık yükseliyor", "Pil sıcaklığı %.1f°C. Parlaklığı ve FPS sınırını düşürmeyi dene.".format(temp), 2)
            }
        }
        if (s.thermal.status >= 3) {
            out += AlertEvent(now, "thermal_sys", "Android termal kısıtlaması", "Sistem termal durumu: ${s.thermal.statusName}. Telefon kendini yavaşlatıyor olabilir.", if (s.thermal.status >= 4) 3 else 2)
        }
        if (!s.battery.charging && s.battery.pct <= 15) {
            out += AlertEvent(now, "bat_low", "Pil azaldı", "Pil %${s.battery.pct}. Şarja tak ya da pil tasarrufuna geç.", if (s.battery.pct <= 8) 3 else 2)
        }
        if (s.robloxForeground == true && s.net.vpnActive) {
            val m = s.net.latencyMedianMs
            if (m != null && m >= prefs.pingWarnMs) {
                out += AlertEvent(now, "ping_high", "VPN gecikmesi yüksek", "Roblox açıkken ortanca gecikme %.0f ms. VPN sunucusunu değiştirmeyi dene.".format(m), 2)
            }
        }
        if (s.net.connected && s.net.latencies.isNotEmpty() && s.net.latencies.all { it.ms == null }) {
            out += AlertEvent(now, "net_dead", "İnternet yanıt vermiyor", "Bağlantı görünüyor ama hiçbir hedefe ulaşılamadı.", 3)
        }
        if (s.mem.lowMemory) {
            out += AlertEvent(now, "mem_low", "RAM kritik", "Android düşük bellek bildirdi; arka plan uygulamaları (müzik dahil) kapatılabilir.", 2)
        }

        return out.filter { shouldFire(it) }
    }

    private fun shouldFire(a: AlertEvent): Boolean {
        val last = lastFired[a.key] ?: 0L
        if (a.ts - last < cooldownMs) return false
        lastFired[a.key] = a.ts
        return true
    }

    fun deliver(list: List<AlertEvent>) {
        if (list.isEmpty()) return
        for (a in list) {
            db.insertAlert(a)
            if (prefs.alertsEnabled) notify(a)
        }
    }

    private fun notify(a: AlertEvent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle(a.title)
            .setContentText(a.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(a.text))
            .setPriority(if (a.severity >= 3) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(a.key.hashCode(), n)
        } catch (e: SecurityException) {
            // permission revoked between check and call
        }
    }

    companion object {
        const val CH_ALERT = "xp_alerts"
        const val CH_SERVICE = "xp_service"

        fun ensureChannel(ctx: Context) {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CH_ALERT) == null) {
                nm.createNotificationChannel(NotificationChannel(CH_ALERT, "X-PULSE uyarıları", NotificationManager.IMPORTANCE_HIGH))
            }
            if (nm.getNotificationChannel(CH_SERVICE) == null) {
                nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "X-PULSE izleme", NotificationManager.IMPORTANCE_LOW))
            }
        }
    }
}
