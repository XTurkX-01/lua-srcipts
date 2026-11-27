package com.xpulse.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.service.MonitorService
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP

@Composable
fun SettingsScreen(hub: MonitorHub) {
    val ctx = LocalContext.current
    val p = hub.prefs
    val snap by hub.snapshot.collectAsStateWithLifecycle()

    // Re-read permission state whenever the user comes back from an Android settings screen.
    var tick by remember { mutableIntStateOf(0) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }

    var safe by remember { mutableStateOf(p.safeMode) }
    var alertsOn by remember { mutableStateOf(p.alertsEnabled) }
    var historyOn by remember { mutableStateOf(p.historyEnabled) }
    var fg by remember { mutableFloatStateOf(p.fgIntervalMs / 1000f) }
    var bg by remember { mutableFloatStateOf(p.bgIntervalMs / 1000f) }
    var warn by remember { mutableFloatStateOf(p.tempWarnC) }
    var crit by remember { mutableFloatStateOf(p.tempCritC) }
    var ping by remember { mutableFloatStateOf(p.pingWarnMs.toFloat()) }
    var robloxPkg by remember { mutableStateOf(p.robloxPkg) }
    var serviceOn by remember { mutableStateOf(hub.serviceRunning) }

    ScreenColumn("Settings", "İzinler · Safe Mode · Background Keeper · Eşikler") {
        val usageOk = remember(tick) { hub.usage.hasAccess() }
        val listenerOk = remember(tick) { hub.audio.hasListenerAccess() }
        val notifOk = remember(tick) {
            Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }
        val batOk = remember(tick) { Permissions.isIgnoringBatteryOpt(ctx) }

        XCard("İzinler", hint = "Hepsi isteğe bağlı. Her biri yalnızca aşağıda yazan iş için kullanılır; verin ya da vermeyin, ilgili modül 'Kullanılamıyor' der ve diğerleri çalışır.") {
            PermRow("Kullanım erişimi", "Roblox'un ön planda olduğunu ve uygulama kullanım sürelerini görmek için (Roblox Mode, Game Session, App Watch).", usageOk) { Permissions.openUsageAccess(ctx) }
            PermRow("Bildirim erişimi", "Müzik uygulamasının çal/duraklat durumunu görmek için (Audio Rescue). Bildirim içeriği okunmaz.", listenerOk) { Permissions.openNotificationListener(ctx) }
            PermRow("Bildirim gönderme", "Sıcaklık/pil/ping uyarılarını ve izleme servisi bildirimini göstermek için.", notifOk) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) else Permissions.openAppDetails(ctx)
            }
            PermRow("Pil optimizasyonu muafiyeti (X-PULSE)", "X-PULSE'ın arka plan izlemesinin Android tarafından erken durdurulmaması için. Gerekmiyorsa verme.", batOk) { Permissions.openBatteryOptimizationList(ctx) }
        }

        XCard("Background Keeper", hint = "X-PULSE'ın KENDİ izlemesini arka planda canlı tutan, kalıcı bildirimli bir servis. Başka uygulamayı (müzik dahil) canlı tutmaz, yeniden başlatmaz. Müzik uygulaması için Audio sekmesindeki kontrol listesine bak.") {
            SwitchRow("İzleme servisi", "Açıkken ${p.bgIntervalMs / 1000} sn aralıkla ölçer; bildirimden durdurulabilir.", serviceOn) { on ->
                serviceOn = on
                if (on) MonitorService.start(ctx) else MonitorService.stop(ctx)
            }
            Note("Pil maliyeti: düşük (varsayılan 10 sn, Safe Mode'da 15 sn). Servis kapalıysa uygulama kapanınca hiçbir ölçüm çalışmaz.")
        }

        XCard("Safe Mode", hint = "En düşük maliyetli ölçüm: 15 sn aralık, ping yalnızca Roblox açıkken ve 60 sn'de bir. Telefon ısındığında veya pil azken kullan. Hiçbir sistem korumasını değiştirmez.") {
            SwitchRow("Safe Mode", null, safe) { safe = it; p.safeMode = it }
        }

        XCard("Ölçüm sıklığı") {
            Text2("Uygulama açıkken: ${fg.toInt()} sn", XP.Text)
            Slider(fg, { fg = it; p.fgIntervalMs = (it * 1000).toLong() }, valueRange = 1f..10f, steps = 8, colors = SliderDefaults.colors(thumbColor = XP.Red, activeTrackColor = XP.Red))
            Text2("Arka planda (servis): ${bg.toInt()} sn", XP.Text)
            Slider(bg, { bg = it; p.bgIntervalMs = (it * 1000).toLong() }, valueRange = 5f..60f, steps = 10, colors = SliderDefaults.colors(thumbColor = XP.Red, activeTrackColor = XP.Red))
            Note("Daha seyrek = daha az pil ve CPU. Sıklaştırmak ölçüm doğruluğunu artırmaz, yalnızca grafiği sıklaştırır.")
        }

        XCard("Smart Alert eşikleri") {
            SwitchRow("Bildirim uyarıları", "Kapalıyken uyarılar yine kaydedilir, bildirim çıkmaz.", alertsOn) { alertsOn = it; p.alertsEnabled = it }
            Text2("Sıcaklık uyarısı: ${warn.toInt()} °C", XP.Text)
            Slider(warn, { warn = it; p.tempWarnC = it; if (crit < it + 1) { crit = it + 1; p.tempCritC = crit } }, valueRange = 35f..48f, colors = SliderDefaults.colors(thumbColor = XP.Red, activeTrackColor = XP.Red))
            Text2("Kritik sıcaklık: ${crit.toInt()} °C", XP.Text)
            Slider(crit, { crit = it.coerceAtLeast(warn + 1); p.tempCritC = crit }, valueRange = 38f..55f, colors = SliderDefaults.colors(thumbColor = XP.Red, activeTrackColor = XP.Red))
            Text2("Ping uyarısı (VPN + Roblox): ${ping.toInt()} ms", XP.Text)
            Slider(ping, { ping = it; p.pingWarnMs = it.toInt() }, valueRange = 50f..500f, colors = SliderDefaults.colors(thumbColor = XP.Red, activeTrackColor = XP.Red))
        }

        XCard("Kayıt") {
            SwitchRow("Geçmiş kaydı", "30 sn'de bir özet örnek, 14 gün, yalnızca bu telefonda.", historyOn) { historyOn = it; p.historyEnabled = it }
        }

        XCard("Roblox paketi") {
            OutlinedTextField(
                value = robloxPkg,
                onValueChange = { robloxPkg = it; if (it.isNotBlank()) p.robloxPkg = it },
                singleLine = true,
                label = { Text("Paket adı") },
                modifier = Modifier.fillMaxWidth()
            )
            Note("Varsayılan com.roblox.client. Yalnızca farklı bir Roblox sürümü kullanıyorsan değiştir; Android 11+ görünürlük kuralı nedeniyle 'Yüklü' kontrolü yalnızca varsayılan paket için kesindir.")
        }

        XCard("Hakkında") {
            KV("Sürüm", "1.0.1")
            KV("Ölçüm aralığı", "${(snap?.intervalMs ?: 0L) / 1000L} sn")
            Note("X-PULSE root kullanmaz, internet üzerinden veri göndermez (tek ağ işlemi: ping için 3 hedefe TCP bağlantısı), termal ve pil korumalarına dokunmaz, başka uygulamayı kapatmaz. Ölçülemeyen her veri ekranda 'Kullanılamıyor' olarak yazar.")
        }
    }
}

@Composable
private fun PermRow(title: String, why: String, granted: Boolean, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text2(title, XP.Text)
                Spacer(Modifier.width(6.dp))
                StatusPill(if (granted) "VERİLDİ" else "VERİLMEDİ", if (granted) XP.Ok else XP.Warn)
            }
            Note(why)
        }
        Spacer(Modifier.width(8.dp))
        if (!granted) XButton("Aç", onOpen, primary = false)
    }
}
