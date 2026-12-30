package com.unplugguard.app.ui

import android.Manifest
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.GuardStateRepository
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.ThemeMode
import com.unplugguard.app.service.GuardForegroundService
import com.unplugguard.app.ui.theme.UnplugGuardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {

    private lateinit var preferences: GuardPreferences
    private var permissionState = mutableStateOf(
        PermissionStatus(
            notificationsGranted = true,
            fullScreenIntentGranted = true,
            batteryUnrestricted = true
        )
    )
    private var showBatteryDialogState = mutableStateOf(false)
    private var customToneTitleState = mutableStateOf<String?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refreshPermissions()
    }

    private val ringtonePickerLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val uriString = uri?.toString().orEmpty()
            customToneTitleState.value = uri?.let { resolveRingtoneTitle(it) }
            lifecycleScope.launch {
                preferences.setToneUri(uriString)
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            syncBatteryFromIntent(intent)
        }
    }
    private var batteryReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        preferences = GuardPreferences(applicationContext)
        refreshPermissions()
        restoreStandbyOrActiveGuardIfNeeded()

        setContent {
            val scope = rememberCoroutineScope()
            val settings by preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = GuardSettings())
            val isDarkNow = when (settings.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            UnplugGuardTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.useDynamicColor
            ) {
                val uiState by GuardStateRepository.state.collectAsStateWithLifecycle()
                val permissionStatus by permissionState
                var showSettings by remember { mutableStateOf(false) }
                var showPreSleepCheck by remember { mutableStateOf(false) }
                val showBatteryDialog by showBatteryDialogState
                val customToneTitle by customToneTitleState

                // Prompt user once on launch with the requested battery-optimization popup
                // if optimization is still enabled and they haven't dismissed it.
                LaunchedEffect(permissionStatus.batteryUnrestricted, settings.batteryPopupDismissed) {
                    if (!permissionStatus.batteryUnrestricted && !settings.batteryPopupDismissed) {
                        showBatteryDialogState.value = true
                    }
                }

                LaunchedEffect(settings.toneUri) {
                    customToneTitleState.value = if (
                        settings.toneUri.isNotBlank() &&
                        settings.toneUri != GuardPreferences.TONE_BUILTIN_SIREN
                    ) {
                        resolveRingtoneTitle(Uri.parse(settings.toneUri))
                    } else {
                        null
                    }
                }

                HomeScreen(
                    uiState = uiState,
                    settings = settings,
                    permissionStatus = permissionStatus,
                    isDarkTheme = isDarkNow,
                    onArmOrDisarm = {
                        when (uiState.guardStatus) {
                            GuardStatus.IDLE -> {
                                if (uiState.isCharging) {
                                    GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_ARM)
                                }
                            }
                            GuardStatus.ARMED, GuardStatus.GRACE -> {
                                GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_DISARM)
                            }
                            GuardStatus.ALARMING -> {
                                startActivity(
                                    Intent(this, AlarmActivity::class.java).apply {
                                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                    }
                                )
                            }
                        }
                    },
                    onTestAlarm = {
                        if (uiState.guardStatus == GuardStatus.IDLE) {
                            val outcome = GuardStateRepository.startTestAlarm()
                            if (outcome.previous == GuardStatus.IDLE && outcome.next == GuardStatus.ALARMING) {
                                try {
                                    GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_TEST_ALARM)
                                    startActivity(
                                        Intent(this, AlarmActivity::class.java).apply {
                                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                                            putExtra(AlarmActivity.EXTRA_IS_TEST, true)
                                        }
                                    )
                                } catch (_: Exception) {
                                    GuardStateRepository.disarm()
                                }
                            }
                        }
                    },
                    onOpenSettings = { showSettings = true },
                    onOpenPreSleepCheck = {
                        refreshPermissions()
                        showPreSleepCheck = true
                    },
                    onClearLastEvent = {
                        scope.launch { preferences.clearLastEvent() }
                    },
                    onToggleDarkMode = {
                        val nextMode = if (isDarkNow) ThemeMode.LIGHT else ThemeMode.DARK
                        scope.launch { preferences.setThemeMode(nextMode) }
                    },
                    onFixNotifications = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !permissionStatus.notificationsGranted
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.notificationSettingsIntent(this)
                            )
                        }
                    },
                    onFixFullScreenIntent = {
                        PermissionHelper.launchSafely(
                            this,
                            PermissionHelper.fullScreenIntentSettingsIntent(this),
                            PermissionHelper.appDetailsSettingsIntent(this)
                        )
                    },
                    onFixBatteryOptimization = {
                        showBatteryDialogState.value = true
                    }
                )

                if (showPreSleepCheck) {
                    PreSleepCheckSheet(
                        uiState = uiState,
                        graceSec = settings.graceSec,
                        permissionStatus = permissionStatus,
                        onDismiss = { showPreSleepCheck = false },
                        onRefresh = { refreshPermissions() },
                        onSetZeroGrace = { scope.launch { preferences.setGraceSec(0) } },
                        onFixBattery = {
                            showPreSleepCheck = false
                            showBatteryDialogState.value = true
                        },
                        onFixFullScreenIntent = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.fullScreenIntentSettingsIntent(this),
                                PermissionHelper.appDetailsSettingsIntent(this)
                            )
                        },
                        onFixNotifications = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                !permissionStatus.notificationsGranted
                            ) {
                                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.notificationSettingsIntent(this)
                                )
                            }
                        },
                        onFixDnd = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.dndSettingsIntent(),
                                PermissionHelper.soundSettingsIntent()
                            )
                        },
                        onFixAlarmStream = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.soundSettingsIntent()
                            )
                        },
                        onArmNow = {
                            if (uiState.isCharging && uiState.guardStatus == GuardStatus.IDLE) {
                                GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_ARM)
                            }
                        }
                    )
                }

                if (showSettings) {
                    SettingsSheet(
                        settings = settings,
                        customToneTitle = customToneTitle,
                        onDismiss = { showSettings = false },
                        onGraceChange = { sec -> scope.launch { preferences.setGraceSec(sec) } },
                        onStrobeChange = { enabled -> scope.launch { preferences.setStrobe(enabled) } },
                        onVibrateChange = { enabled -> scope.launch { preferences.setVibrate(enabled) } },
                        onAutoArmChange = { enabled ->
                            scope.launch {
                                preferences.setAutoArmOnScreenOff(enabled)
                                val latest = preferences.settingsFlow.first()
                                val current = GuardStateRepository.state.value
                                if (current.guardStatus == GuardStatus.IDLE) {
                                    if (latest.autoArmOnScreenOff || latest.rearmOnPlugIn) {
                                        GuardForegroundService.sendAction(this@MainActivity, GuardForegroundService.ACTION_STANDBY)
                                    } else {
                                        GuardForegroundService.sendAction(this@MainActivity, GuardForegroundService.ACTION_STOP_STANDBY)
                                    }
                                }
                            }
                        },
                        onRearmOnPlugInChange = { enabled ->
                            scope.launch {
                                preferences.setRearmOnPlugIn(enabled)
                                val latest = preferences.settingsFlow.first()
                                val current = GuardStateRepository.state.value
                                if (current.guardStatus == GuardStatus.IDLE) {
                                    if (latest.rearmOnPlugIn || latest.autoArmOnScreenOff) {
                                        GuardForegroundService.sendAction(this@MainActivity, GuardForegroundService.ACTION_STANDBY)
                                    } else {
                                        GuardForegroundService.sendAction(this@MainActivity, GuardForegroundService.ACTION_STOP_STANDBY)
                                    }
                                }
                            }
                        },
                        onDisarmOnReplugChange = { enabled ->
                            scope.launch { preferences.setDisarmOnReplug(enabled) }
                        },
                        onThemeModeChange = { mode ->
                            scope.launch { preferences.setThemeMode(mode) }
                        },
                        onDynamicColorChange = { enabled ->
                            scope.launch { preferences.setUseDynamicColor(enabled) }
                        },
                        onSelectSystemDefaultTone = {
                            customToneTitleState.value = null
                            scope.launch { preferences.setToneUri("") }
                        },
                        onSelectBuiltInSiren = {
                            customToneTitleState.value = null
                            scope.launch { preferences.setToneUri(GuardPreferences.TONE_BUILTIN_SIREN) }
                        },
                        onPickCustomTone = { launchSystemTonePicker(settings.toneUri) },
                        onOpenBatteryDialog = { showBatteryDialogState.value = true }
                    )
                }

                if (showBatteryDialog) {
                    BatteryOptimizationDialog(
                        isSamsung = PermissionHelper.isSamsungDevice(),
                        alreadyUnrestricted = permissionStatus.batteryUnrestricted,
                        onDisableOptimization = {
                            showBatteryDialogState.value = false
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.requestIgnoreBatteryOptimizationsIntent(this),
                                PermissionHelper.batteryOptimizationListIntent()
                            )
                        },
                        onOpenAppInfo = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.appDetailsSettingsIntent(this)
                            )
                        },
                        onDismissLater = {
                            showBatteryDialogState.value = false
                        },
                        onDontAskAgain = {
                            showBatteryDialogState.value = false
                            scope.launch { preferences.setBatteryPopupDismissed(true) }
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        registerBatteryReceiver()
    }

    override fun onPause() {
        unregisterBatteryReceiver()
        super.onPause()
    }

    private fun refreshPermissions() {
        permissionState.value = PermissionHelper.checkStatus(this)
    }

    private fun restoreStandbyOrActiveGuardIfNeeded() {
        lifecycleScope.launch {
            if (GuardStateRepository.state.value.guardStatus != GuardStatus.IDLE) return@launch
            try {
                val settings = preferences.settingsFlow.first()
                val persisted = preferences.persistedStateFlow.first()
                val shouldRestore = settings.autoArmOnScreenOff ||
                    settings.rearmOnPlugIn ||
                    persisted.status != GuardStatus.IDLE ||
                    persisted.savedAlarmVolume != null
                if (shouldRestore) {
                    GuardForegroundService.sendAction(
                        this@MainActivity,
                        GuardForegroundService.ACTION_RESTORE
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun registerBatteryReceiver() {
        if (batteryReceiverRegistered) return
        val sticky = ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        sticky?.let { syncBatteryFromIntent(it) }
        batteryReceiverRegistered = true
    }

    private fun unregisterBatteryReceiver() {
        if (!batteryReceiverRegistered) return
        batteryReceiverRegistered = false
        try {
            unregisterReceiver(batteryReceiver)
        } catch (_: Exception) {
        }
    }

    private fun syncBatteryFromIntent(intent: Intent) {
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = com.unplugguard.app.data.BatteryStateHelper.isPluggedIn(plugged)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = com.unplugguard.app.data.BatteryStateHelper.batteryPercentage(level, scale)
        GuardStateRepository.updateBattery(isCharging, pct)
    }

    private fun launchSystemTonePicker(currentToneUri: String) {
        val existingUri = if (currentToneUri.isNotBlank() && currentToneUri != GuardPreferences.TONE_BUILTIN_SIREN) {
            Uri.parse(currentToneUri)
        } else {
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        }
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alarm Tone")
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, existingUri)
        }
        ringtonePickerLauncher.launch(intent)
    }

    private fun resolveRingtoneTitle(uri: Uri): String? = try {
        RingtoneManager.getRingtone(this, uri)?.getTitle(this)
    } catch (_: Exception) {
        null
    }
}

@Composable
private fun BatteryOptimizationDialog(
    isSamsung: Boolean,
    alreadyUnrestricted: Boolean,
    onDisableOptimization: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismissLater: () -> Unit,
    onDontAskAgain: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissLater,
        title = {
            Text(
                text = if (alreadyUnrestricted) {
                    "Battery Setup Complete"
                } else {
                    "Disable Battery Optimization"
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (alreadyUnrestricted) {
                        "UnplugGuard is already set to Unrestricted battery usage."
                    } else {
                        "To guarantee UnplugGuard triggers instantly while you sleep, set its battery mode to Unrestricted. It only uses event listeners, so overnight drain is under 1%."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (isSamsung) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Samsung One UI tip: Also open Device care → Battery → Background usage limits → Never auto sleeping apps and add UnplugGuard so One UI never puts it to sleep overnight.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (!alreadyUnrestricted) {
                Button(onClick = onDisableOptimization) {
                    Text("Set Unrestricted")
                }
            } else {
                Button(onClick = onDismissLater) {
                    Text("Done")
                }
            }
        },
        dismissButton = {
            Column {
                OutlinedButton(onClick = onOpenAppInfo) {
                    Text("Open App Settings")
                }
                if (!alreadyUnrestricted) {
                    TextButton(onClick = onDontAskAgain) {
                        Text("Don't ask again")
                    }
                }
            }
        }
    )
}
