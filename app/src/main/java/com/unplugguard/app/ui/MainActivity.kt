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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.unplugguard.app.data.AppUpdater
import com.unplugguard.app.data.DownloadInstallResult
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.GuardStateRepository
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.SelfTestFixAction
import com.unplugguard.app.data.SelfTestReport
import com.unplugguard.app.data.ThemeMode
import com.unplugguard.app.data.UpdateCheckResult
import com.unplugguard.app.data.UpdateReleaseInfo
import com.unplugguard.app.service.GuardForegroundService
import com.unplugguard.app.ui.theme.UnplugGuardTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

private enum class PendingAuthAction {
    DISARM_GUARD,
    DISABLE_MAX_PROTECTION
}

private sealed interface UpdateDialogState {
    data object Hidden : UpdateDialogState
    data object Checking : UpdateDialogState
    data class UpToDate(val currentVersion: String) : UpdateDialogState
    data class Available(val release: UpdateReleaseInfo, val currentVersion: String) : UpdateDialogState
    data class Downloading(val release: UpdateReleaseInfo, val progressPct: Int) : UpdateDialogState
    data class NeedsInstallPermission(val release: UpdateReleaseInfo) : UpdateDialogState
    data class ReadyToInstall(val release: UpdateReleaseInfo, val apkFile: File) : UpdateDialogState
    data class Error(val message: String, val fallbackUrl: String = AppUpdater.RELEASES_PAGE_URL) : UpdateDialogState
}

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
    private var showSelfTestState = mutableStateOf(false)
    private var selfTestReportState = mutableStateOf<SelfTestReport?>(null)
    private var customToneTitleState = mutableStateOf<String?>(null)
    private var showDisarmConfirmState = mutableStateOf(false)
    private var showDisableMaxConfirmState = mutableStateOf(false)
    private var authErrorState = mutableStateOf<String?>(null)
    private var pendingAuthAction: PendingAuthAction? = null
    private var updateDialogState = mutableStateOf<UpdateDialogState>(UpdateDialogState.Hidden)
    private var downloadJob: kotlinx.coroutines.Job? = null

    private val credentialFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val action = pendingAuthAction
        pendingAuthAction = null
        if (result.resultCode == Activity.RESULT_OK && action != null) {
            executeAuthorizedAction(action)
        }
    }

    private val deviceAuthHelper by lazy {
        DeviceAuthHelper(this, credentialFallbackLauncher)
    }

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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_PENDING_AUTH_ACTION, pendingAuthAction?.name)
        outState.putBoolean(STATE_SHOW_DISARM_CONFIRM, showDisarmConfirmState.value)
        outState.putBoolean(STATE_SHOW_DISABLE_MAX_CONFIRM, showDisableMaxConfirmState.value)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState != null) {
            pendingAuthAction = savedInstanceState.getString(STATE_PENDING_AUTH_ACTION)
                ?.let { name -> PendingAuthAction.entries.firstOrNull { it.name == name } }
            showDisarmConfirmState.value = savedInstanceState.getBoolean(STATE_SHOW_DISARM_CONFIRM, false)
            showDisableMaxConfirmState.value = savedInstanceState.getBoolean(STATE_SHOW_DISABLE_MAX_CONFIRM, false)
        }
        preferences = GuardPreferences(applicationContext)
        refreshPermissions()
        restoreStandbyOrActiveGuardIfNeeded()
        handleIncomingIntent(intent)

        setContent {
            val scope = rememberCoroutineScope()
            val loadedSettings by preferences.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
            val settings = loadedSettings ?: GuardSettings()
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
                LaunchedEffect(permissionStatus.batteryUnrestricted, loadedSettings?.batteryPopupDismissed) {
                    val current = loadedSettings ?: return@LaunchedEffect
                    if (!permissionStatus.batteryUnrestricted && !current.batteryPopupDismissed) {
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
                                // Fail closed: before DataStore emits or if either source says Max Protection is ON,
                                // re-check DataStore and require warning + auth instead of disarming directly.
                                if (loadedSettings == null || settings.maxProtection || uiState.maxProtectionEnabled) {
                                    authErrorState.value = null
                                    showDisarmConfirmState.value = true
                                } else {
                                    scope.launch {
                                        val maxOnNow = try {
                                            preferences.settingsFlow.first().maxProtection
                                        } catch (_: Exception) {
                                            true
                                        }
                                        if (maxOnNow) {
                                            authErrorState.value = null
                                            showDisarmConfirmState.value = true
                                        } else {
                                            GuardForegroundService.sendAction(this@MainActivity, GuardForegroundService.ACTION_DISARM)
                                        }
                                    }
                                }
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
                    onTestAlarm = { launchTestAlarmSafely(uiState.guardStatus) },
                    onOpenSettings = { showSettings = true },
                    onOpenPreSleepCheck = {
                        refreshPermissions()
                        showPreSleepCheck = true
                    },
                    onRunFullSelfTest = { openFullSelfTest(settings) },
                    onCheckForUpdate = { startUpdateCheck() },
                    onToggleMaxProtection = { enable ->
                        if (enable) {
                            enableMaxProtectionNow()
                        } else {
                            authErrorState.value = null
                            showDisableMaxConfirmState.value = true
                        }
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

                val showSelfTest by showSelfTestState
                val currentReport = selfTestReportState.value
                if (showSelfTest && currentReport != null) {
                    LaunchedEffect(settings, permissionStatus) {
                        selfTestReportState.value = PermissionHelper.runFullSelfTest(
                            this@MainActivity,
                            settings,
                            permissionStatus
                        )
                    }
                    SelfTestSheet(
                        report = currentReport,
                        guardStatus = uiState.guardStatus,
                        onDismiss = { showSelfTestState.value = false },
                        onRerun = {
                            refreshPermissions()
                            selfTestReportState.value = PermissionHelper.runFullSelfTest(
                                this@MainActivity,
                                settings,
                                permissionState.value
                            )
                        },
                        onFixAction = { fix ->
                            when (fix) {
                                SelfTestFixAction.NONE -> Unit
                                SelfTestFixAction.ENABLE_ZERO_GRACE -> scope.launch { preferences.setGraceSec(0) }
                                SelfTestFixAction.ENABLE_MAX_PROTECTION -> enableMaxProtectionNow()
                                SelfTestFixAction.FIX_BATTERY -> {
                                    showSelfTestState.value = false
                                    showBatteryDialogState.value = true
                                }
                                SelfTestFixAction.FIX_FULL_SCREEN -> PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.fullScreenIntentSettingsIntent(this),
                                    PermissionHelper.appDetailsSettingsIntent(this)
                                )
                                SelfTestFixAction.FIX_NOTIFICATIONS -> {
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
                                }
                                SelfTestFixAction.FIX_DND -> PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.dndSettingsIntent(),
                                    PermissionHelper.soundSettingsIntent()
                                )
                                SelfTestFixAction.FIX_ALARM_STREAM -> PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.soundSettingsIntent()
                                )
                                SelfTestFixAction.OPEN_LOCK_SETTINGS -> PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.securitySettingsIntent()
                                )
                                SelfTestFixAction.FIX_NOTIFICATION_ACCESS -> PermissionHelper.launchSafely(
                                    this,
                                    PermissionHelper.notificationListenerSettingsIntent(),
                                    PermissionHelper.appDetailsSettingsIntent(this)
                                )
                            }
                        },
                        onRunLiveBlast = { launchTestAlarmSafely(uiState.guardStatus) }
                    )
                }

                if (showSettings) {
                    SettingsSheet(
                        settings = settings,
                        notificationAccessGranted = permissionStatus.notificationAccessGranted,
                        appVersionName = AppUpdater.getCurrentVersionName(this),
                        customToneTitle = customToneTitle,
                        onDismiss = { showSettings = false },
                        onMaxProtectionChange = { enable ->
                            if (enable) {
                                showSettings = false
                                enableMaxProtectionNow()
                            } else {
                                showSettings = false
                                authErrorState.value = null
                                showDisableMaxConfirmState.value = true
                            }
                        },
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
                        onSafeWordEnabledChange = { enabled ->
                            scope.launch { preferences.setSafeWordEnabled(enabled) }
                        },
                        onSaveAndEnableSafeWord = { word ->
                            scope.launch { preferences.saveAndEnableSafeWord(word) }
                        },
                        onSafeWordChange = { word ->
                            scope.launch { preferences.setSafeWord(word) }
                        },
                        onOpenNotificationAccess = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.notificationListenerSettingsIntent(),
                                PermissionHelper.appDetailsSettingsIntent(this)
                            )
                        },
                        onOpenAppInfo = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.appDetailsSettingsIntent(this)
                            )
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
                        onOpenBatteryDialog = { showBatteryDialogState.value = true },
                        onRunFullSelfTest = { openFullSelfTest(settings) },
                        onCheckForUpdate = { startUpdateCheck() }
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

                val showDisarmConfirm by showDisarmConfirmState
                val showDisableMaxConfirm by showDisableMaxConfirmState
                val authError by authErrorState
                if (showDisarmConfirm) {
                    MaxProtectionConfirmDialog(
                        title = "Disarm Max Protection?",
                        message = "Warning: Max Protection is active. Disarming leaves your phone unprotected while charging until you re-plug or re-arm. Verify your fingerprint or PIN to disarm.",
                        confirmLabel = "Authenticate & Disarm",
                        keepLabel = "Keep Armed",
                        errorMessage = authError,
                        onDismiss = {
                            showDisarmConfirmState.value = false
                            authErrorState.value = null
                        },
                        onConfirm = {
                            requestAuthorizedAction(
                                action = PendingAuthAction.DISARM_GUARD,
                                title = "Disarm UnplugGuard",
                                subtitle = "Max Protection requires verification to disarm"
                            )
                        }
                    )
                }

                if (showDisableMaxConfirm) {
                    MaxProtectionConfirmDialog(
                        title = "Turn Off Max Protection?",
                        message = "Warning: Turning off Max Protection unlocks trigger delay, replug cancel, strobe/vibrate toggles, and allows disarming without verification.",
                        confirmLabel = "Authenticate & Turn Off",
                        keepLabel = "Keep Max Protection",
                        errorMessage = authError,
                        onDismiss = {
                            showDisableMaxConfirmState.value = false
                            authErrorState.value = null
                        },
                        onConfirm = {
                            requestAuthorizedAction(
                                action = PendingAuthAction.DISABLE_MAX_PROTECTION,
                                title = "Disable Max Protection",
                                subtitle = "Verify your identity to unlock guard rules"
                            )
                        }
                    )
                }

                val updateState by updateDialogState
                if (updateState !is UpdateDialogState.Hidden) {
                    AppUpdateDialog(
                        state = updateState,
                        onDismiss = { updateDialogState.value = UpdateDialogState.Hidden },
                        onCancelDownload = {
                            downloadJob?.cancel()
                            downloadJob = null
                            AppUpdater.cleanupDownloadedApk(this)
                            updateDialogState.value = UpdateDialogState.Hidden
                        },
                        onDownload = { release -> startUpdateDownload(release) },
                        onOpenBrowser = { url ->
                            PermissionHelper.launchSafely(
                                this,
                                Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                            updateDialogState.value = UpdateDialogState.Hidden
                        },
                        onGrantInstallPermission = {
                            PermissionHelper.launchSafely(
                                this,
                                PermissionHelper.unknownSourcesSettingsIntent(this)
                            )
                        },
                        onInstallApk = { file ->
                            if (!AppUpdater.launchInstaller(this, file)) {
                                updateDialogState.value = UpdateDialogState.Error(
                                    "Could not open Android package installer. Try downloading from the release page."
                                )
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        registerBatteryReceiver()
        val state = updateDialogState.value
        if (state is UpdateDialogState.NeedsInstallPermission &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls())
        ) {
            val file = AppUpdater.getVerifiedDownloadedApk(this)
            updateDialogState.value = if (file != null) {
                UpdateDialogState.ReadyToInstall(state.release, file)
            } else {
                UpdateDialogState.Error(
                    message = "The downloaded update file was cleared or failed verification. Please download it again.",
                    fallbackUrl = state.release.htmlUrl
                )
            }
        }
    }

    override fun onPause() {
        unregisterBatteryReceiver()
        super.onPause()
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_REQUEST_DISARM, false) == true) {
            intent.removeExtra(EXTRA_REQUEST_DISARM)
            val status = GuardStateRepository.state.value.guardStatus
            if (status == GuardStatus.ARMED || status == GuardStatus.GRACE) {
                authErrorState.value = null
                showDisarmConfirmState.value = true
            }
        }
    }

    private fun launchTestAlarmSafely(uiStatus: GuardStatus) {
        if (uiStatus != GuardStatus.IDLE) return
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

    private fun openFullSelfTest(settings: GuardSettings) {
        refreshPermissions()
        selfTestReportState.value = PermissionHelper.runFullSelfTest(
            this,
            settings,
            permissionState.value
        )
        showSelfTestState.value = true
    }

    private fun enableMaxProtectionNow() {
        lifecycleScope.launch {
            preferences.setMaxProtection(true)
            GuardStateRepository.updateMaxProtection(true)
            val current = GuardStateRepository.state.value
            try {
                if (current.guardStatus == GuardStatus.IDLE) {
                    if (current.isCharging) {
                        GuardForegroundService.sendAction(
                            this@MainActivity,
                            GuardForegroundService.ACTION_ARM
                        )
                    } else {
                        GuardForegroundService.sendAction(
                            this@MainActivity,
                            GuardForegroundService.ACTION_STANDBY
                        )
                    }
                }
            } catch (_: Exception) {
                android.widget.Toast.makeText(
                    this@MainActivity,
                    "Could not start background guard service. Check battery restrictions and try again.",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
            refreshPermissions()
            val status = permissionState.value
            if (!status.allGranted ||
                status.dndAlarmStatus != com.unplugguard.app.data.DndAlarmStatus.ALLOWED ||
                !status.alarmStreamReady ||
                !status.isDeviceSecure
            ) {
                val effective = preferences.settingsFlow.first()
                selfTestReportState.value = PermissionHelper.runFullSelfTest(
                    this@MainActivity,
                    effective,
                    status
                )
                showSelfTestState.value = true
            }
        }
    }

    private fun requestAuthorizedAction(
        action: PendingAuthAction,
        title: String,
        subtitle: String
    ) {
        authErrorState.value = null
        pendingAuthAction = action
        deviceAuthHelper.requestAuth(
            title = title,
            subtitle = subtitle,
            onSuccess = {
                pendingAuthAction = null
                executeAuthorizedAction(action)
            },
            onError = { message ->
                authErrorState.value = message
            },
            onCancel = {
                pendingAuthAction = null
                authErrorState.value = null
            }
        )
    }

    private fun executeAuthorizedAction(action: PendingAuthAction) {
        when (action) {
            PendingAuthAction.DISARM_GUARD -> {
                showDisarmConfirmState.value = false
                authErrorState.value = null
                try {
                    GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_DISARM)
                } catch (_: Exception) {
                }
            }

            PendingAuthAction.DISABLE_MAX_PROTECTION -> {
                showDisableMaxConfirmState.value = false
                authErrorState.value = null
                lifecycleScope.launch {
                    preferences.setMaxProtection(false)
                    GuardStateRepository.updateMaxProtection(false)
                }
            }
        }
    }

    private fun startUpdateCheck() {
        if (updateDialogState.value is UpdateDialogState.Checking ||
            updateDialogState.value is UpdateDialogState.Downloading
        ) {
            return
        }
        updateDialogState.value = UpdateDialogState.Checking
        lifecycleScope.launch {
            updateDialogState.value = when (val result = AppUpdater.checkForUpdate(this@MainActivity)) {
                is UpdateCheckResult.UpToDate -> UpdateDialogState.UpToDate(result.currentVersion)
                is UpdateCheckResult.UpdateAvailable -> UpdateDialogState.Available(result.release, result.currentVersion)
                is UpdateCheckResult.Error -> UpdateDialogState.Error(result.message)
            }
        }
    }

    private fun startUpdateDownload(release: UpdateReleaseInfo) {
        val asset = release.apkAsset
        if (asset == null) {
            updateDialogState.value = UpdateDialogState.Error(
                message = "No direct APK file found for v${release.versionName}. Open the GitHub release page to download it.",
                fallbackUrl = release.htmlUrl
            )
            return
        }
        downloadJob?.cancel()
        updateDialogState.value = UpdateDialogState.Downloading(release, progressPct = 0)
        downloadJob = lifecycleScope.launch {
            val result = AppUpdater.downloadAndVerifyApk(
                context = this@MainActivity,
                asset = asset,
                onProgress = { pct ->
                    runOnUiThread {
                        if (updateDialogState.value is UpdateDialogState.Downloading) {
                            updateDialogState.value = UpdateDialogState.Downloading(release, pct)
                        }
                    }
                }
            )
            updateDialogState.value = when (result) {
                is DownloadInstallResult.ReadyToInstall -> {
                    UpdateDialogState.ReadyToInstall(release, result.apkFile)
                }
                DownloadInstallResult.NeedsInstallPermission -> {
                    UpdateDialogState.NeedsInstallPermission(release)
                }
                is DownloadInstallResult.Error -> {
                    UpdateDialogState.Error(result.message, fallbackUrl = release.htmlUrl)
                }
            }
        }
    }

    private fun refreshPermissions() {
        permissionState.value = PermissionHelper.checkStatus(this)
    }

    private fun restoreStandbyOrActiveGuardIfNeeded() {
        lifecycleScope.launch {
            if (GuardStateRepository.state.value.guardStatus != GuardStatus.IDLE) return@launch
            try {
                val settings = preferences.settingsFlow.first()
                GuardStateRepository.updateMaxProtection(settings.maxProtection)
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

    companion object {
        const val EXTRA_REQUEST_DISARM = "extra_request_disarm"
        private const val STATE_PENDING_AUTH_ACTION = "state_pending_auth_action"
        private const val STATE_SHOW_DISARM_CONFIRM = "state_show_disarm_confirm"
        private const val STATE_SHOW_DISABLE_MAX_CONFIRM = "state_show_disable_max_confirm"
    }
}

@Composable
private fun MaxProtectionConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    keepLabel: String,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onConfirm) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(keepLabel)
            }
        }
    )
}

