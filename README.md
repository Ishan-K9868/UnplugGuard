# UnplugGuard

Android anti-theft charger-unplug alarm built with Kotlin, Jetpack Compose, and **Material 3 Expressive** — zero ads, zero tracking, zero accounts.

## Download APK (v1.4.0 — 2.11 MB R8 Shrunk!)

[![Download UnplugGuard v1.4.0 APK](https://img.shields.io/badge/Download-v1.4.0%20APK%20(2.11%20MB)-00C258?style=for-the-badge&logo=android&logoColor=white)](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.4.0-release.apk)

- **Recommended (R8 Shrunk Release, 2.11 MB):** [UnplugGuard-v1.4.0-release.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.4.0-release.apk)
  - **SHA-256:** `5e8df21543f8475b6a75e102a397678025561566229827bcbd471224677bb195`
- **Debug Build (19.6 MB):** [UnplugGuard-debug.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-debug.apk)
  - **SHA-256:** `62c80773605078e6bf7e9c5e899ad355f8cfdbb7d05f3768ec51d31713e3e9b0`
- **What Changed:** See [CHANGELOG.md](CHANGELOG.md) for the full `v1.4.0` Remote Safe-Word details, adversarial audit fixes, and real-phone verification checklists.
- **GitHub Releases Page:** [Latest Release](https://github.com/Ishan-K9868/UnplugGuard/releases/latest)

### Quick Install Steps
1. Download **[UnplugGuard-v1.4.0-release.apk](https://github.com/Ishan-K9868/UnplugGuard/raw/main/releases/UnplugGuard-v1.4.0-release.apk)** on your Android phone and tap it to install (updates cleanly over `v1.1.0`/`v1.2.0`/`v1.3.0` with the same signing key).
2. Allow **Install unknown apps** for your browser / Files app if prompted (tap **More details → Install anyway** if Play Protect shows an unrecognized developer notice—normal for self-built APKs).
   - *Samsung One UI:* If **Auto Blocker** (*Settings → Security and privacy → Auto Blocker*) blocks sideloading, turn it off just for the install and turn it back on afterward.
3. On first launch, complete the **Setup Checklist** and accept the **Battery Optimization** popup (**Unrestricted**). On Samsung phones, also add UnplugGuard to *Device care → Battery → Background usage limits → Never auto sleeping apps*.
4. *(Optional)* Set a **Remote Safe-Word** in **Settings → Remote Safe-Word Alarm** so texting your secret word from a friend's phone rings the alarm even when unplugged. For sideloaded apps on Android 13–17, tap **App Info → ⋮ → Allow restricted settings** once first, then enable **UnplugGuard** in **Notification access**.
5. Turn on **Max Protection** if you want locked `0s` grace, auto re-arm on plug-in & screen-off, locked tone/strobe/vibrate, and warning + fingerprint/PIN auth required to disarm.
6. Tap **Test Everything** to run the 11-point diagnostic + live 3s siren/strobe/lock-screen blast test.

---

## Features

- **Remote Safe-Word Alarm** — watches all app notifications (WhatsApp, SMS, group chats, etc.) locally on-device for an exact case-insensitive match (strips trailing `.`, `!`, and `…`; ignores sentences & `?`) so a friend can trigger your alarm even when unplugged; zero notification data is stored or sent
- **Max Protection Mode** — locks `0s` instant trigger, auto re-arm on plug-in & screen-off, no replug cancel, strobe + vibrate ON, locked siren tone (and safe word once enabled), and requires **both** a warning dialog **and** fingerprint/PIN auth to disarm (including from the Quick Settings tile)
- **Test Everything (11-point self-test)** — checks grace delay, Max Protection, battery optimization, full-screen alert, notifications, DND/Total Silence, alarm audio stream, vibration motor, camera flash, lock-screen auth, and Remote Safe-Word Watch, plus a safe live 3s blast button
- **User-initiated In-App Updater** — tap the Update icon or **Settings → Update** to check GitHub Releases, verify package ID + version + SHA-256 signing certificate, and install (`INTERNET` and `REQUEST_INSTALL_PACKAGES` are used *only* when you tap Update — zero background network calls, ads, analytics, or accounts)
- **0% background drain when disarmed** (default) — listeners only run while armed (or in standby/Max Protection)
- **One-tap Pre-Sleep Check** — live 6-point readiness check (`0s` grace, battery optimization, full-screen alert, notifications, DND alarm override, alarm audio stream)
- **Offline Last Event log** — records timestamp, outcome, and duration locally in DataStore (e.g., `Last unplug: 02:41 AM • disarmed in 8s`)
- **Volume-button guard** — locks `STREAM_ALARM` to max and blocks Volume Down / Mute while ringing
- **Lock-screen wake + Biometric / PIN disarm** (`FragmentActivity` + shared `DeviceAuthHelper`)
- **Zero binary audio assets** — uses system default alarm URI with a programmatic dual-tone `AudioTrack` siren fallback
- **Quick Settings Tile** for 1-tap arm/disarm (routes through `MainActivity` auth+warning when Max Protection is ON)
- **Light (`Daylight Arcade`) & Dark (`Midnight Express`)** themes with optional Material You Dynamic Color
- **R8 shrunk release build** (`2.11 MB` vs `19.6 MB` debug) & **GitHub Actions CI/Release** (`.github/workflows/android.yml`)

## Build & Test

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
./gradlew assembleRelease
./gradlew lintDebug
```

Requires Android SDK 35 (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`) and JDK 17+.
