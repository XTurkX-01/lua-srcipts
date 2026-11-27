package com.xpulse.app.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import com.xpulse.app.MainActivity
import com.xpulse.app.R
import com.xpulse.app.XPulseApp
import com.xpulse.app.core.AlertCenter

/**
 * Optional foreground service ("Background Keeper"). It only exists while the user has switched it on,
 * shows a permanent notification, and can be stopped from that notification. It keeps X-PULSE's own
 * sampler alive; it does NOT keep, restart or control any other app.
 */
class MonitorService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private val hub get() = (application as XPulseApp).hub

    private val refresh = object : Runnable {
        override fun run() {
            updateNotification()
            main.postDelayed(this, 30_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            hub.prefs.serviceWanted = false
            stopSelf()
            return START_NOT_STICKY
        }
        AlertCenter.ensureChannel(this)
        val n = buildNotification("İzleme başlıyor…")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
        hub.prefs.serviceWanted = true
        hub.serviceRunning = true
        hub.ensureRunning()
        main.removeCallbacks(refresh)
        main.postDelayed(refresh, 3_000L)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        main.removeCallbacks(refresh)
        hub.serviceRunning = false
        hub.stopIfIdle()
        super.onDestroy()
    }

    private fun updateNotification() {
        val s = hub.snapshot.value
        val text = if (s == null) {
            "Ölçüm bekleniyor"
        } else {
            val t = s.battery.tempC?.let { "%.1f°C".format(it) } ?: "—"
            val ping = s.net.latencyMedianMs?.let { "%.0f ms".format(it) } ?: "—"
            "Pil %${s.battery.pct} · $t · ${if (s.net.vpnActive) "VPN" else s.net.transport} $ping"
        }
        try {
            (getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).notify(NOTIF_ID, buildNotification(text))
        } catch (e: Exception) {
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, MonitorService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, AlertCenter.CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_pulse)
            .setContentTitle("X-PULSE izliyor")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(0, "Durdur", stop)
            .build()
    }

    companion object {
        const val NOTIF_ID = 4101
        const val ACTION_STOP = "com.xpulse.app.STOP"

        fun start(ctx: Context) {
            val i = Intent(ctx, MonitorService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(ctx, i)
        }

        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, MonitorService::class.java))
            (ctx.applicationContext as XPulseApp).hub.prefs.serviceWanted = false
        }
    }
}
