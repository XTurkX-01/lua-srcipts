# INSTALL.md — APK kurulumu ve izinler (OPPO / Android 16)

> Bu rehber, APK'yı derledikten **sonra** içindir. Şu an derlenmiş APK yoktur (bkz. BUILD.md).
> ColorOS menü adları sürüme göre değişir; adlar yaklaşık yazılmıştır, arama kutusunu kullan.

## 1. Kurulum

1. `app-debug.apk` dosyasına Dosyalar uygulamasından dokun.
2. "Bilinmeyen uygulamaları yükle" izni sorarsa **yalnızca o dosya yöneticisi için** aç, kurulumdan sonra kapat.
3. Play Protect uyarırsa: bu uygulama Play Store dışından, senin derlediğin debug sürümdür; uyarı normaldir. Kaynağına güveniyorsan "Yine de yükle".
4. Aç. Uygulama izinsiz de çalışır; eksik izinler ilgili modülde "Kullanılamıyor" yazar.

## 2. İzinler — tek tek (Ayarlar sekmesinde de aynı liste var)

| İzin | Nereden verilir | Ne işe yarar | Vermezsen |
|---|---|---|---|
| **Kullanım erişimi** | Ayarlar sekmesi → "Aç" → X-PULSE'ı aç | Roblox'un ön planda olduğunu görmek; Game Session; App Watch | Roblox Mode, Game Session, App Watch çalışmaz; diğerleri çalışır |
| **Bildirim erişimi** | Ayarlar/Audio sekmesi → "Aç" → X-PULSE'ı aç | Müzik uygulamasının çal/duraklat/kapanma anını görmek (Audio Rescue) | Müzik kesintisi **yakalanmaz**; tanı çalışmaz |
| **Bildirim gönderme** | Android açılır penceresi | Sıcaklık/pil/ping uyarıları; izleme servisi bildirimi | Uyarılar yalnızca uygulamada ve geçmişte görünür |
| **Pil muafiyeti (X-PULSE)** | Ayarlar sekmesi → "Aç" | X-PULSE servisinin arka planda erken durdurulmaması | İsteğe bağlı; yalnızca servis sık duruyorsa ver |

Bildirim erişimi hakkında: Android bu izni "tüm bildirimleri okuyabilir" diye anlatır. X-PULSE `NotificationListenerService` sınıfını boş bırakır; bildirim metnine hiç bakmaz, kaydetmez, göndermez. Yalnızca medya oturumu durumu için gereken kapıyı açar. Kaynak: `audio/XPulseListenerService.kt` (bir satır).

## 3. Müziğin kesilmemesi için (senin ana sorunun)

X-PULSE bunları senin yerine **yapamaz**; ilgili ekranı açar, sen ayarlarsın:

1. Audio sekmesi → listeden müzik uygulamanı **İzle**'ye bas.
2. Aynı sekmede "Pil optimizasyonundan muaf" satırına bak. **HAYIR** ise: "Müzik uygulamasının ayarlarını aç" → Pil → **Kısıtlama yok / arka planda çalışmasına izin ver**.
3. ColorOS'ta ek olarak: son uygulamalar ekranında müzik uygulamasını **kilitle**; uygulama bilgisinde **otomatik başlatma**yı aç. (Bu iki ayarı Android dışarıdan okutmaz; X-PULSE durumlarını gösteremez.)
4. Roblox'ta oyun sesini kıs; müzik uygulamasında "ses odağını kaybedince duraklat" benzeri bir seçenek varsa kapat.
5. Bir oyun oturumu oyna. Müzik kesilirse Audio sekmesi → **Son tanı**'ya bak: nedenler güven etiketiyle listelenir.

## 4. Pil maliyeti

Uygulama kapalıyken: sıfır. Açıkken 2 sn aralık. "İzleme servisi" açıkken 10 sn (Safe Mode'da 15 sn) ve kalıcı bildirim. Servisi bildirimden **Durdur** ile kapatabilirsin.

## 5. Kaldırma

Ayarlar → Uygulamalar → X-PULSE → Kaldır. Geçmiş veritabanı uygulamayla birlikte silinir. İzinleri ayrıca iptal etmek istersen önce Android'in "Kullanım erişimi" ve "Bildirim erişimi" ekranlarından X-PULSE'ı kapat.
