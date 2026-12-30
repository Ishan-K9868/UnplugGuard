# Changelog

All notable changes to **UnplugGuard** (`com.unplugguard.app`).

---

## [1.4.0] — 2026-12-30 (Remote Safe-Word Notification Trigger)

Added the user-requested **Remote Safe-Word Trigger** so texting your custom safe word from any phone triggers the full UnplugGuard alarm (even when unplugged), plus fixed every finding from an independent adversarial subagent review (`#1`–`#14`).

### Permissions & Privacy
- **No new `<uses-permission>` entries added** (verified directly in the merged release manifest).
- Registered `GuardNotificationListenerService` with `android:exported="true"` and `android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"` (required for the Android system Notification Manager to bind; protected by the system signature permission).
- Notification contents and senders are inspected **strictly in memory on-device** — never logged, stored, or transmitted.

### New Features
1. **Remote Safe-Word Trigger (`SafeWordMatcher.kt`, `GuardNotificationListenerService.kt`):**
   - Watches **all app notifications** (WhatsApp, SMS, group chats, etc.) locally once you grant **Notification Access** and configure a custom safe word (blank/OFF by default — no hardcoded public word).
   - **Exact match only**, case-insensitive, trimmed, collapses internal whitespace runs, strips invisible Unicode/bidi characters (`\u200B`–`\u200F`, `\uFEFF`), and strips trailing `.`, `!`, and `…` (so `"stolen"`, `"Stolen."`, `"STOLEN!"`, `"Stolen…"` match in panic mode, while `"Stolen?"` and `"my bat was stolen"` are ignored).
   - Works **even when unplugged** (`IDLE`, `ARMED`, or `GRACE` → `ALARMING`); promotes any running 3s test alarm to a real locked alarm requiring authentication.
   - Ignores UnplugGuard's own notifications, ongoing/persistent notifications, group summaries, outgoing/self inline replies, stale notifications older than listener/arm time (or older than `120s`), and duplicate/reposted notifications (`SafeWordDedupeTracker` LRU + 4s cooldown for non-`MessagingStyle` reposts).
