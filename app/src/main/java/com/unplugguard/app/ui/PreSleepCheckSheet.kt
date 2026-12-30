package com.unplugguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unplugguard.app.data.GuardStatus
import com.unplugguard.app.data.GuardUiState
import com.unplugguard.app.ui.theme.GuardTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreSleepCheckSheet(
    uiState: GuardUiState,
    graceSec: Int,
    permissionStatus: PermissionStatus,
    onDismiss: () -> Unit,
    onRefresh: () -> Unit,
    onSetZeroGrace: () -> Unit,
    onFixBattery: () -> Unit,
    onFixFullScreenIntent: () -> Unit,
    onFixNotifications: () -> Unit,
    onFixDnd: () -> Unit,
    onFixAlarmStream: () -> Unit,
    onArmNow: () -> Unit
) {
    val poppy = GuardTheme.poppy
    val result = permissionStatus.toPreSleepResult(graceSec)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = poppy.canvas
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "PRE-SLEEP CHECK",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (result.allReady) poppy.armedMint else poppy.graceAmber
                    )
                    Text(
                        text = if (result.allReady) "Berth-Ready!" else "Quick Check Needed",
                        style = MaterialTheme.typography.headlineMedium,
                        color = poppy.inkPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (result.allReady) poppy.armedContainer else poppy.stickerYellow
                ) {
                    Text(
                        text = "${result.readyCount}/${result.totalCount} OK",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (result.allReady) poppy.onArmed else poppy.onStickerYellow,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Text(
                text = "Tap any amber item below to fix it before locking your phone for the night.",
                style = MaterialTheme.typography.bodySmall,
                color = poppy.inkMuted
            )

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = poppy.cardElevated,
                border = BorderStroke(1.5.dp, poppy.cardStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CheckItemRow(
                        title = "0s Instant Grace",
                        subtitle = if (result.graceIsInstant) {
                            "Siren blasts immediately on unplug"
                        } else {
                            "Currently ${graceSec}s — tap to switch to 0s"
                        },
                        ok = result.graceIsInstant,
                        actionLabel = "Set 0s",
                        onClick = onSetZeroGrace
                    )
                    CheckItemRow(
                        title = "Unrestricted Battery",
                        subtitle = if (result.batteryUnrestricted) {
                            "Exempt from battery optimization"
                        } else {
                            if (PermissionHelper.isSamsungDevice()) {
                                "Set Unrestricted + Never auto sleeping apps"
                            } else {
                                "Tap to disable battery optimization"
                            }
                        },
                        ok = result.batteryUnrestricted,
                        actionLabel = "Fix",
                        onClick = onFixBattery
                    )
                    CheckItemRow(
                        title = "Full-Screen Alarm Alert",
                        subtitle = if (result.fullScreenIntentGranted) {
                            "Can wake screen over lock screen"
                        } else {
                            "Tap to allow full-screen notifications"
                        },
                        ok = result.fullScreenIntentGranted,
                        actionLabel = "Allow",
                        onClick = onFixFullScreenIntent
                    )
                    CheckItemRow(
                        title = "Notifications",
                        subtitle = if (result.notificationsGranted) {
                            "Live watch and alarm alerts allowed"
                        } else {
                            "Tap to allow notifications"
                        },
                        ok = result.notificationsGranted,
                        actionLabel = "Allow",
                        onClick = onFixNotifications
                    )
                    val dndSubtitle = when (result.dndAlarmStatus) {
                        com.unplugguard.app.data.DndAlarmStatus.ALLOWED ->
                            "Siren uses Alarm stream to ring over Silent, Vibrate & DND (note: per-mode Sleep overrides may differ)."
                        com.unplugguard.app.data.DndAlarmStatus.BLOCKED ->
                            "Total Silence or DND blocks alarms — allow Alarms in DND settings."
                        com.unplugguard.app.data.DndAlarmStatus.UNKNOWN ->
                            "Couldn't read DND policy automatically — open DND settings and confirm Alarms are allowed."
                    }
                    CheckItemRow(
                        title = "DND Allows Alarms",
                        subtitle = dndSubtitle,
                        ok = result.dndAllowsAlarms,
                        actionLabel = "Open",
                        onClick = onFixDnd
                    )
                    val volDetail = if (permissionStatus.alarmMaxVolume > 0) {
                        "Current ${permissionStatus.alarmVolume}/${permissionStatus.alarmMaxVolume} • auto-locks max on trigger"
                    } else {
                        "Tap to inspect system alarm volume"
                    }
                    CheckItemRow(
                        title = "Alarm Audio Stream",
                        subtitle = if (result.alarmStreamReady) volDetail else "Stream appears muted — check Sound settings",
                        ok = result.alarmStreamReady,
                        actionLabel = "Check",
                        onClick = onFixAlarmStream
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRefresh,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Re-check", fontWeight = FontWeight.Bold)
                }

                val canArm = uiState.guardStatus == GuardStatus.IDLE && uiState.isCharging
                Button(
                    onClick = {
                        if (canArm) onArmNow()
                        onDismiss()
                    },
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (result.allReady) poppy.armedMint else poppy.violetPop,
                        contentColor = if (result.allReady) poppy.onArmed else Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(52.dp)
                ) {
                    if (canArm) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Arm & Close", fontWeight = FontWeight.ExtraBold)
                    } else {
                        Text("Done", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))
        }
    }
}

@Composable
private fun CheckItemRow(
    title: String,
    subtitle: String,
    ok: Boolean,
    actionLabel: String,
    onClick: () -> Unit
) {
    val poppy = GuardTheme.poppy
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (ok) poppy.canvas else poppy.graceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !ok, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (ok) poppy.armedContainer else poppy.graceAmber.copy(alpha = 0.25f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                        contentDescription = null,
                        tint = if (ok) poppy.armedMint else poppy.graceAmber,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = poppy.inkPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = poppy.inkMuted
                )
            }
            if (!ok) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = poppy.graceAmber
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = actionLabel,
                        tint = poppy.graceAmber,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
