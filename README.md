# UnplugGuard

100% offline Android anti-theft charger-unplug alarm built with Kotlin, Jetpack Compose, and **Material 3 Expressive**.

## Download APK (v1.2.0 — 1.9 MB R8 Shrunk!)

[![Download UnplugGuard v1.2.0 APK](https://img.shields.io/badge/Download-v1.2.0%20APK%20(1.9%20MB)-00C258?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.2.0-release.apk)

- **Recommended (R8 Shrunk Release, 1.91 MB):** [UnplugGuard-v1.2.0-release.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.2.0-release.apk)
  - **SHA-256:** `66c5c0134156fbedca775e3e66e2f0b4d1c80688f11455a0341e5730487ee657`
- **Debug Build (20 MB):** [UnplugGuard-debug.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-debug.apk)
  - **SHA-256:** `81dc0d0457bd2b7392a985d6e80800bde2f295331f3f4a516b6e106c83aafa3d`
- **What Changed:** See [CHANGELOG.md](CHANGELOG.md) for the full `v1.2.0` hardening list, commit SHAs, adversarial audit fixes, and real-phone verification checklist.
- **GitHub Releases Page:** [Latest Release](https://github.com/Ishan-K9868/UnplugGuard/releases/latest)

### Quick Install Steps
1. Download **[UnplugGuard-v1.2.0-release.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.2.0-release.apk)** on your Android phone and tap it to install (updates cleanly over `v1.1.0` with the same signing key).
2. Allow **Install unknown apps** for your browser / Files app if prompted (tap **More details → Install anyway** if Play Protect shows an unrecognized developer notice—normal for self-built APKs).
   - *Samsung One UI:* If **Auto Blocker** (*Settings → Security and privacy → Auto Blocker*) blocks sideloading, turn it off just for the install and turn it back on afterward.
3. On first launch, complete the **Setup Checklist** and accept the **Battery Optimization** popup (**Unrestricted**). On Samsung phones, also add UnplugGuard to *Device care → Battery → Background usage limits → Never auto sleeping apps*.
4. Tap the **Pre-Sleep Check** card before sleeping to verify all 6 items (`0s` grace, battery, full-screen alert, notifications, DND allows alarms, and alarm audio stream), then test **Test Siren (3s blast)** once while locked.

---

## Features

- **Zero `INTERNET` permission** — no ads, no analytics, no accounts
- **0% background drain when disarmed** (default) — listeners only run while armed (or in optional standby mode)
- **One-tap Pre-Sleep Check** — live 6-point readiness check (`0s` grace, battery optimization, full-screen alert, notifications, DND alarm override, alarm audio stream)
- **Offline Last Event log** — records timestamp, outcome, and duration locally in DataStore (e.g., `Last unplug: 02:41 AM • disarmed in 8s`)
- **Instant trigger (`0s`)** or configurable `1s / 3s / 5s` grace period
- **Volume-button guard** — locks `STREAM_ALARM` to max and blocks Volume Down / Mute while ringing
- **Lock-screen wake + Biometric / PIN disarm** (`FragmentActivity` + `BiometricPrompt`)
- **Zero binary audio assets** — uses system default alarm URI with a programmatic dual-tone `AudioTrack` siren fallback
- **Optional Re-arm on Plug-In** toggle — auto-arms each time you plug in (ideal for multi-day train trips)
- **Optional Auto-Arm on Screen Off** toggle — auto-arms when locking your phone while charging
- **Quick Settings Tile** for 1-tap arm/disarm (requires unlock before disarming from lock screen)
- **Light (`Daylight Arcade`) & Dark (`Midnight Express`)** themes with optional Material You Dynamic Color
- **R8 shrunk release build** (`2.0 MB` vs `20 MB` debug) & **GitHub Actions CI/Release** (`.github/workflows/android.yml`)

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew lintDebug
```

Requires Android SDK 35 (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`) and JDK 17+.
