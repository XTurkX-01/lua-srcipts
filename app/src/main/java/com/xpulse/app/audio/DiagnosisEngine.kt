package com.xpulse.app.audio

import com.xpulse.app.core.AudioEvent
import com.xpulse.app.core.Cause
import com.xpulse.app.core.Diagnosis

/** State of the device at the moment the music stopped. Everything here is publicly readable. */
data class AudioContextInfo(
    val musicPkg: String?,
    val musicLabel: String?,
    val musicIgnoresBatteryOpt: Boolean?,
    val musicInForeground: Boolean?,
    val robloxForeground: Boolean?,
    val lowMemory: Boolean,
    val powerSave: Boolean,
    val thermalStatus: Int,
    val vpnActive: Boolean,
    val audioMode: Int,
    val listenerAccess: Boolean
)

/**
 * Rule-based. It can only reason from signals Android exposes to a normal app, so every cause is
 * labelled with a confidence and nothing is presented as certain.
 */
object DiagnosisEngine {

    fun diagnose(trigger: AudioEvent, recent: List<AudioEvent>, c: AudioContextInfo): Diagnosis {
        val window = recent.filter { it.ts in (trigger.ts - 8_000L)..(trigger.ts + 500L) && it !== trigger }
        val kinds = window.map { it.kind }.toSet()
        val name = c.musicLabel ?: c.musicPkg ?: "Müzik uygulaması"
        val causes = ArrayList<Cause>()
        val tips = ArrayList<String>()

        val sessionVanished = trigger.kind == KIND_SESSION_GONE
        val pausedByApp = trigger.kind == KIND_MUSIC_PAUSED

        if (c.audioMode == 2 || c.audioMode == 3) {
            causes += Cause("Telefon sesli arama/iletişim modunda (VoIP, oyun içi sesli sohbet veya arama). Bu mod müziği normalde duraklatır.", "yüksek")
            tips += "Oyun içi sesli sohbeti veya VoIP uygulamasını kapat; müziği elle devam ettir."
        }

        if (sessionVanished) {
            causes += Cause("$name'in medya oturumu tamamen kapandı. Duraklatma değil; uygulamanın süreci sonlandırılmış olabilir.", "olası")
            if (c.lowMemory || "low_memory" in kinds) {
                causes += Cause("Aynı anda Android düşük bellek bildirdi. Roblox çok RAM kullandığında arka plan uygulamaları sistem tarafından kapatılır.", "yüksek")
                tips += "Roblox öncesi arka planda gereksiz uygulamaları kapat; müzik uygulamasını son uygulamalarda kilitle (OPPO: son uygulamalar > uygulamayı aşağı çek > kilit)."
            }
            if (c.musicIgnoresBatteryOpt == false) {
                causes += Cause("$name için pil optimizasyonu AÇIK. Android/ColorOS arka planda bu uygulamayı kısıtlıyor veya durduruyor olabilir.", "yüksek")
                tips += "Ayarlar > Pil > $name > 'Kısıtlama yok / Arka planda çalışmaya izin ver' seç ve pil optimizasyonundan muaf tut."
            }
            if (c.powerSave) {
                causes += Cause("Pil tasarrufu modu açık; arka plan işleri agresif durdurulur.", "olası")
                tips += "Oyun sırasında pil tasarrufunu kapat."
            }
            tips += "OPPO'da Ayarlar > Uygulamalar > $name > Pil kullanımı > 'Arka planda çalışmasına izin ver' ve 'Otomatik başlatma'yı aç."
        }

        if (pausedByApp) {
            val otherPlayback = window.any { it.kind == KIND_PLAYBACK_CHANGE }
            if (otherPlayback || c.robloxForeground == true) {
                causes += Cause("Müzik duraklarken başka bir ses akışı başladı/değişti (Roblox oyun sesi ses odağını almış olabilir). Odak kaybında müzik uygulamaları duraklar.", if (otherPlayback) "olası" else "düşük")
                tips += "Roblox ayarlarından oyun sesini kıs veya kapat; müzik uygulamasında 'ses odağını kaybedince duraklat' gibi bir ayar varsa kapat."
            }
            if ("device_change" in kinds || "noisy" in kinds) {
                causes += Cause("Aynı anda ses çıkış cihazı değişti (Bluetooth/kulaklık bağlantısı). Cihaz kopunca oynatıcılar duraklar.", "yüksek")
                tips += "Bluetooth bağlantısını ve kulaklık pilini kontrol et; VPN değil, kulaklık bağlantısı sorunu olabilir."
            }
        }

        if (c.thermalStatus >= 3) {
            causes += Cause("Sistem termal kısıtlaması aktif (seviye ${c.thermalStatus}). Isınan telefon arka plan işlerini kısabilir.", "olası")
            tips += "Telefonu soğut; kılıfı çıkar, parlaklığı azalt."
        }

        if (c.vpnActive && sessionVanished) {
            causes += Cause("VPN açık. Bazı VPN uygulamaları sistem kaynağını yoğun kullanır ve ağ geçişlerinde medya uygulamalarını etkileyebilir.", "düşük")
        }

        if (!c.listenerAccess) {
            tips += "Daha kesin tanı için X-PULSE'a 'Bildirim erişimi' ver (yalnızca medya durumunu okumak için; bildirim içeriği okunmaz)."
        }

        if (causes.isEmpty()) {
            causes += Cause("Net bir neden çıkarılamadı. Müzik durdu ama yakın zamanda ölçebildiğimiz bir sistem olayı yok; uygulamanın kendi içinden (internet kopması, abonelik, uyku zamanlayıcısı) duruyor olabilir.", "belirsiz")
            tips += "Müzik uygulamasının uyku zamanlayıcısını ve yayın/internet durumunu kontrol et."
        }

        val headline = when {
            sessionVanished -> "$name kapandı (oturum yok oldu)"
            pausedByApp -> "$name duraklatıldı veya durduruldu"
            else -> "Müzik kesintisi"
        }
        return Diagnosis(trigger.ts, c.musicPkg, headline, causes, tips.distinct())
    }

    const val KIND_SESSION_GONE = "session_gone"
    const val KIND_MUSIC_PAUSED = "music_paused"
    const val KIND_PLAYBACK_CHANGE = "playback_change"
}
