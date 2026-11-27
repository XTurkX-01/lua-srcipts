package com.xpulse.app.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xpulse.app.audio.DiagnosisEngine
import com.xpulse.app.core.MonitorHub
import com.xpulse.app.ui.*
import com.xpulse.app.ui.theme.XP
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AudioScreen(hub: MonitorHub) {
    val ctx = LocalContext.current
    val snap by hub.snapshot.collectAsStateWithLifecycle()
    val diag by hub.diagnosis.collectAsStateWithLifecycle()
    val log by hub.audioLog.collectAsStateWithLifecycle()
    val p = hub.prefs
    var musicPkg by remember { mutableStateOf(p.musicPkg) }
    var tick by remember { mutableIntStateOf(0) }       // forces re-read after user returns from Settings
    var manualMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { hub.loadAudioLog() } }

    ScreenColumn("Audio", "Audio Rescue · Background Keeper") {
        val listener = remember(tick, snap?.ts) { hub.audio.hasListenerAccess() }

        XCard("Audio Rescue", hint = "Amaç: Roblox + VPN sırasında müziğin neden kesildiğini bulmak. Android başka uygulamaların ses odağı olaylarını göstermez; X-PULSE bu yüzden medya oturumu durumu, aktif ses akışları, çıkış cihazı, ses modu, RAM ve pil muafiyetinden NEDEN TAHMİNİ yapar. Hiçbir uygulamayı kapatmaz/yeniden başlatmaz.") {
            KV("Müzik şu an", if (snap?.musicActive == true) "çalıyor" else "çalmıyor")
            KV("Medya durumu erişimi", if (listener) "verildi" else "verilmedi", if (listener) XP.Ok else XP.Warn)
            if (!listener) {
                Unavailable("Müzik uygulamasının duraklama/kapanma anını yakalamak için 'Bildirim erişimi' gerekir. X-PULSE yalnızca medya oturumu durumunu okur, bildirim içeriğini okumaz.")
                XButton("Bildirim erişimini aç", { Permissions.openNotificationListener(ctx); tick++ })
            } else {
                val sessions = remember(tick, snap?.ts) { hub.audio.currentSessions() }
                if (sessions.isEmpty()) Note("Şu an açık medya oturumu yok. Müzik uygulamanda bir şey çal.")
                sessions.forEach { (pkg, label, state) ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text2(label, XP.Text); Note(pkg) }
                        StatusPill(state, if (state == "çalıyor") XP.Ok else XP.TextDim)
                        Spacer(Modifier.width(6.dp))
                        XButton(if (pkg == musicPkg) "İzleniyor" else "İzle", {
                            musicPkg = pkg; p.musicPkg = pkg; hub.audio.watchedPkg = pkg
                        }, primary = pkg != musicPkg)
                    }
                }
                if (musicPkg.isNotBlank()) Note("İzlenen müzik uygulaması: ${hub.audio.appLabel(musicPkg)}")
                else Note("İzleme için listeden uygulamayı seç; seçmezsen herhangi bir uygulamanın kesintisi kaydedilir.")
            }
        }

        // ---- Diagnosis ----
        XCard("Son tanı") {
            val d = diag
            if (d == null) {
                Note("Henüz müzik kesintisi yakalanmadı. Audio Rescue çalışırken müzik kesilirse neden tahmini burada görünür.")
            } else {
                StatusPill(fmtDateTime(d.ts), XP.Red)
                Text2(d.headline, XP.Text)
                Text2("Olası nedenler:", XP.TextDim)
                d.causes.forEach { c ->
                    Row(verticalAlignment = Alignment.Top) {
                        StatusPill(c.confidence, when (c.confidence) { "yüksek" -> XP.Ok; "olası" -> XP.Warn; else -> XP.TextDim })
                        Spacer(Modifier.width(8.dp))
                        Note(c.text)
                    }
                }
                Text2("Öneriler:", XP.TextDim)
                d.suggestions.forEach { Note("• $it") }
            }
            XButton("Şu anki durumu yeniden değerlendir", {
                val r = hub.audio.diagnoseNow()
                if (r != null) hub.setDiagnosis(r) else manualMsg = "Değerlendirilecek bir kesinti kaydı yok."
            }, primary = false)
            manualMsg?.let { Note(it) }
        }

        // ---- Background Keeper (music app checklist) ----
        XCard("Background Keeper", hint = "Müzik uygulamasının arka planda yaşaması için Android'in izin verdiği ayarlar. X-PULSE bunları senin yerine değiştiremez; ilgili ayar ekranını açar.") {
            val pkg = musicPkg
            if (pkg.isBlank()) {
                Note("Önce yukarıdan müzik uygulamasını seç.")
            } else {
                val ignoring = remember(tick, snap?.ts) { hub.audio.ignoresBatteryOpt(pkg) }
                KV("Pil optimizasyonundan muaf", if (ignoring == true) "evet" else if (ignoring == false) "HAYIR" else "okunamadı",
                    if (ignoring == true) XP.Ok else XP.Warn)
                if (ignoring == false) Note("Muaf değilse Android/ColorOS arka planda müziği durdurabilir. En sık kesilme nedeni budur.")
                XButton("Müzik uygulamasının ayarlarını aç", { Permissions.openAppDetails(ctx, pkg); tick++ }, primary = false)
                XButton("Pil optimizasyonu listesini aç", { Permissions.openBatteryOptimizationList(ctx); tick++ }, primary = false)
                Note("OPPO/ColorOS için ek adımlar: Ayarlar > Pil > Müzik uygulaması > 'Arka planda çalışmasına izin ver'; Son uygulamalar ekranında müzik uygulamasını kilitle; Otomatik başlatmayı aç. Bu menüleri Android dışarıdan okumaya izin vermez, o yüzden durumları gösterilemez.")
            }
            val own = remember(tick, snap?.ts) { Permissions.isIgnoringBatteryOpt(ctx) }
            KV("X-PULSE pil muafiyeti", if (own) "var" else "yok", if (own) XP.Ok else XP.TextDim)
        }

        // ---- Event log ----
        XCard("Ses olayları (son 60)") {
            if (log.isEmpty()) Note("Olay yok.")
            log.take(30).forEach { e ->
                val c = if (e.kind == DiagnosisEngine.KIND_SESSION_GONE || e.kind == DiagnosisEngine.KIND_MUSIC_PAUSED) XP.Red else XP.TextDim
                Row(verticalAlignment = Alignment.Top) {
                    StatusPill(fmtTime(e.ts), c)
                    Spacer(Modifier.width(8.dp))
                    Column { Text2(e.summary, XP.Text); if (e.detail.isNotBlank()) Note(e.detail) }
                }
            }
        }
    }
}
