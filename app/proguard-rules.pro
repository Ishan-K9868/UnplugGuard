# Keep Android components referenced in AndroidManifest.xml
-keep class com.unplugguard.app.UnplugGuardApp { *; }
-keep class com.unplugguard.app.ui.MainActivity { *; }
-keep class com.unplugguard.app.ui.AlarmActivity { *; }
-keep class com.unplugguard.app.service.GuardForegroundService { *; }
-keep class com.unplugguard.app.service.GuardNotificationListenerService { *; }
-keep class com.unplugguard.app.service.GuardTileService { *; }

# Keep BiometricPrompt callbacks safe under R8
-keepclassmembers class androidx.biometric.** { *; }
