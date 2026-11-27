# X-PULSE v1.0.1

Roblox + VPN + arka plan müziği için Android performans ve ses-kesintisi tanı uygulaması.
Kotlin · Jetpack Compose · Material 3 · root yok · internet'e veri göndermez.

> **Durum (dürüst özet):** Bulut derleyicide (Gradle 8.2 / AGP 8.2.2 / JDK 17 / SDK 34) bir kez derlendi: bağımlılıklar,
> manifest ve kaynaklar geçti, Kotlin aşaması tek hatayla durdu (düzeltildi, v1.0.1). Düzeltilmiş sürüm henüz
> yeniden derlenmedi, cihazda çalıştırılmadı. Ayrıntı: `TEST_REPORT.md`.

## 14 modül nerede, ne ölçüyor

| # | Modül | Sekme | Gerçekten ölçtüğü | Ölçemediği (ekranda "Kullanılamıyor" yazar) |
|---|---|---|---|---|
| 1 | CPU Monitor | Performance | X-PULSE'ın CPU süresi; izin varsa sistem yükü ve çekirdek frekansı | Android 8+ sistem CPU yükünü genelde kapatır |
| 2 | GPU Monitor | Performance | GPU modeli/üreticisi (OpenGL), ekran Hz; sysfs sayacı okunabilirse yük | GPU yükü root'suz genelde okunamaz |
| 3 | Thermal Guard | Performance | Android termal durumu, termal pay, pil sıcaklığı, okunabilen sensörler | Kapalı sensör bölgeleri |
| 4 | VPN Watch | Network | VPN var mı, altındaki bağlantı, arayüz, DNS, MTU, kopma sayısı | VPN uygulamasının adı/sunucusu |
| 5 | Roblox Mode | Gaming | Roblox ön planda mı + oyun öncesi kontrol listesi | Kullanım erişimi yoksa ön plan bilgisi |
| 6 | Smart Alert | Home / History | Eşik aşımı → bildirim + kayıt (5 dk tekrar kilidi) | — |
| 7 | Background Keeper | Settings / Audio | X-PULSE'ın kendi izleme servisi; müzik uygulaması için pil muafiyeti kontrolü | Başka uygulamayı canlı tutamaz (tasarım gereği) |
| 8 | Battery Insight | Performance | %, şarj, sıcaklık, voltaj, akım, sağlık, tüketim tahmini | Döngü sayısı çoğu cihazda yok |
| 9 | Game Session | Gaming | Roblox oturumu başı/sonu, ort/maks sıcaklık, ping, pil farkı | Kullanım erişimi gerekir |
| 10 | Audio Rescue | Audio | Medya oturumu durumu, aktif ses akışları, çıkış cihazı, ses modu → **neden tahmini** | Başkasının ses odağı olayları Android'de görünmez |
| 11 | App Watch | Gaming | Son 24 sa ön plan süreleri | Uygulama bazında CPU/RAM Android'de kapalı |
| 12 | Load History | History | 30 sn'de bir özet örnek, 14 gün, grafikler | — |
| 13 | Safe Mode | Settings | 15 sn aralık, seyrek ping | — |
| 14 | Network Route Monitor | Network | 3 hedefe TCP bağlantı süresi, jitter, başarısız tur | Oyun sunucusunun kendi gecikmesi |

## Müzik koruma sistemi: ne yapar, ne yapmaz

Yapar: müzik uygulamasının çalarken **duraklama** veya **oturumun yok olması** anını yakalar; o anda RAM, pil optimizasyonu, ses modu, çıkış cihazı değişimi, yeni ses akışı ve termal durumu bakarak **olası nedenleri güven etiketiyle** (yüksek / olası / düşük) listeler ve çözüm önerir.

Yapmaz: müzik uygulamasını kapatmaz, yeniden başlatmaz, canlı tutmaz; Android'in uygulamalar arası kısıtlarını aşmaz. Ses odağı olayları başka uygulamalara görünmediği için tanı **kesin değil, tahmindir** ve ekranda öyle yazar.

## Mimari

```
MainActivity ─ XPulseRoot (7 sekme)
                 └─ screens/*  ──collect──▶ MonitorHub (tek sampler thread, StateFlow)
MonitorService (opsiyonel, kullanıcı açar) ─▶ MonitorHub
MonitorHub ─▶ monitor/* (CPU, GPU, Thermal, Battery, Memory, Network, Usage)
           ─▶ AudioWatcher ─▶ DiagnosisEngine (kural tabanlı)
           ─▶ AlertCenter ─▶ bildirim + HistoryDb (SQLite, yerel)
```

Maliyet kontrolü: arayüz kapalı ve servis kapalıyken **hiçbir ölçüm çalışmaz**. Açıkken 2 sn (ön plan) / 10 sn (servis) / 15 sn (Safe Mode). Ping yalnızca gerektiğinde ve 10–60 sn aralıkla.

## Güvenlik sınırları

Root yok. Termal/pil korumasına dokunulmaz. Başka uygulama kapatılmaz. Veri cihazdan çıkmaz (tek ağ işlemi: ping için 3 hedefe TCP bağlantısı). İzinler isteğe bağlı ve tek tek açıklanır. Bildirim erişimi yalnızca medya durumu için kullanılır, bildirim içeriği okunmaz.
