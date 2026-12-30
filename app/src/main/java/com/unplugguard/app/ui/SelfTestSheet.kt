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
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.GraphicEq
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
import com.unplugguard.app.data.SelfTestFixAction
import com.unplugguard.app.data.SelfTestItem
import com.unplugguard.app.data.SelfTestReport
import com.unplugguard.app.data.SelfTestSeverity
import com.unplugguard.app.ui.theme.GuardTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelfTestSheet(
    report: SelfTestReport,
    guardStatus: GuardStatus,
    onDismiss: () -> Unit,
    onRerun: () -> Unit,
    onFixAction: (SelfTestFixAction) -> Unit,
    onRunLiveBlast: () -> Unit
) {
    val poppy = GuardTheme.poppy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val badgeColor = when {
        report.hasFailures -> poppy.alarmCoral
        report.warnCount > 0 -> poppy.stickerYellow
        else -> poppy.armedMint
    }
    val badgeTextColor = when {
        report.hasFailures -> Color.White
        report.warnCount > 0 -> poppy.onStickerYellow
        else -> poppy.onArmed
    }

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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "FULL SYSTEM DIAGNOSTIC",
                        style = MaterialTheme.typography.labelSmall,
                        color = poppy.violetPop
                    )
                    Text(
                        text = when {
                            report.allPassed -> "All Systems Ready!"
                            report.hasFailures -> "Action Required"
                            else -> "Almost Airtight"
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = poppy.inkPrimary
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor
                ) {
                    Text(
                        text = "${report.passCount}/${report.totalCount} PASS",
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }

            Text(
                text = "Checks permissions, battery, DND, alarm audio, vibration, torch flash, and lock-screen auth. Tap any highlighted item to fix it right away.",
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
                    report.items.forEach { item ->
                        SelfTestItemRow(
                            item = item,
                            onClick = {
                                if (item.fixAction != SelfTestFixAction.NONE) {
                                    onFixAction(item.fixAction)
                                }
                            }
                        )
                    }
                }
            }

            val canLiveTest = guardStatus == GuardStatus.IDLE
            Button(
                onClick = {
                    onDismiss()
                    onRunLiveBlast()
                },
                enabled = canLiveTest,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = poppy.alarmCoral,
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (canLiveTest) {
                        "Run Live 3s Siren + Strobe + Lock Blast"
                    } else {
                        "Disarm first to run live blast test"
                    },
                    fontWeight = FontWeight.ExtraBold
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRerun,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Re-run Checks", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = poppy.violetPop,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                ) {
                    Text("Done", fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

@Composable
private fun SelfTestItemRow(
    item: SelfTestItem,
    onClick: () -> Unit
) {
    val poppy = GuardTheme.poppy
    val clickable = item.severity != SelfTestSeverity.PASS && item.fixAction != SelfTestFixAction.NONE
    val rowBg = when (item.severity) {
        SelfTestSeverity.PASS -> poppy.canvas
        SelfTestSeverity.WARN -> poppy.graceContainer
        SelfTestSeverity.FAIL -> poppy.alarmCoral.copy(alpha = 0.14f)
    }
    val tint = when (item.severity) {
        SelfTestSeverity.PASS -> poppy.armedMint
        SelfTestSeverity.WARN -> poppy.graceAmber
        SelfTestSeverity.FAIL -> poppy.alarmCoral
    }
    val icon = when (item.severity) {
        SelfTestSeverity.PASS -> Icons.Rounded.CheckCircle
        SelfTestSeverity.WARN -> Icons.Rounded.Warning
        SelfTestSeverity.FAIL -> Icons.Rounded.Error
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = rowBg,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = clickable, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = tint.copy(alpha = 0.2f),
                modifier = Modifier.size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = poppy.inkPrimary
                )
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = poppy.inkMuted
                )
            }
            if (clickable) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.fixLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = tint
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = item.fixLabel,
                        tint = tint,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