@Composable
private fun AppUpdateDialog(
    state: UpdateDialogState,
    onDismiss: () -> Unit,
    onCancelDownload: () -> Unit,
    onDownload: (UpdateReleaseInfo) -> Unit,
    onOpenBrowser: (String) -> Unit,
    onGrantInstallPermission: () -> Unit,
    onInstallApk: (File) -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (state !is UpdateDialogState.Downloading) onDismiss()
        },
        title = {
            Text(
                text = when (state) {
                    UpdateDialogState.Checking -> "Checking for Updates…"
                    is UpdateDialogState.UpToDate -> "You're Up to Date"
                    is UpdateDialogState.Available -> "Update Available: v${state.release.versionName}"
                    is UpdateDialogState.Downloading -> "Downloading v${state.release.versionName}…"
                    is UpdateDialogState.NeedsInstallPermission -> "Allow App Installs"
                    is UpdateDialogState.ReadyToInstall -> "Ready to Install v${state.release.versionName}"
                    is UpdateDialogState.Error -> "Update Check Failed"
                    UpdateDialogState.Hidden -> ""
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (state) {
                    UpdateDialogState.Checking -> {
                        Text("Contacting GitHub Releases (only happens when you tap Update)…")
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    is UpdateDialogState.UpToDate -> {
                        Text("UnplugGuard v${state.currentVersion} is the latest release.")
                    }
                    is UpdateDialogState.Available -> {
                        Text("Current: v${state.currentVersion} → New: v${state.release.versionName}")
                        if (state.release.releaseNotes.isNotBlank()) {
                            Text(
                                text = state.release.releaseNotes.take(400),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    is UpdateDialogState.Downloading -> {
                        Text("Downloading and verifying UnplugGuard APK… ${state.progressPct}%")
                        LinearProgressIndicator(
                            progress = { state.progressPct / 100f },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    is UpdateDialogState.NeedsInstallPermission -> {
                        Text("The APK finished downloading and passed package + signing certificate verification. Allow \"Install unknown apps\" for UnplugGuard so Android can install it.")
                    }
                    is UpdateDialogState.ReadyToInstall -> {
                        Text("Verified package & signing certificate match com.unplugguard.app. Tap Install Now to update.")
                    }
                    is UpdateDialogState.Error -> {
                        Text(state.message)
                    }
                    UpdateDialogState.Hidden -> Unit
                }
            }
        },
        confirmButton = {
            when (state) {
                is UpdateDialogState.Available -> {
                    Button(onClick = { onDownload(state.release) }) {
                        Text("Download & Install")
                    }
                }
                is UpdateDialogState.NeedsInstallPermission -> {
                    Button(onClick = onGrantInstallPermission) {
                        Text("Allow Installs")
                    }
                }
                is UpdateDialogState.ReadyToInstall -> {
                    Button(onClick = { onInstallApk(state.apkFile) }) {
                        Text("Install Now")
                    }
                }
                is UpdateDialogState.Error -> {
                    Button(onClick = { onOpenBrowser(state.fallbackUrl) }) {
                        Text("Open Release Page")
                    }
                }
                is UpdateDialogState.UpToDate -> {
                    Button(onClick = onDismiss) {
                        Text("OK")
                    }
                }
                UpdateDialogState.Checking, is UpdateDialogState.Downloading, UpdateDialogState.Hidden -> Unit
            }
        },
        dismissButton = {
            if (state is UpdateDialogState.Downloading) {
                TextButton(onClick = onCancelDownload) {
                    Text("Cancel")
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(if (state is UpdateDialogState.Available) "Later" else "Close")
                }
            }
        }
    )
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
