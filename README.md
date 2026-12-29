# SAMQIBLA 2027

Android 8.0+ kıble bulma uygulaması (Kotlin, Jetpack Compose). Ücretsiz, reklamsız.

## APK derleme: Android Studio
1. Güncel Android Studio ile bu klasörü açın, Gradle eşitlemesini bekleyin (internet gerekir).
2. Build > Build APK(s).
3. APK: `app/build/outputs/apk/debug/app-debug.apk`

## APK derleme: yalnızca GitHub (telefondan da olur)
1. GitHub'da yeni bir depo açın ve `SAMQIBLA2027.zip` dosyasını olduğu gibi yükleyin.
2. Add file > Create new file, ad: `.github/workflows/apk.yml`, içine `apk.yml` dosyasını yapıştırıp kaydedin.
3. Actions sekmesinde derleme bitince `SAMQIBLA2027-apk` dosyasını indirin, açın ve APK'yı kurun.

## Test listesi (gerçek telefonda)
- Konum izni: verildiğinde ve reddedildiğinde.
- İnternet kapalı, GPS açık: açı ve uzaklık görünmeli.
- Açık alanda, metalden uzakta: ok yönünü güvenilir bir kaynakla karşılaştırın.
- Telefonu mıknatısa yaklaştırın: parazit uyarısı çıkmalı.

## Notlar
- Şehir adı Android'in Geocoder servisinden gelir, genellikle internet gerektirir. Kıble hesabı gerektirmez.
- Telefon pusulaları birkaç derece sapabilir.
- Üretilen APK bir "debug" sürümdür. Google Play için kendi anahtarınızla imzalı sürüm gerekir.