2. **Settings, Max Protection & Diagnostics (`GuardPreferences.kt`, `SettingsSheet.kt`, `HomeScreen.kt`, `PermissionHelper.kt`):**
   - Added **Remote Safe-Word Alarm** card in **Settings** with custom word input (surrogate-safe 64-char limit), atomic **Save & Enable** toggle, live match preview, and 1-tap **App Info** / **Allow Access** buttons with Android 13–17 sideloaded *Restricted settings* guidance.
   - When **Max Protection Mode** is ON and a safe word is configured & enabled, it is **locked** against tampering along with the other strict security controls.
   - Added compact **Safe-Word Watch ON** / **Safe-Word Setup Incomplete** status card on `HomeScreen` when enabled.
   - Added **11th row** (`safe_word`) to **Test Everything** (`PASS` when disabled/optional so `"All Systems Ready!"` isn't broken; `FAIL` with `FIX_NOTIFICATION_ACCESS` when enabled without access; `WARN` when enabled with blank word).
3. **Android 13–17 / Samsung One UI Setup Note:**
   - Sideloaded APKs hide Notification Access behind *Restricted settings* until unlocked once: open **App Info → ⋮ (top right) → Allow restricted settings**, then enable **UnplugGuard** in **Notification access**.

### Adversarial Review Fixes Applied Before Release
- **Critical (`#1`):** Removed silent `ALARMING` state mutation without audio when `GuardForegroundService.sendAction(ACTION_REMOTE_ALARM)` fails from the background; instead posts an urgent full-screen fallback notification with `AlarmActivity.EXTRA_REMOTE_TRIGGER = true` (handled in both `onCreate()` and `onNewIntent()`), and updated `restorePersistedStateIfNeeded()` to start the siren if `liveStatus == ALARMING && !alarmController.isActive`.
- **High (`#2`):** Fixed `PermissionHelper.isNotificationListenerEnabled()` to compare parsed `ComponentName.unflattenFromString(...)` entries (handles both shortened and full component names).
- **High (`#3`):** Fixed `GuardNotificationListenerService.isSelfMessage()` to treat `msg.person == null` as self (Android inline reply convention), compare `uri` in addition to `key`, compare `name` case-insensitively, and skip `EXTRA_TEXT` fallback when a self message was filtered out.
- **High (`#4`):** Replaced package-private `getMessagesFromBundleArray()` with public `NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)` and wrapped all bundle/text reads in `try/catch`.
- **High (`#5`):** Tracked `safeWordArmedAtMs`, failed closed when `listenerConnectedAtMs <= 0L`, and enforced `maxAgeMs = 120_000L` in `SafeWordMatcher.isFresh()`.
- **High (`#6`):** Added atomic `GuardPreferences.saveAndEnableSafeWord()` and wired `SettingsSheet`'s toggle ON to save & enable the drafted word in one DataStore edit (plus connected it in `MainActivity`).
- **High (`#7`):** Updated `GuardForegroundService.triggerRemoteSafeWordAlarm()` to return early if a real alarm is already active (preventing elapsed timer resets on duplicate triggers) while still canceling `testAutoStopJob`/`graceJob` and promoting test alarms.
- **Medium (`#8`–`#10`):** Kept **Test Everything** green when safe word is intentionally disabled; ensured `android:exported="true"` on `GuardNotificationListenerService`; added bounded `allowNonMessagingTrigger()` 4s cooldown for non-`MessagingStyle` reposts.
- **Low (`#11`–`#14`):** Normalized invisible Unicode (`\u200B`–`\u200F`, `\uFEFF`), ellipsis (`…`), and collapsed whitespace; added safe UTF-16 surrogate truncation in `setSafeWord()`; skipped blank `EXTRA_MESSAGES` cleanly to fallback; preserved `lastUnplugTimestampMs` when promoting from `GRACE`; added `GuardNotificationListenerService` keep rule to `app/proguard-rules.pro`; expanded `SafeWordMatcherTest` to cover all hardened edge cases.

### Real-Device Verification Checklist (S25 Ultra / Android 17)
1. Install `v1.4.0` over `v1.3.0`, open **Settings → Remote Safe-Word Alarm**, set a word (e.g. `stolen`), toggle ON, tap **App Info → ⋮ → Allow restricted settings**, then **Allow Access** and turn ON **UnplugGuard**.
2. Text `"stolen"` from a friend's phone (WhatsApp and SMS, even while **unplugged**) → confirm siren blasts at max volume with lock-screen wake and requires fingerprint/PIN to disarm.
3. Text `"Stolen!"` and `"Stolen."` → confirm they trigger.
4. Text `"my bat was stolen"` and `"Stolen?"` → confirm they are ignored.
5. Reply `"stolen"` inline from your own notification shade → confirm it does **not** self-trigger.
6. Confirm **Test Everything** shows **11** checks including **Remote Safe-Word Watch** (`PASS`).

### Limitations to Know
- Requires cellular/Wi-Fi connectivity on the phone to receive the message notification (Airplane Mode / no signal blocks incoming texts).
- Notifications inside isolated **Secure Folder / Work Profile** spaces may not be delivered to the main profile's Notification Listener.
- On Android 8.0–8.1 (API 26–27), `EXTRA_MESSAGING_PERSON` is unavailable for some older messaging apps.

### Build & Test Results
- `41/41` JVM unit tests passing (`BatteryStateHelperTest`: 2, `GuardEventAndCheckTest`: 3, `GuardRestorePlannerTest`: 5, `GuardStateMachineTest`: 15, `GuardStateRepositoryTest`: 4, `MaxProtectionAndSelfTestTest`: 3, `SafeWordMatcherTest`: 5, `UpdateCheckerLogicTest`: 4).
- `assembleDebug`, `assembleRelease` (**2.11 MB** / `2,214,023` bytes), `lintVitalRelease`, and `lintDebug` all passing with zero errors.
- Same signing cert SHA-256 as `v1.1.0`, `v1.2.0`, and `v1.3.0` (`9b935627615f9ca5f55b74c3bfe05fe9dbbc5a0da51005af7de5c197940d8468`).

---

## [1.3.0] — 2026-12-30 (Max Protection, Full Self-Test & In-App Updater)

Added the three requested features, plus fixed **every** legitimate finding from an independent adversarial subagent review (`M1`–`M7`, `S1`–`S4`, `U1`–`U7`).

### Permission Change (User-Requested)
- Added `INTERNET` and `REQUEST_INSTALL_PACKAGES` (plus non-exported `FileProvider` scoped to `cacheDir/updates/`) **solely** for the user-initiated **Check for Update** button. There are **zero** background network calls, ads, analytics, or accounts.
- Updated the HomeScreen bento tile honestly from `OFFLINE / Zero internet` to `PRIVATE / No ads · manual update`.

### New Features
1. **Max Protection Mode (`GuardPreferences`, `GuardSettings.effective()`, `HomeScreen`, `SettingsSheet`, `GuardTileService`):**
   - One-tap toggle locks `0s` instant grace, `rearmOnPlugIn = true`, `autoArmOnScreenOff = true`, `disarmOnReplug = false`, `strobe = true`, `vibrate = true`, **and** locks the siren tone picker.
   - Disarming `ARMED`/`GRACE` or turning off **Max Protection** requires **both** a warning dialog **and** biometric/PIN verification via shared `DeviceAuthHelper`.
   - Quick Settings tile routes `ARMED`/`GRACE` taps through `MainActivity` (`EXTRA_REQUEST_DISARM = true`) so it can never bypass the warning + auth prompt.
   - Turning Max Protection ON immediately arms if plugged in (or starts standby if unplugged) and opens the diagnostic sheet if any OS prerequisite (including screen lock `isDeviceSecure`) is missing.
2. **Test Everything (`SystemSelfTest.kt`, `SelfTestSheet.kt`, `PermissionHelper.runFullSelfTest()`):**
   - Runs a 10-point diagnostic (0s grace, Max Protection, unrestricted battery, full-screen alert, notifications, DND/Total Silence, alarm audio stream incl. `alarmVol == 0` / fixed volume, vibration motor, camera flash, and `isDeviceSecure` lock-screen auth) with 1-tap fix buttons.
   - Includes a **Run Live 3s Siren + Strobe + Lock Blast** button (disabled while armed so it can never disturb an active guard).
3. **In-App GitHub Release Auto-Updater (`UpdateCheckerLogic.kt`, `AppUpdater.kt`, `res/xml/file_paths.xml`):**
   - Strictly user-initiated via header icon button or **Settings → Update (v1.3.0)**.
   - Checks `api.github.com/repos/Ishan-K9868/UnplugGuard/releases/latest` (1 MB JSON cap), enforces HTTPS + strict repo/path allowlisting (`github.com`, `api.github.com`, `raw.githubusercontent.com/Ishan-K9868/UnplugGuard/main/releases/`, and GitHub CDN), rejects `userInfo` and non-443 ports, and validates strict semver tags before building any fallback URL.
   - Verifies package name, strictly newer `versionCode` (fail-closed if own package info unavailable), **and SHA-256 signing certificate match** (`GET_SIGNING_CERTIFICATES` / `GET_SIGNATURES` + `MessageDigest.isEqual`) before launching the Android package installer.
   - Includes a Cancel button with proper coroutine cancellation, `MY_PACKAGE_REPLACED` cache cleanup in `BootReceiver`, and browser fallback.

### Adversarial Review Fixes Applied Before Release
- **Critical (`M1`):** Fixed cold-launch Max Protection disarm bypass (`MainActivity` now collects `settingsFlow` with `initialValue = null`, fails closed to requiring warning + auth until loaded, checks `settings.maxProtection || uiState.maxProtectionEnabled`, and re-reads DataStore before unauthenticated `ACTION_DISARM`).
- **Critical (`U1`):** Added full SHA-256 signing certificate verification to `AppUpdater` (and re-verifies in `onResume()` after granting install permission) so UI only claims `"Verified"` when signer digests actually match.
- **High (`U2`–`U4`):** Added `raw.githubusercontent.com` path-pinned fallback host, rejected `userInfo`/non-443 ports, used `uri.toURL()` directly, and validated strict `^\d+\.\d+\.\d+$` semver tags.
- **High (`M2`, `M3`):** Locked the siren tone picker and guarded individual `GuardPreferences` setters while `MAX_PROTECTION == true`; made `GuardTileService` fail closed via DataStore (`readMaxProtectionFailClosed()`); ensured `GuardForegroundService.handleStartAction(ACTION_ARM)` refreshes settings and restores persisted `ALARMING`/`GRACE` before accepting `ACTION_ARM`.
- **Medium/Low (`M4`–`M7`, `S1`–`S4`, `U5`–`U7`):** Saved `pendingAuthAction`/confirm dialogs across rotation in `onSaveInstanceState`, added `onCancel` and removed sticky retry errors in `DeviceAuthHelper`, checked `isDeviceSecure` when enabling Max Protection, surfaced FGS start failures, cached vibrator/flash probes + refreshed `isDeviceSecure` in `onResume()`, warned on `alarmVol == 0`/fixed volume, rethrew `CancellationException` + `ensureActive()` + throttled progress updates, cleaned cached APK on update, fixed `SettingsSheet` stacking and `HomeScreen` Switch a11y, and replaced deprecated `Icons.Rounded.FactCheck` with `Icons.AutoMirrored.Rounded.FactCheck`.

### Build & Test Results
- `34/34` JVM unit tests passing (`BatteryStateHelperTest`, `GuardEventAndCheckTest`, `GuardRestorePlannerTest`, `GuardStateMachineTest`, `GuardStateRepositoryTest`, `MaxProtectionAndSelfTestTest`, `UpdateCheckerLogicTest`).
- `assembleDebug`, `assembleRelease` (**1.96 MB** / `2,058,211` bytes), `lintVitalRelease`, and `lintDebug` all passing with zero warnings/errors.
- Same signing cert SHA-256 as `v1.1.0` and `v1.2.0` (`9b935627615f9ca5f55b74c3bfe05fe9dbbc5a0da51005af7de5c197940d8468`).

---

## [1.2.0] — 2026-12-30 (Security, Reliability & Adversarial Audit Release)

Comprehensive fix release addressing all 16 findings from the external code review of `v1.1.0` (`3f047f4`), 6 additional audit findings (`E1`–`E6`), **and** every finding caught during an independent adversarial subagent review of the fixes before release.

### Invariants Verified
- **Zero `INTERNET` / `ACCESS_NETWORK_STATE` permission** — verified directly in the merged release manifest (`app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml`).
- **No ads, analytics, or accounts.**
- **Replugging never silences an active `ALARMING` state.**
- **Disarming an active alarm on a secured phone always requires authentication** (biometric or PIN/pattern/password).
- **Build & Test Results:** `27/27` JVM unit tests passing, `assembleDebug`, `assembleRelease` (R8 shrunk, **1.91 MB** / `1,998,411` bytes), `lintVitalRelease`, and `lintDebug` all passing with zero errors.

---

### Fixes by Commit (Review Findings `#1`–`#16` & `E1`–`E6`)

| Commit | Issue(s) | Summary |
| :--- | :--- | :--- |
| `70bb7b7` | `#3` (High), `E1` (High) | Block **Test Siren** whenever guard is not `IDLE` (`GuardStateMachine.startTestAlarm()`, disabled button in `HomeScreen.kt`, guard in `GuardForegroundService.startTestAlarmSequence()`). Call `GuardStateRepository.startTestAlarm()` synchronously before launching `AlarmActivity` (with rollback on error) so `AlarmActivity` never immediately closes on launch. |
| `9a5d9a1` | `#1` (High), `#12` (Low) | Persist active guard status (`ACTIVE_GUARD_STATUS`), unplug timestamp (`ACTIVE_UNPLUG_TS`), and original alarm volume (`SAVED_ALARM_VOLUME`) in DataStore via `GuardPreferences` and serialized `UnplugGuardApp.appScope` (`Dispatchers.IO.limitedParallelism(1)`). Add pure-Kotlin `GuardRestorePlanner` to recover `ALARMING`, `GRACE` (remaining seconds or immediate alarm), `ARMED` (stay armed or trigger grace/alarm if unplugged), and `IDLE` (standby or stop) after process death. Restore orphaned `SAVED_ALARM_VOLUME` when restarting into `IDLE`. Await initial `settingsFlow.first()` via `CompletableDeferred` + `commandMutex` before handling `onStartCommand()` actions so zero stale default settings are used. Test alarms never persist `ALARMING`. |
| `0a513b7` | `#2` (High) | Hold a dedicated non-reference-counted `PARTIAL_WAKE_LOCK` (`UnplugGuard:GraceWakeLock`, timeout `(graceSec + 5) * 1000L`) across the entire grace countdown. In `triggerAlarm()`, acquire the alarm wake lock inside `AlarmController.start()` **before** releasing `graceWakeLock` for zero gap. |
| `cb73281` | `#4` (High), `E2` (Low) | Keep `SPECIAL_USE` standby alive in `disarmAndStop()` when `rearmOnPlugIn || autoArmOnScreenOff` is enabled (previously dropped `autoArmOnScreenOff` after one disarm). Fix `IDLE` notification copy to accurately show Standby text for `autoArmOnScreenOff`, `rearmOnPlugIn`, or both together. |
| `c9c4fdb` | `#6a` (High), `#6b` (High) | Check `KeyguardManager.isDeviceSecure` first in `AlarmActivity.requestBiometricDisarm()` — if genuinely unsecured (`false`), disarm immediately instead of dead-ending on API 30+. On API 26–29 with PIN/pattern/password and no enrolled biometric, fall back directly to `createConfirmDeviceCredentialIntent` via `ActivityResultContracts.StartActivityForResult`. On biometric error codes (`ERROR_NO_DEVICE_CREDENTIAL`, `ERROR_NO_BIOMETRICS`, `ERROR_HW_NOT_PRESENT`, `ERROR_HW_UNAVAILABLE`, `ERROR_SECURITY_UPDATE_REQUIRED`), re-check `isDeviceSecure` and fall back to device credential without ever bypassing auth on a secured device. |
| `58d8eca` | `#8` (Medium), `E3` (Medium), `E6` (Low) | Tag both alarm and grace pulse vibrations with `VibrationAttributes.USAGE_ALARM` (API 33+) or `AudioAttributes.USAGE_ALARM` (API 26–32) so background vibration isn't dropped. Request `AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE` (with `alarmAudioAttributes`) on alarm start and abandon on stop so music/Spotify pauses cleanly. Apply a 64-sample linear fade-in/fade-out taper at `AudioTrack` loop boundaries to reduce seam clicks. |
| `0c60d65` | `#7` (Medium), `E5` (Low) | Replace boolean DND result with `DndAlarmStatus` (`ALLOWED`, `BLOCKED`, `UNKNOWN`). Return `UNKNOWN` (amber) instead of faking green when `interruptionFilter` is unknown or `getNotificationPolicy()` throws `SecurityException` (Android 8–9). Update `PreSleepCheckSheet` copy to honestly note per-mode Sleep overrides and Total Silence. Document on `setBypassDnd(true)` that it only takes effect if DND policy access is granted (while `USAGE_ALARM` audio handles Silent, Vibrate, and standard DND). |
| `df6716b` | `#13` (Low) | Write `LastGuardEvent` on `UnplugGuardApp.appScope` inside `withContext(NonCancellable)` so `Service.onDestroy()` right after `stopSelf()` never cancels the DataStore write. |
| `4640c85` | `#10` (Design Choice) | Per user decision: when the opt-in **"Cancel Countdown on Replug (Grace Only)"** toggle is ON and the charger is replugged during `GRACE`, transition **`GRACE -> ARMED`** (cancel countdown, stay armed watching the cable) instead of `IDLE`. Updated `LastGuardEvent` summary wording (`• stayed armed`) and `SettingsSheet` label/subtitle. Replugging during `ALARMING` still never silences the alarm. |
| `e0f1064` | `#11` (Low), `#14` (Low), `E4` (Low) | Declare `android.service.quicksettings.ACTIVE_TILE=true` on `GuardTileService`, pass target `overrideStatus` on optimistic tile refresh, and wrap tile `sendAction()` in `try/catch` (opening `MainActivity` if the OS blocks background FGS start). Extract pure-Kotlin `BatteryStateHelper.isPluggedIn(plugged)` (`EXTRA_PLUGGED != 0` strictly, no `BATTERY_STATUS_CHARGING/FULL` fallback) across `GuardForegroundService`, `GuardTileService`, and `MainActivity`. Separate `LaunchedEffect(settings.toneUri)` from the battery-dialog effect in `MainActivity`. |
| `85f1225` | `#5` (High) | Add `RECEIVE_BOOT_COMPLETED` permission and non-exported `BootReceiver` (`ACTION_BOOT_COMPLETED`, `ACTION_MY_PACKAGE_REPLACED`) using `goAsync()` on `UnplugGuardApp.appScope` to send `ACTION_RESTORE` when standby modes, persisted guard state, or an orphaned saved alarm volume need recovery. Call `ACTION_RESTORE` from `MainActivity.onCreate()` too so opening the app recovers after a manual Force Stop. |
| `0d5d1c8` | `#9` (Medium) | Bump to `versionCode = 3`, `versionName = "1.2.0"`. Configure optional `release` signing config in `app/build.gradle.kts` from env vars (`RELEASE_KEYSTORE_PATH`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`). Update `.github/workflows/android.yml` to decode optional GitHub Secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`) and scope `permissions: contents: write` to the `release` job only (workflow default is `contents: read`). |
| `30c898e` | `#16` (Low) | Expand unit tests with `GuardRestorePlannerTest` (5 tests), `BatteryStateHelperTest` (2 tests), updated `GuardStateMachineTest` (`GRACE -> ARMED` + `restoreStatus`, 14 tests), and updated `GuardEventAndCheckTest` (`DndAlarmStatus` + replug wording, 3 tests). |

---

### Additional Fixes from Independent Adversarial Subagent Review

An independent read-only review subagent audited `3f047f4..30c898e` specifically looking for bypasses, races, Android 15+ restrictions, and edge cases. Every legitimate issue it raised was fixed before release:

| Commit | Severity | Fix |
| :--- | :--- | :--- |
| `8f2eed8` | **Critical** | Fixed `GuardStateRepository.startTestAlarm()` unconditionally setting `isTestAlarm = true` even when `stateMachine.startTestAlarm()` rejected the call (`prev != IDLE`). Previously, a 1-frame-stale tap right as a real unplug fired could flip `isTestAlarm = true` and auto-disarm the **real** alarm after 3 seconds with zero authentication. Also guarded `arm()`, `onPowerDisconnected()`, and `onGraceExpired()` so rejected calls never clear `isTestAlarm`, cleared `graceRemainingSec = 0` on `GRACE -> ARMED`, committed the missing `kotlinx.coroutines.flow.first` import in `MainActivity.kt`, tightened `onTestAlarm` to require `outcome.previous == IDLE && outcome.next == ALARMING`, fixed stale Compose `settings` capture during rapid double-toggle of standby flags, and added `GuardStateRepositoryTest` (3 tests). |
| `04214c2` | **High / Medium** | (1) Android 15+ (`targetSdk = 35`) disallows starting/upgrading to `FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK` from `BOOT_COMPLETED`. Added `try/catch` fallback in `promoteToForeground(includeMediaPlayback = true)` to stay on `SPECIAL_USE` so `AlarmController` (`USAGE_ALARM`) and the full-screen alarm notification still fire after reboot. (2) Serialized **all** non-`ACTION_BATTERY_CHANGED` broadcasts through `commandMutex` so out-of-order unplug/replug or drops during `ACTION_RESTORE` cannot happen (with `Dispatchers.Main.immediate`, uncontended calls still execute synchronously). (3) Tracked `lastPersistJob` and awaited it before reading DataStore in `restorePersistedStateIfNeeded()`, and awaited `clearPersistedGuardState().join()` inside `disarmAndStop()` (after silencing audio immediately) so a subsequent `ACTION_RESTORE` never reads stale `ARMED`/`ALARMING`. (4) Serialized `testAutoStopJob` via `commandMutex` and switched `stopSelf()` to `stopSelfResult(startId)` (removing foreground notification only when `startId == latestStartId`) so a finishing disarm cannot kill a newer `ACTION_ARM`. (5) Refreshed the QS tile when `ACTION_ARM` fails or `RestoreAction.StopService` runs, and updated the persistent notification whenever `settingsFlow` changes. |
| `015bec4` | **Medium / Low** | Added `ERROR_LOCKOUT` and `ERROR_LOCKOUT_PERMANENT` to `AlarmActivity`'s device-credential fallback so 5 failed fingerprint scans don't trap a groggy legitimate user. On cold-process launch from an alarm notification, check DataStore before auto-finishing on frame-1 `IDLE` (and trigger `ACTION_RESTORE` if still persisted). Guarded `disarmAlarmAndClose()` `sendAction()` with `try/catch` and dropped deprecated `FLAG_DISMISS_KEYGUARD` on API 27+. |
| `b346f23` | **Medium** | Scoped `RELEASE_KEYSTORE_*` env vars directly to the `assembleRelease` step in `.github/workflows/android.yml` instead of exporting them to `$GITHUB_ENV` for subsequent steps, emit a `::warning::` when secrets are absent, and added optional `REQUIRE_RELEASE_SIGNING=true` guard in `app/build.gradle.kts` to fail closed on strict release builds. |

---

### Signing Key & One-Time Uninstall Note (`#9`)
- `releases/UnplugGuard-v1.2.0-release.apk` is signed with the same certificate SHA-256 (`9b935627615f9ca5f55b74c3bfe05fe9dbbc5a0da51005af7de5c197940d8468`) as `releases/UnplugGuard-v1.1.0-release.apk`, so updating from `v1.1.0` to `v1.2.0` works in-place without uninstalling.
- **When you switch to your own private release keystore** (recommended before distributing broadly): generate a keystore offline (never commit it), add `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` in GitHub *Settings → Secrets and variables → Actions* (and optionally set `REQUIRE_RELEASE_SIGNING=true`), then **uninstall the old debug-signed app once** on your phone before installing the privately signed APK.

### Known Device / Platform Notes (`#15`, Not Code Bugs)
- **Total Silence vs DND / Sleep / Silent:** UnplugGuard uses `USAGE_ALARM` audio + max `STREAM_ALARM` lock + `VibrationAttributes.USAGE_ALARM` + exclusive alarm audio focus, so it cuts through Silent, Vibrate, and standard DND automatically. Only **Total Silence** (`INTERRUPTION_FILTER_NONE`) or custom One UI Sleep Modes that explicitly uncheck "Alarms" can mute alarm streams at the OS level.
- **Charging limits (e.g., Protect Battery 80% / Adaptive Charging):** Verify on your specific phone that reaching the cap does not emit `ACTION_POWER_DISCONNECTED`.
- **Direct Boot:** `BootReceiver` handles `ACTION_BOOT_COMPLETED` (after first unlock) because DataStore uses credential-encrypted storage.

---

### Real-Phone Verification Checklist (Before vs After)

1. **`#3` / `E1` / Critical test-alarm hijack — Test Siren safety**
   - *Before:* Tapping Test Siren while `ARMED`/`GRACE` disarmed your guard after 3s with no auth; occasionally the test screen closed immediately.
   - *After:* Plug in → Arm → **Test Siren** button is disabled (`"Disarm first to test siren"`). Disarm → tap Test Siren → alarm screen opens cleanly, blasts for 3s, and stops back to `IDLE`.
2. **`#1` / `#12` — Process death persistence & settings race**
   - *Before:* Killing the app process while armed wiped armed state, active alarm, and original alarm volume. Rapid start could briefly show `"Grace: 3s"` instead of `0s`.
   - *After:* Set Grace to `0s`, lower alarm volume to ~30%, plug in, arm, then kill the app from ADB (`adb shell am kill com.unplugguard.app` — **not** Force Stop) and reopen. Guard stays `ARMED` (or triggers immediately if unplugged). While `ALARMING`, verify volume restores to ~30% after biometric/PIN disarm.
3. **`#2` — Grace wake lock**
   - *Before:* With `Grace = 5s`, locking the screen could let CPU sleep delay the siren.
   - *After:* Set Grace to `5s`, arm, turn screen off for 30s, unplug — siren must fire right at 5s with screen still off.
4. **`#4` / `E2` — Auto-Arm on Screen Off persistence**
   - *Before:* With only Auto-Arm on Screen Off enabled, disarming once killed the service and notification; next screen-off didn't arm.
   - *After:* Turn ON only Auto-Arm on Screen Off → arm → disarm → verify persistent notification still reads `"UnplugGuard Standby — Will auto-arm when screen turns off while charging."` → plug in and lock screen → guard arms automatically.
5. **`#5` — Reboot / update recovery**
   - *Before:* Rebooting or updating stopped standby modes until you manually toggled them off and on.
   - *After:* Enable Re-arm on Plug-In (or Auto-Arm on Screen Off), reboot phone, unlock once — wait ~10s and confirm the Standby notification returns automatically. After a manual Force Stop, opening UnplugGuard restores Standby automatically.
6. **`#6` & lockout fallback — Disarm auth**
   - *Before:* API 26–29 PIN-only devices dead-ended; API 30+ unsecured devices dead-ended; 5 failed fingerprints could trap the user.
   - *After:* Trigger alarm on a secured phone → verify fingerprint/PIN unlocks and disarms. Test 5 failed scans (if convenient) → confirm PIN fallback appears. On a test phone with no screen lock → confirm tapping Unlock to Disarm stops the alarm immediately.
7. **`#7` / `E5` — Honest DND check**
   - *Before:* DND check silently returned green on `SecurityException` or unknown filter.
   - *After:* Toggle DND to Total Silence → Pre-Sleep Check shows **amber** (`"Total Silence or DND blocks alarms"`). In standard DND with Alarms allowed → rings loudly even while DND/Sleep/Silent is active.
8. **`#8` / `E3` — Background vibration & audio focus**
   - *Before:* Vibration could be dropped in background; music kept playing under the siren.
   - *After:* Start music/YouTube on speaker, arm, lock screen, unplug — music pauses immediately, siren blasts at max volume, and vibration fires reliably.
9. **`#10` — Replug during grace stays `ARMED`**
   - *Before:* Opt-in replug during grace dropped guard to `IDLE`.
   - *After:* Set Grace `5s`, turn ON **"Cancel Countdown on Replug (Grace Only)"**, arm, unplug, wait 1–2s, replug → countdown cancels, guard **stays `ARMED`**, and Last Event reads `• stayed armed`. Unplug a second time → countdown starts again. (And replugging after the siren starts NEVER silences it.)
10. **`#11` / `#14` — QS tile & charging detection**
    - *Before:* Tile could stay stale; `BATTERY_STATUS_CHARGING/FULL` could briefly allow arming while unplugged.
    - *After:* Add the UnplugGuard Quick Settings tile, plug in, tap tile → updates immediately to `Armed`. Lock screen, tap tile → prompts unlock before disarming. Unplug → tile immediately disables arming and opens the app when tapped.
11. **`#13` — Last Event durability**
    - *Before:* Disarming with standby OFF could cancel the DataStore write in `onDestroy()`.
    - *After:* Turn both standby toggles OFF, trigger alarm, disarm, immediately reopen app → confirm Last Event banner shows the unplug time and duration.

---

## [1.1.0] — 2026-12-30

- One-tap **Pre-Sleep Check** sheet (6 readiness checks).
- Offline **Last Event** log in DataStore.
- R8 shrinking & resource shrinking (`2.0 MB` release APK).
- GitHub Actions CI & release workflow (`.github/workflows/android.yml`).

## [1.0.0] — 2026-12-30

- Initial offline anti-theft charger-unplug alarm in Kotlin + Jetpack Compose + Material 3 Expressive (`Daylight Arcade` light & `Midnight Express` dark themes, optional Dynamic Color).
- Optional **Re-arm on Plug-In** and **Auto-Arm on Screen Off** standby modes.
- Quick Settings Tile, lock-screen `AlarmActivity` with `BiometricPrompt` disarm, volume-button guard, flashlight strobe, vibration, and dual-tone `AudioTrack` siren fallback.
