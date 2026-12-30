# UnplugGuard

100% offline Android anti-theft charger-unplug alarm built with Kotlin, Jetpack Compose, and **Material 3 Expressive**.

## Download APK

[![Download UnplugGuard APK](https://img.shields.io/badge/Download-UnplugGuard--debug.apk-6B38FB?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-debug.apk)

- **Direct APK Download:** [UnplugGuard-debug.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-debug.apk) (~20 MB, v1.0.0)
- **GitHub Releases Page:** [Latest Release](https://github.com/Ishan-K9868/UnplugGuard/releases/latest)
- **SHA-256:** `d0c2e95cd5e55694971b711aa6321c8dcc4effd2c614908780cb27e7a3ecf0f0`

### Quick Install Steps
1. Download **[UnplugGuard-debug.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-debug.apk)** on your Android phone and tap it to install.
2. Allow **Install unknown apps** for your browser / Files app if prompted (tap **More details → Install anyway** if Play Protect shows an unrecognized developer notice—normal for self-built debug APKs).
   - *Samsung One UI:* If **Auto Blocker** (*Settings → Security and privacy → Auto Blocker*) blocks sideloading, turn it off just for the install and turn it back on afterward.
3. On first launch, complete the **Setup Checklist** and accept the **Battery Optimization** popup (**Unrestricted**). On Samsung phones, also add UnplugGuard to *Device care → Battery → Background usage limits → Never auto sleeping apps*.
4. Open **Settings** and select **`0s Instant`** before sleeping on a train, then tap **Test Siren (3s blast)** once while locked.

---

## Features

- **Zero `INTERNET` permission** — no ads, no analytics, no accounts
- **0% background drain when disarmed** (default) — listeners only run while armed (or in optional standby mode)
- **Instant trigger (`0s`)** or configurable `1s / 3s / 5s` grace period
- **Volume-button guard** — locks `STREAM_ALARM` to max and blocks Volume Down / Mute while ringing
- **Lock-screen wake + Biometric / PIN disarm** (`FragmentActivity` + `BiometricPrompt`)
- **Zero binary audio assets** — uses system default alarm URI with a programmatic dual-tone `AudioTrack` siren fallback
- **Optional Re-arm on Plug-In** toggle — auto-arms each time you plug in (ideal for multi-day train trips)
- **Optional Auto-Arm on Screen Off** toggle — auto-arms when locking your phone while charging
- **Quick Settings Tile** for 1-tap arm/disarm (requires unlock before disarming from lock screen)
- **Light (`Daylight Arcade`) & Dark (`Midnight Express`)** themes with optional Material You Dynamic Color

## Build & Test

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Requires Android SDK 35 (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`) and JDK 17+.
