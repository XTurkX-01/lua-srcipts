# BUILD.md — Telefonda derleme

> **Dürüst başlangıç:** Bu proje hiç derlenmedi. Aşağıdaki yollar "bunlar denenmeli" sırasıdır;
> hiçbirinin bu telefonda çalıştığı doğrulanmış değildir.

## Araç zinciri (projede sabitlenmiş)

| Bileşen | Sürüm | Neden |
|---|---|---|
| Android Gradle Plugin | 8.2.2 | AndroidIDE'nin resmi notlarında desteklenen satır: 8.2.x |
| Gradle | 8.2 | AGP 8.2 ile uyumlu minimum |
| Kotlin | 1.9.22 | Compose compiler 1.5.10 ile eşleşir |
| Compose BOM | 2024.02.00 | Bu Kotlin sürümüyle uyumlu |
| compileSdk / targetSdk / minSdk | 34 / 34 / 29 | Kod Android 14 API'lerini (şarj döngüsü, FGS tipi) kullanır |
| JDK | 17 | AGP 8.x gereği |

**Android 16 hakkında:** Uygulama Android 16'da çalışır (targetSdk 34 hâlâ kabul edilir). Ama **derlemek** için Android 16 SDK'sı (API 36) gerekmez ve AndroidIDE'nin API 36'yı desteklediğine dair hiçbir kanıt bulamadım. Bilerek 34'te tuttum.

## IDE seçimi: AndroidIDE (tek gerçekçi seçenek) — ve riski

Araştırma bulguları (GitHub sayfaları, 20 Kasım 2026):
- Depo **arşivlenmiş**; organizasyon sayfası "bu proje artık bakımda değil" diyor.
- Listelenen son sürüm **v2.7.1-beta** (Ocak, JDK seçimi ekledi). v2.6.0 notu: "AGP 8.2.x destekleniyor".
- Sürüm notlarında Android 16, SDK 34/35/36, Compose veya Kotlin sürümü için **hiçbir destek beyanı yok.**

Yani: AndroidIDE'nin bu projeyi derleyip derleyemeyeceği **bilinmiyor.** Denemeden öğrenmenin yolu yok.

### Yol A — AndroidIDE (telefonda, internet gerekir)

1. AndroidIDE'nin **resmi GitHub sürümler** sayfasından en son `v2.7.1-beta` APK'sını indir. (Başka siteden indirme; bu arşivlenmiş proje taklit APK'ların hedefi olabilir.) ARM64 sürümünü seç.
2. İlk açılışta kurulum sihirbazı JDK 17, Android SDK ve Gradle bileşenlerini indirir. Wi-Fi kullan; birkaç GB olabilir.
3. SDK'da **Platform 34** ve **Build-Tools 34.x** seçili olmalı. Seçenek yoksa Yol B'ye geç.
4. `X-PULSE.zip` dosyasını telefonda bir klasöre çıkar. AndroidIDE → **Open project** → çıkardığın `xpulse` klasörü.
5. İlk Gradle senkronizasyonu bağımlılıkları indirir (uzun sürer, RAM'i zorlar; diğer uygulamaları kapat).
6. Menüden **Build → Assemble debug** (ya da terminalde `./gradlew assembleDebug`).
7. APK konumu: `xpulse/app/build/outputs/apk/debug/app-debug.apk`

Beklenen sorunlar:
- **`Could not resolve com.android.tools.build:gradle:8.2.2`** → internet/Google Maven erişimi yok.
- **`compileSdk 34 requires platform android-34`** → SDK'da 34 yok. Çözüm: SDK Manager'dan 34'ü kur.
- **OutOfMemory** → `gradle.properties` içinde `org.gradle.jvmargs=-Xmx1536m` değerini 1024m'ye düşür; bellek azsa derleme yine de düşebilir.
- **Compose compiler / Kotlin uyuşmazlığı** → `app/build.gradle.kts` içindeki `kotlinCompilerExtensionVersion = "1.5.10"` Kotlin 1.9.22 ile eşleşmelidir; ikisini birlikte değiştir.

### Yol B — GitHub Actions (derleme sunucuda, telefonda yalnızca tarayıcı)

AndroidIDE işe yaramazsa. Bilgisayar gerekmez ama ücretsiz GitHub hesabı gerekir ve kaynak kod GitHub'a yüklenir (gizli tutmak istersen **private** depo aç).

1. github.com'da yeni depo oluştur.
2. ZIP içeriğini depoya yükle (mobil tarayıcıda "Add file → Upload files"; klasör yapısı bozulursa masaüstü modunu aç). `.github/workflows/build.yml` yerinde olmalı.
3. **Actions → Build debug APK → Run workflow.**
4. İş bitince **Artifacts → xpulse-debug-apk** indir, zip'in içinden APK'yı çıkar.

Bu workflow Ubuntu sunucusunda Android SDK 34 + Gradle 8.2 ile derler; AndroidIDE sınırlarından bağımsızdır. **Bu da denenmedi.**

### Yol C — Hiçbiri olmazsa

Derleme hatasını (log'un son 30 satırı) bana yapıştır; hatayı düzeltip projeyi güncellerim. Kod ilk derlemede hata verebilir; bu beklenen ve düzeltilebilir bir durumdur.

## Doğrulanması gerekenler (derleme sonrası)
- APK imzası: debug anahtarıyla otomatik imzalanır, yalnızca kişisel kurulum içindir.
- Paket adı: `com.xpulse.app.debug` (debug eki yüzünden).
