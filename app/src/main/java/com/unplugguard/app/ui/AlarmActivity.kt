package com.unplugguard.app.ui

import android.app.Activity
import android.app.KeyguardManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardStateRepository
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.ThemeMode
import com.unplugguard.app.service.GuardForegroundService
import com.unplugguard.app.ui.theme.UnplugGuardTheme
import kotlinx.coroutines.flow.first

class AlarmActivity : FragmentActivity() {

    private var authErrorMessage by mutableStateOf<String?>(null)
    private var sawActiveAlarm = false

    private val credentialFallbackLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            disarmAlarmAndClose()
        }
    }

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureLockScreenWake()

        setContent {
            UnplugGuardTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                val uiState by GuardStateRepository.state.collectAsStateWithLifecycle()

                // Disable back-button dismissal while alarm screen is active.
                BackHandler(enabled = true) {}

                // Close automatically once disarmed (or after 3s test alarm finishes).
                // On cold-process launch from an alarm notification, check DataStore first so we
                // don't finish before GuardForegroundService restores the persisted ALARMING state.
                LaunchedEffect(uiState.guardStatus) {
                    if (uiState.guardStatus != GuardStatus.IDLE) {
                        sawActiveAlarm = true
                    } else if (sawActiveAlarm) {
                        finish()
                    } else {
                        val persistedStatus = try {
                            GuardPreferences(applicationContext).persistedStateFlow.first().status
                        } catch (_: Exception) {
                            GuardStatus.IDLE
                        }
                        if (persistedStatus == GuardStatus.IDLE &&
                            GuardStateRepository.state.value.guardStatus == GuardStatus.IDLE
                        ) {
                            finish()
                        } else if (GuardStateRepository.state.value.guardStatus == GuardStatus.IDLE) {
                            try {
                                GuardForegroundService.sendAction(
                                    this@AlarmActivity,
                                    GuardForegroundService.ACTION_RESTORE
                                )
                            } catch (_: Exception) {
                            }
                        }
                    }
                }

                val infiniteTransition = rememberInfiniteTransition(label = "alarmFlash")
                val bgColor by infiniteTransition.animateColor(
                    initialValue = Color(0xFFC8103E),
                    targetValue = Color(0xFF0A0612),
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 400),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "bgColor"
                )
                val burstSpin by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 4200, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "burstSpin"
                )
                val wavePhase by infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 520, easing = LinearEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "wavePhase"
                )

                val burstShape = MaterialShapes.SoftBurst.toShape()

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(bgColor)
                ) {
                    // Top & Bottom animated hazard caution stripes (pure Canvas vector!)
                    HazardStripeBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .align(Alignment.TopCenter)
                    )
                    HazardStripeBar(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp)
                            .align(Alignment.BottomCenter)
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 24.dp, vertical = 48.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFFFFDE3B)
                        ) {
                            Text(
                                text = if (uiState.isTestAlarm) "TEST BLAST • 3S" else "VOLUME LOCKED TO MAX",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF1A1200),
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Rotating Expressive SoftBurst badge behind elapsed alarm timer
                            Box(
                                modifier = Modifier.size(196.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(192.dp)
                                        .rotate(burstSpin)
                                        .clip(burstShape)
                                        .background(Color(0xFFFFDE3B))
                                )
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.Warning,
                                        contentDescription = null,
                                        tint = Color(0xFF1A1200),
                                        modifier = Modifier.size(46.dp)
                                    )
                                    Text(
                                        text = "${uiState.alarmElapsedSec}s",
                                        fontSize = 44.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF1A1200),
                                        style = MaterialTheme.typography.displayLarge.copy(
                                            fontSize = 44.sp,
                                            fontFeatureSettings = "tnum"
                                        )
                                    )
                                }
                            }

                            // Equalizer pulse bars
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                listOf(0.45f, 0.9f, 0.6f, 1.0f, 0.55f, 0.85f, 0.4f).forEachIndexed { idx, base ->
                                    val h = if (idx % 2 == 0) {
                                        10.dp + (22.dp * ((base + wavePhase) % 1f))
                                    } else {
                                        10.dp + (22.dp * ((base + (1f - wavePhase)) % 1f))
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .height(h)
                                            .clip(RoundedCornerShape(50))
                                            .background(Color.White)
                                    )
                                }
                            }

                            Text(
                                text = if (uiState.isTestAlarm) "TEST ALARM" else "UNPLUGGED!",
                                color = Color.White,
                                fontSize = 38.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = "Cable disconnected while armed. Verify identity to silence.",
                                color = Color.White.copy(alpha = 0.88f),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center
                            )
                            authErrorMessage?.let { msg ->
                                Text(
                                    text = msg,
                                    color = Color(0xFFFFDE3B),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        Button(
                            onClick = { requestBiometricDisarm() },
                            shape = RoundedCornerShape(22.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF991B1B)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(68.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Fingerprint,
                                contentDescription = null,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(30.dp)
                            )
                            Text(
                                text = "Unlock to Disarm",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // Volume-Button Guard: swallow Volume Down and Mute presses while alarm is active.
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE -> true
            else -> super.onKeyDown(keyCode, event)
        }
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE -> true
            else -> super.onKeyUp(keyCode, event)
        }
    }

    private fun configureLockScreenWake() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
    }

    private fun requestBiometricDisarm() {
        authErrorMessage = null
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager?.isDeviceSecure == false) {
            disarmAlarmAndClose()
            return
        }

        val biometricManager = BiometricManager.from(this)
        val canUseBiometricPrompt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            biometricManager.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            biometricManager.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }

        if (!canUseBiometricPrompt) {
            launchDeviceCredentialFallback(keyguardManager)
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                disarmAlarmAndClose()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                when (errorCode) {
                    BiometricPrompt.ERROR_USER_CANCELED,
                    BiometricPrompt.ERROR_NEGATIVE_BUTTON,
                    BiometricPrompt.ERROR_CANCELED -> Unit

                    BiometricPrompt.ERROR_LOCKOUT,
                    BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
                    BiometricPrompt.ERROR_NO_DEVICE_CREDENTIAL,
                    BiometricPrompt.ERROR_NO_BIOMETRICS,
                    BiometricPrompt.ERROR_HW_NOT_PRESENT,
                    BiometricPrompt.ERROR_HW_UNAVAILABLE,
                    BiometricPrompt.ERROR_SECURITY_UPDATE_REQUIRED -> {
                        if (keyguardManager?.isDeviceSecure == false) {
                            disarmAlarmAndClose()
                        } else {
                            launchDeviceCredentialFallback(keyguardManager)
                        }
                    }

                    else -> authErrorMessage = errString.toString()
                }
            }

            override fun onAuthenticationFailed() {
                authErrorMessage = "Not recognized. Try again."
            }
        }

        val prompt = BiometricPrompt(this, executor, callback)

        val promptInfo = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Disarm UnplugGuard")
                    .setSubtitle("Verify your identity to stop the alarm")
                    .setAllowedAuthenticators(
                        BiometricManager.Authenticators.BIOMETRIC_STRONG or
                            BiometricManager.Authenticators.DEVICE_CREDENTIAL
                    )
                    .build()
            } else {
                @Suppress("DEPRECATION")
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Disarm UnplugGuard")
                    .setSubtitle("Verify your identity to stop the alarm")
                    .setDeviceCredentialAllowed(true)
                    .build()
            }
        } catch (_: IllegalArgumentException) {
            null
        }

        if (promptInfo != null) {
            try {
                prompt.authenticate(promptInfo)
                return
            } catch (_: Exception) {
            }
        }

        launchDeviceCredentialFallback(keyguardManager)
    }

    private fun launchDeviceCredentialFallback(keyguardManager: KeyguardManager?) {
        if (keyguardManager?.isDeviceSecure == false) {
            disarmAlarmAndClose()
            return
        }
        @Suppress("DEPRECATION")
        val confirmIntent = try {
            keyguardManager?.createConfirmDeviceCredentialIntent(
                "Disarm UnplugGuard",
                "Verify your identity to stop the alarm"
            )
        } catch (_: Exception) {
            null
        }
        if (confirmIntent != null) {
            try {
                credentialFallbackLauncher.launch(confirmIntent)
                return
            } catch (_: Exception) {
            }
        }
        authErrorMessage = "Verification prompt unavailable. Unlock your device and tap again."
    }

    private fun disarmAlarmAndClose() {
        try {
            GuardForegroundService.sendAction(this, GuardForegroundService.ACTION_DISARM)
        } catch (_: Exception) {
        }
        finish()
    }

    companion object {
        const val EXTRA_IS_TEST = "extra_is_test"
    }
}

@androidx.compose.runtime.Composable
private fun HazardStripeBar(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.background(Color(0xFF1A1200))) {
        val stripeWidth = 24.dp.toPx()
        val total = size.width + size.height
        var x = -size.height
        while (x < total) {
            val path = Path().apply {
                moveTo(x, size.height)
                lineTo(x + stripeWidth, size.height)
                lineTo(x + stripeWidth + size.height, 0f)
                lineTo(x + size.height, 0f)
                close()
            }
            drawPath(path = path, color = Color(0xFFFFDE3B))
            x += stripeWidth * 2f
        }
        drawLine(
            color = Color.Black.copy(alpha = 0.25f),
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 2.dp.toPx()
        )
    }
}
