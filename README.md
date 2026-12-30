# UnplugGuard

100% offline Android anti-theft charger-unplug alarm built with Kotlin, Jetpack Compose, and **Material 3 Expressive**.

- **Zero `INTERNET` permission** — no ads, no analytics, no accounts
- **Instant trigger (`0s`)** or configurable `1s / 3s / 5s` grace period
- **Volume-button guard** — locks `STREAM_ALARM` to max and blocks Volume Down / Mute while ringing
- **Lock-screen wake + Biometric / PIN disarm** (`FragmentActivity` + `BiometricPrompt`)
- **Zero binary audio assets** — uses system default alarm URI with a programmatic dual-tone `AudioTrack` siren fallback
- **Quick Settings Tile** for 1-tap arm/disarm (requires unlock before disarming from lock screen)
- **Light (`Daylight Arcade`) & Dark (`Midnight Express`)** themes with optional Material You Dynamic Color

## Build & Test

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Requires Android SDK 35 (`minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`) and JDK 17+.
