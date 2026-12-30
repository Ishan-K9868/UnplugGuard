package com.unplugguard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.GuardUiState
import com.unplugguard.app.ui.theme.GuardTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    uiState: GuardUiState,
    settings: GuardSettings,
    permissionStatus: PermissionStatus,
    isDarkTheme: Boolean,
    onArmOrDisarm: () -> Unit,
    onTestAlarm: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPreSleepCheck: () -> Unit,
    onRunFullSelfTest: () -> Unit,
    onCheckForUpdate: () -> Unit,
    onToggleMaxProtection: (Boolean) -> Unit,
    onClearLastEvent: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onFixNotifications: () -> Unit,
    onFixFullScreenIntent: () -> Unit,
    onFixBatteryOptimization: () -> Unit
) {
    val poppy = GuardTheme.poppy
    var checklistExpanded by rememberSaveable { mutableStateOf(true) }

    val heroColor by animateColorAsState(
        targetValue = when (uiState.guardStatus) {
            GuardStatus.IDLE -> if (uiState.isCharging) poppy.violetPop else poppy.unpluggedOrb
            GuardStatus.ARMED -> poppy.armedMint
            GuardStatus.GRACE -> poppy.graceAmber
            GuardStatus.ALARMING -> poppy.alarmCoral
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "heroColor"
    )

    val heroGlow by animateColorAsState(
        targetValue = when (uiState.guardStatus) {
            GuardStatus.IDLE -> if (uiState.isCharging) poppy.violetPop else poppy.cardStroke
            GuardStatus.ARMED -> poppy.armedGlow
            GuardStatus.GRACE -> poppy.graceGlow
            GuardStatus.ALARMING -> poppy.alarmGlow
        },
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "heroGlow"
    )

    val heroContentColor = when (uiState.guardStatus) {
        GuardStatus.IDLE -> if (uiState.isCharging) Color.White else poppy.onUnpluggedOrb
        GuardStatus.ARMED -> poppy.onArmed
        GuardStatus.GRACE -> poppy.onGrace
        GuardStatus.ALARMING -> poppy.onAlarm
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(poppy.canvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Brand Header + Quick Light/Dark Toggle + Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = poppy.violetPop,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = poppy.stickerYellow,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "UnplugGuard",
                            style = MaterialTheme.typography.titleLarge,
                            color = poppy.inkPrimary
                        )
                        Text(
                            text = when (uiState.guardStatus) {
                                GuardStatus.IDLE -> if (uiState.isCharging) "READY TO ARM" else "WAITING FOR CABLE"
                                GuardStatus.ARMED -> "LIVE WATCH"
                                GuardStatus.GRACE -> "CABLE PULLED"
                                GuardStatus.ALARMING -> "SIREN ACTIVE"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (uiState.guardStatus == GuardStatus.IDLE && !uiState.isCharging) {
                                poppy.inkMuted
                            } else {
                                heroColor
                            }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onCheckForUpdate,
                        shape = RoundedCornerShape(16.dp),
                        color = poppy.cardElevated,
                        border = BorderStroke(1.5.dp, poppy.cardStroke),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Check for update",
                                tint = poppy.electricCyan,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onToggleDarkMode,
                        shape = RoundedCornerShape(16.dp),
                        color = poppy.cardElevated,
                        border = BorderStroke(1.5.dp, poppy.cardStroke),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                                tint = if (isDarkTheme) poppy.stickerYellow else poppy.violetPop,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(16.dp),
                        color = poppy.cardElevated,
                        border = BorderStroke(1.5.dp, poppy.cardStroke),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = poppy.inkPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Collapsible Setup Checklist (auto-hides once all 3 permissions are granted)
            AnimatedVisibility(visible = !permissionStatus.allGranted) {
                PoppyChecklistCard(
                    status = permissionStatus,
                    expanded = checklistExpanded,
                    onToggleExpand = { checklistExpanded = !checklistExpanded },
                    onFixNotifications = onFixNotifications,
                    onFixFullScreenIntent = onFixFullScreenIntent,
                    onFixBatteryOptimization = onFixBatteryOptimization
                )
            }

            // Hero Expressive Stage: Oversized watermark + breathing rings + morphing MaterialShape button
            ExpressiveHeroControl(
                uiState = uiState,
                settings = settings,
                heroColor = heroColor,
                heroGlow = heroGlow,
                contentColor = heroContentColor,
                watermarkColor = poppy.watermarkInk,
                inkPrimary = poppy.inkPrimary,
                inkMuted = poppy.inkMuted,
                stickerYellow = poppy.stickerYellow,
                onStickerYellow = poppy.onStickerYellow,
                onArmOrDisarm = onArmOrDisarm
            )

            // Asymmetric Bento Status Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Wide Battery Card
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = poppy.cardElevated,
                    border = BorderStroke(1.5.dp, poppy.cardStroke),
                    modifier = Modifier
                        .weight(1.35f)
                        .height(116.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (uiState.isCharging) "CHARGING" else "UNPLUGGED",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (uiState.isCharging) poppy.armedMint else poppy.inkMuted
                            )
                            Icon(
                                imageVector = if (uiState.isCharging) {
                                    Icons.Rounded.BatteryChargingFull
                                } else {
                                    Icons.Rounded.BatteryStd
                                },
                                contentDescription = null,
                                tint = if (uiState.isCharging) poppy.armedMint else poppy.inkMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${uiState.batteryPct}%",
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Black,
                                color = poppy.inkPrimary,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            // Tactile battery bar
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(poppy.violetContainer)
                            ) {
                                val fraction by animateFloatAsState(
                                    targetValue = (uiState.batteryPct / 100f).coerceIn(0.04f, 1f),
                                    animationSpec = MaterialTheme.motionScheme.slowSpatialSpec(),
                                    label = "batteryBar"
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            if (uiState.isCharging) poppy.armedMint else poppy.violetPop
                                        )
                                )
                            }
                        }
                    }
                }

                // Grace Delay Tile (tappable to open Settings!)
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(26.dp),
                    color = if (settings.graceSec == 0) poppy.stickerYellow else poppy.violetContainer,
                    border = BorderStroke(
                        1.5.dp,
                        if (settings.graceSec == 0) poppy.onStickerYellow.copy(alpha = 0.2f) else poppy.cardStroke
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(116.dp)
                ) {
                    val fg = if (settings.graceSec == 0) poppy.onStickerYellow else poppy.onVioletContainer
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GRACE",
                                style = MaterialTheme.typography.labelSmall,
                                color = fg.copy(alpha = 0.8f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = fg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column {
                            Text(
                                text = "${settings.graceSec}s",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Black,
                                color = fg,
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontFeatureSettings = "tnum"
                                )
                            )
                            Text(
                                text = if (settings.graceSec == 0) "Instant blast" else "Tap to tune",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = fg.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            // Second Bento Row: Siren Profile + Offline Seal
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(24.dp),
                    color = poppy.cyanContainer,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(74.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "SIREN SETUP",
                                style = MaterialTheme.typography.labelSmall,
                                color = poppy.onCyanContainer.copy(alpha = 0.75f)
                            )
                            Text(
                                text = if (settings.toneUri == GuardPreferences.TONE_BUILTIN_SIREN) {
                                    "Dual-Tone Siren"
                                } else if (settings.toneUri.isNotBlank()) {
                                    "Custom Alarm"
                                } else {
                                    "System Alarm"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = poppy.onCyanContainer
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (settings.strobe) {
                                Icon(
                                    imageVector = Icons.Rounded.FlashlightOn,
                                    contentDescription = "Strobe on",
                                    tint = poppy.onCyanContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            if (settings.vibrate) {
                                Icon(
                                    imageVector = Icons.Rounded.Vibration,
                                    contentDescription = "Vibrate on",
                                    tint = poppy.onCyanContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = poppy.cardElevated,
                    border = BorderStroke(1.5.dp, poppy.cardStroke),
                    modifier = Modifier
                        .weight(0.95f)
                        .height(74.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.Start
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = poppy.violetPop,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "PRIVATE",
                                style = MaterialTheme.typography.labelSmall,
                                color = poppy.violetPop
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "No ads · manual update",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold,
                            color = poppy.inkPrimary
                        )
                    }
                }
            }

            // Max Protection Mode Card (locks 0s grace, auto re-arm, no replug cancel, auth+warning to disarm)
            Surface(
                onClick = { onToggleMaxProtection(!settings.maxProtection) },
                shape = RoundedCornerShape(24.dp),
                color = if (settings.maxProtection) poppy.armedContainer else poppy.cardElevated,
                border = BorderStroke(
                    width = if (settings.maxProtection) 2.dp else 1.5.dp,
                    color = if (settings.maxProtection) poppy.armedMint else poppy.cardStroke
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (settings.maxProtection) poppy.armedMint else poppy.violetContainer,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = if (settings.maxProtection) poppy.onArmed else poppy.violetPop,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = if (settings.maxProtection) "Max Protection ON" else "Max Protection",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = poppy.inkPrimary
                            )
                            Text(
                                text = if (settings.maxProtection) {
                                    "0s · auto re-arm · auth + warning to disarm"
                                } else {
                                    "One tap for airtight auto re-arm & auth lock"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = poppy.inkMuted
                            )
                        }
                    }
                    Switch(
                        checked = settings.maxProtection,
                        onCheckedChange = null
                    )
                }
            }

            if (settings.safeWordEnabled) {
                val safeWordReady = com.unplugguard.app.data.SafeWordMatcher.isConfigured(settings.safeWord) &&
                    permissionStatus.notificationAccessGranted
                Surface(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(20.dp),
                    color = if (safeWordReady) poppy.cyanContainer else poppy.graceContainer,
                    border = BorderStroke(
                        1.5.dp,
                        if (safeWordReady) poppy.electricCyan.copy(alpha = 0.6f) else poppy.graceAmber.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (safeWordReady) {
                                    "Safe-Word Watch ON"
                                } else {
                                    "Safe-Word Setup Incomplete"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (safeWordReady) poppy.onCyanContainer else poppy.inkPrimary
                            )
                            Text(
                                text = when {
                                    settings.safeWord.isBlank() -> "Tap Settings to set your trigger word"
                                    !permissionStatus.notificationAccessGranted -> "Tap Settings to grant Notification Access"
                                    else -> "Watching all app notifications (exact match)"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (safeWordReady) poppy.onCyanContainer.copy(alpha = 0.85f) else poppy.inkMuted
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Open Settings",
                            tint = if (safeWordReady) poppy.onCyanContainer else poppy.graceAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // One-tap Pre-Sleep Check Card
            val preSleep = permissionStatus.toPreSleepResult(settings.graceSec)
            Surface(
                onClick = onOpenPreSleepCheck,
                shape = RoundedCornerShape(24.dp),
                color = if (preSleep.allReady) poppy.armedContainer else poppy.graceContainer,
                border = BorderStroke(
                    1.5.dp,
                    if (preSleep.allReady) poppy.armedMint.copy(alpha = 0.45f) else poppy.graceAmber.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (preSleep.allReady) poppy.armedMint else poppy.graceAmber,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = null,
                                    tint = if (preSleep.allReady) poppy.onArmed else poppy.onGrace,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Pre-Sleep Check",
                                style = MaterialTheme.typography.titleSmall,
                                color = poppy.inkPrimary
                            )
                            Text(
                                text = if (preSleep.allReady) {
                                    "0s grace, DND, battery & full-screen ready"
                                } else {
                                    "Tap to verify ${preSleep.totalCount - preSleep.readyCount} item(s) before sleeping"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = poppy.inkMuted
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (preSleep.allReady) poppy.armedMint else poppy.stickerYellow
                    ) {
                        Text(
                            text = "${preSleep.readyCount}/${preSleep.totalCount}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (preSleep.allReady) poppy.onArmed else poppy.onStickerYellow,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            // Tiny offline Last Event log card (appears only after a real unplug event)
            settings.lastEvent?.let { lastEvent ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = poppy.cardElevated,
                    border = BorderStroke(1.5.dp, poppy.cardStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = poppy.violetPop,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = lastEvent.formatSummary(lastEvent.formatLocalTime()),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = poppy.inkPrimary
                            )
                        }
                        IconButton(
                            onClick = onClearLastEvent,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear last event",
                                tint = poppy.inkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Dual action row: Test Everything (full diagnostic + live blast) & quick Test Siren (3s)
            val testInteraction = remember { MutableInteractionSource() }
            val testPressed by testInteraction.collectIsPressedAsState()
            val testScale by animateFloatAsState(
                targetValue = if (testPressed) 0.96f else 1f,
                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                label = "testScale"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onRunFullSelfTest,
                    shape = RoundedCornerShape(22.dp),
                    color = poppy.violetPop,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(58.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Test Everything",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                    }
                }

                Surface(
                    onClick = onTestAlarm,
                    enabled = uiState.guardStatus == GuardStatus.IDLE,
                    interactionSource = testInteraction,
                    shape = RoundedCornerShape(22.dp),
                    color = poppy.cardElevated,
                    border = BorderStroke(
                        2.dp,
                        if (uiState.guardStatus == GuardStatus.IDLE) {
                            poppy.alarmCoral.copy(alpha = 0.7f)
                        } else {
                            poppy.cardStroke
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(58.dp)
                        .scale(testScale)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        val testColor = if (uiState.guardStatus == GuardStatus.IDLE) poppy.alarmCoral else poppy.inkMuted
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = testColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (uiState.guardStatus == GuardStatus.IDLE) {
                                "Test Siren (3s)"
                            } else {
                                "Disarm first"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = testColor
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ExpressiveHeroControl(
    uiState: GuardUiState,
    settings: GuardSettings,
    heroColor: Color,
    heroGlow: Color,
    contentColor: Color,
    watermarkColor: Color,
    inkPrimary: Color,
    inkMuted: Color,
    stickerYellow: Color,
    onStickerYellow: Color,
    onArmOrDisarm: () -> Unit
) {
    val isEnabled = uiState.guardStatus != GuardStatus.IDLE || uiState.isCharging
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val pressScale by animateFloatAsState(
        targetValue = when {
            isPressed && isEnabled -> 0.90f
            uiState.guardStatus == GuardStatus.ARMED -> 1.03f
            else -> 1f
        },
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "pressScale"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "heroMotion")
    val slowSpin by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (uiState.guardStatus) {
                    GuardStatus.ALARMING -> 3500
                    GuardStatus.GRACE -> 5000
                    GuardStatus.ARMED -> 18000
                    GuardStatus.IDLE -> 32000
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "slowSpin"
    )

    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (uiState.guardStatus == GuardStatus.GRACE || uiState.guardStatus == GuardStatus.ALARMING) {
                    950
                } else {
                    2200
                },
                easing = LinearEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseProgress"
    )

    val shape = when (uiState.guardStatus) {
        GuardStatus.IDLE -> MaterialShapes.Cookie9Sided.toShape()
        GuardStatus.ARMED -> MaterialShapes.Clover4Leaf.toShape()
        GuardStatus.GRACE -> MaterialShapes.Sunny.toShape()
        GuardStatus.ALARMING -> MaterialShapes.SoftBurst.toShape()
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(292.dp),
            contentAlignment = Alignment.Center
        ) {
            // Weird Move: oversized typographic watermark sitting behind the morphing expressive shape
            Text(
                text = when (uiState.guardStatus) {
                    GuardStatus.IDLE -> "${uiState.batteryPct}"
                    GuardStatus.ARMED -> "ON"
                    GuardStatus.GRACE -> "0${uiState.graceRemainingSec}"
                    GuardStatus.ALARMING -> "!!"
                },
                fontSize = 152.sp,
                fontWeight = FontWeight.Black,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = (-8).sp,
                color = watermarkColor,
                modifier = Modifier.align(Alignment.Center)
            )

            // Concentric radar pulse rings when live
            if (uiState.guardStatus != GuardStatus.IDLE) {
                Canvas(modifier = Modifier.size(286.dp)) {
                    val baseRadius = size.minDimension * 0.34f
                    val maxExpand = size.minDimension * 0.16f
                    val r1 = baseRadius + maxExpand * pulseProgress
                    val alpha1 = (1f - pulseProgress) * 0.50f
                    drawCircle(
                        color = heroGlow.copy(alpha = alpha1),
                        radius = r1,
                        style = Stroke(width = 6.dp.toPx())
                    )
                    val p2 = (pulseProgress + 0.5f) % 1f
                    val r2 = baseRadius + maxExpand * p2
                    val alpha2 = (1f - p2) * 0.35f
                    drawCircle(
                        color = heroGlow.copy(alpha = alpha2),
                        radius = r2,
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            }

            // Morphing rotating outer silhouette (expressive Material 3 shape!)
            Box(
                modifier = Modifier
                    .size(230.dp)
                    .scale(pressScale)
                    .rotate(if (isEnabled) slowSpin else 0f)
                    .shadow(
                        elevation = if (isEnabled) 22.dp else 4.dp,
                        shape = shape,
                        ambientColor = heroGlow,
                        spotColor = heroGlow
                    )
                    .clip(shape)
                    .background(heroColor)
                    .clickable(
                        enabled = isEnabled,
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onArmOrDisarm
                    )
            )

            // Non-rotating crisp content centered on top of the spinning expressive polygon
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.scale(pressScale)
            ) {
                Icon(
                    imageVector = when (uiState.guardStatus) {
                        GuardStatus.IDLE -> Icons.Rounded.LockOpen
                        GuardStatus.ARMED -> Icons.Rounded.Lock
                        GuardStatus.GRACE, GuardStatus.ALARMING -> Icons.Rounded.Warning
                    },
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(54.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when (uiState.guardStatus) {
                        GuardStatus.IDLE -> "ARM"
                        GuardStatus.ARMED -> "DISARM"
                        GuardStatus.GRACE -> "${uiState.graceRemainingSec}s"
                        GuardStatus.ALARMING -> "STOP"
                    },
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.5.sp,
                    color = contentColor,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFeatureSettings = "tnum"
                    )
                )
                Text(
                    text = when (uiState.guardStatus) {
                        GuardStatus.IDLE -> if (uiState.isCharging) "TAP TO LOCK IN" else "PLUG IN FIRST"
                        GuardStatus.ARMED -> "JUICE GUARDED"
                        GuardStatus.GRACE -> "TAP TO CANCEL"
                        GuardStatus.ALARMING -> "UNLOCK ALARM"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = contentColor.copy(alpha = 0.9f)
                )
            }

            // Sticker pop badge when Instant 0s mode is armed or ready
            if (settings.graceSec == 0 && uiState.guardStatus != GuardStatus.ALARMING) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = stickerYellow,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 18.dp, end = 22.dp)
                        .rotate(6f)
                ) {
                    Text(
                        text = "0S INSTANT",
                        style = MaterialTheme.typography.labelSmall,
                        color = onStickerYellow,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Text(
            text = when {
                uiState.guardStatus == GuardStatus.IDLE && !uiState.isCharging && settings.rearmOnPlugIn ->
                    "Standby on: plugging in your charger arms automatically."
                uiState.guardStatus == GuardStatus.IDLE && !uiState.isCharging ->
                    "Connect your charger to arm. Takes under 1% battery overnight."
                uiState.guardStatus == GuardStatus.IDLE && settings.graceSec == 0 ->
                    "Berth-ready: unplugging fires the siren with zero delay."
                uiState.guardStatus == GuardStatus.IDLE ->
                    "Plugged in! Unplugging waits ${settings.graceSec}s before blasting."
                uiState.guardStatus == GuardStatus.ARMED ->
                    "Watching the cable. Volume stays pinned to max if pulled."
                uiState.guardStatus == GuardStatus.GRACE ->
                    "Cable pulled! Alarm blasts in ${uiState.graceRemainingSec}s…"
                else ->
                    "Alarm active! Verify fingerprint or PIN to silence."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (uiState.guardStatus == GuardStatus.ALARMING) heroColor else inkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        if (uiState.guardStatus == GuardStatus.ARMED) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = inkPrimary.copy(alpha = 0.7f),
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Safe to lock your screen and sleep",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = inkPrimary.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun PoppyChecklistCard(
    status: PermissionStatus,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onFixNotifications: () -> Unit,
    onFixFullScreenIntent: () -> Unit,
    onFixBatteryOptimization: () -> Unit
) {
    val poppy = GuardTheme.poppy
    val missingCount = listOf(
        status.notificationsGranted,
        status.fullScreenIntentGranted,
        status.batteryUnrestricted
    ).count { !it }

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = poppy.graceContainer,
        border = BorderStroke(1.5.dp, poppy.graceAmber.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = poppy.graceAmber,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "$missingCount",
                                style = MaterialTheme.typography.labelLarge,
                                color = poppy.onGrace
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Setup Checklist",
                            style = MaterialTheme.typography.titleSmall,
                            color = poppy.inkPrimary
                        )
                        Text(
                            text = "Required so One UI never sleeps the siren",
                            style = MaterialTheme.typography.bodySmall,
                            color = poppy.inkMuted
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = poppy.inkPrimary
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PoppyChecklistRow(
                        label = "Notifications",
                        granted = status.notificationsGranted,
                        helper = "Keeps live watch & alarm controls visible",
                        onClick = onFixNotifications
                    )
                    PoppyChecklistRow(
                        label = "Full-Screen Alarm Alert",
                        granted = status.fullScreenIntentGranted,
                        helper = "Wakes the screen over your lock screen",
                        onClick = onFixFullScreenIntent
                    )
                    PoppyChecklistRow(
                        label = "Unrestricted Battery",
                        granted = status.batteryUnrestricted,
                        helper = if (PermissionHelper.isSamsungDevice()) {
                            "Required for S25 Ultra overnight reliability"
                        } else {
                            "Prevents Android from killing the watch"
                        },
                        onClick = onFixBatteryOptimization
                    )
                }
            }
        }
    }
}

@Composable
private fun PoppyChecklistRow(
    label: String,
    granted: Boolean,
    helper: String,
    onClick: () -> Unit
) {
    val poppy = GuardTheme.poppy
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = poppy.cardElevated,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !granted, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                contentDescription = null,
                tint = if (granted) poppy.armedMint else poppy.graceAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleSmall,
                    color = poppy.inkPrimary
                )
                Text(
                    text = if (granted) "Ready to go" else helper,
                    style = MaterialTheme.typography.bodySmall,
                    color = poppy.inkMuted
                )
            }
            if (!granted) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Fix",
                    tint = poppy.inkMuted
                )
            }
        }
    }
}
