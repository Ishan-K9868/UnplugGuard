package com.unplugguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FactCheck
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.unplugguard.app.data.GuardPreferences
import com.unplugguard.app.data.GuardSettings
import com.unplugguard.app.data.SafeWordMatcher
import com.unplugguard.app.data.ThemeMode
import com.unplugguard.app.ui.theme.GuardTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    settings: GuardSettings,
    notificationAccessGranted: Boolean,
    appVersionName: String,
    customToneTitle: String?,
    onDismiss: () -> Unit,
    onMaxProtectionChange: (Boolean) -> Unit,
    onGraceChange: (Int) -> Unit,
    onStrobeChange: (Boolean) -> Unit,
    onVibrateChange: (Boolean) -> Unit,
    onAutoArmChange: (Boolean) -> Unit,
    onRearmOnPlugInChange: (Boolean) -> Unit,
    onDisarmOnReplugChange: (Boolean) -> Unit,
    onSafeWordEnabledChange: (Boolean) -> Unit,
    onSaveAndEnableSafeWord: (String) -> Unit,
    onSafeWordChange: (String) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onSelectSystemDefaultTone: () -> Unit,
    onSelectBuiltInSiren: () -> Unit,
    onPickCustomTone: () -> Unit,
    onOpenBatteryDialog: () -> Unit,
    onRunFullSelfTest: () -> Unit,
    onCheckForUpdate: () -> Unit
) {
    val poppy = GuardTheme.poppy
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val lockedByMax = settings.maxProtection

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column {
                Text(
                    text = "CONTROL DECK",
                    style = MaterialTheme.typography.labelSmall,
                    color = poppy.violetPop
                )
                Text(
                    text = "Guard Settings",
                    style = MaterialTheme.typography.headlineMedium,
                    color = poppy.inkPrimary
                )
            }

            // Max Protection Mode Card
            SettingsGroupCard(eyebrow = if (lockedByMax) "MAX PROTECTION · LOCKED ON" else "MAXIMUM SECURITY") {
                ToggleRow(
                    title = "Max Protection Mode",
                    subtitle = "Locks 0s grace, auto re-arm on plug-in & screen-off, strobe + vibrate ON, no replug cancel, and requires warning + fingerprint/PIN to disarm.",
                    checked = settings.maxProtection,
                    onCheckedChange = onMaxProtectionChange
                )
            }

            // Grace Period Card
            SettingsGroupCard(eyebrow = if (lockedByMax) "TRIGGER DELAY · LOCKED AT 0s" else "TRIGGER DELAY") {
                Text(
                    text = if (lockedByMax) {
                        "Locked to 0s Instant by Max Protection."
                    } else {
                        "Pick 0s for train sleep so the siren blasts the moment your cable is pulled."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = poppy.inkMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GuardPreferences.ALLOWED_GRACE_OPTIONS.forEach { sec ->
                        val isZero = sec == 0
                        val selected = settings.graceSec == sec
                        FilterChip(
                            selected = selected,
                            enabled = !lockedByMax,
                            onClick = { onGraceChange(sec) },
                            shape = RoundedCornerShape(14.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (isZero) poppy.stickerYellow else poppy.violetPop,
                                selectedLabelColor = if (isZero) poppy.onStickerYellow else Color.White
                            ),
                            label = {
                                Text(
                                    text = if (isZero) "0s Instant" else "${sec}s",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        )
                    }
                }
            }

            // Appearance Card (System / Light / Dark + Dynamic Color)
            SettingsGroupCard(eyebrow = "APPEARANCE") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Triple(ThemeMode.SYSTEM, "Auto", Icons.Rounded.BrightnessAuto),
                        Triple(ThemeMode.LIGHT, "Light", Icons.Rounded.LightMode),
                        Triple(ThemeMode.DARK, "Dark", Icons.Rounded.DarkMode)
                    ).forEach { (mode, label, icon) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            shape = RoundedCornerShape(14.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = null,
                                    modifier = Modifier.padding(start = 2.dp)
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = poppy.violetPop,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White
                            ),
                            label = { Text(label, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                ToggleRow(
                    title = "Material You Dynamic Color",
                    subtitle = "Blend with wallpaper colors instead of the custom poppy palette",
                    checked = settings.useDynamicColor,
                    onCheckedChange = onDynamicColorChange
                )
            }

            // Tone Picker Card
            SettingsGroupCard(eyebrow = if (lockedByMax) "SIREN SOUND · LOCKED BY MAX PROTECTION" else "SIREN SOUND") {
                val isDefault = settings.toneUri.isBlank()
                val isBuiltIn = settings.toneUri == GuardPreferences.TONE_BUILTIN_SIREN
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = isDefault,
                        enabled = !lockedByMax,
                        onClick = onSelectSystemDefaultTone,
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = poppy.electricCyan,
                            selectedLabelColor = Color(0xFF002833)
                        ),
                        label = { Text("System Alarm", fontWeight = FontWeight.Bold) }
                    )
                    FilterChip(
                        selected = isBuiltIn,
                        enabled = !lockedByMax,
                        onClick = onSelectBuiltInSiren,
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = poppy.electricCyan,
                            selectedLabelColor = Color(0xFF002833)
                        ),
                        label = { Text("Dual-Tone Siren", fontWeight = FontWeight.Bold) }
                    )
                }
                OutlinedButton(
                    onClick = onPickCustomTone,
                    enabled = !lockedByMax,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    val buttonText = when {
                        !isDefault && !isBuiltIn && !customToneTitle.isNullOrBlank() -> "Tone: $customToneTitle"
                        !isDefault && !isBuiltIn -> "Custom Alarm Selected (Change)"
                        else -> "Pick Custom System Tone"
                    }
                    Text(buttonText, fontWeight = FontWeight.Bold)
                }
            }

            // Hardware & Trigger Toggles Card
            SettingsGroupCard(
                eyebrow = if (lockedByMax) {
                    "ALARM HARDWARE & RULES · LOCKED BY MAX PROTECTION"
                } else {
                    "ALARM HARDWARE & RULES"
                }
            ) {
                ToggleRow(
                    title = "Flashlight Strobe",
                    subtitle = "Pulse rear camera flash rapidly while alarming",
                    checked = settings.strobe,
                    enabled = !lockedByMax,
                    onCheckedChange = onStrobeChange
                )
                ToggleRow(
                    title = "Vibration",
                    subtitle = "Strong repeating waveform pattern during alarm",
                    checked = settings.vibrate,
                    enabled = !lockedByMax,
                    onCheckedChange = onVibrateChange
                )
                ToggleRow(
                    title = "Auto-Arm on Screen Off",
                    subtitle = "Arms when screen locks while plugged in (keeps quiet standby running)",
                    checked = settings.autoArmOnScreenOff,
                    enabled = !lockedByMax,
                    onCheckedChange = onAutoArmChange
                )
                ToggleRow(
                    title = "Re-arm on Plug-In",
                    subtitle = "Auto-arms each time you plug in (great for multi-day train trips; keeps quiet standby running)",
                    checked = settings.rearmOnPlugIn,
                    enabled = !lockedByMax,
                    onCheckedChange = onRearmOnPlugInChange
                )
                ToggleRow(
                    title = "Cancel Countdown on Replug (Grace Only)",
                    subtitle = "If plugged back in before the siren blasts, cancels the countdown and stays armed. Keep OFF for train sleep.",
                    checked = settings.disarmOnReplug,
                    enabled = !lockedByMax,
                    onCheckedChange = onDisarmOnReplugChange
                )
            }

            // Remote Safe-Word Trigger Card
            val safeWordLocked = settings.isSafeWordLockedByMaxProtection
            var safeWordDraft by remember(settings.safeWord) { mutableStateOf(settings.safeWord) }
            val normalizedDraft = SafeWordMatcher.normalize(safeWordDraft)
            SettingsGroupCard(
                eyebrow = if (safeWordLocked) {
                    "REMOTE SAFE-WORD · LOCKED BY MAX PROTECTION"
                } else {
                    "REMOTE SAFE-WORD ALARM"
                }
            ) {
                ToggleRow(
                    title = "Alarm on Safe Word",
                    subtitle = "Watches all app notifications (WhatsApp, SMS, group chats, etc.) locally for an exact match (ignores case and trailing . / !). Works even when unplugged.",
                    checked = settings.safeWordEnabled,
                    enabled = !safeWordLocked && (settings.safeWordEnabled || normalizedDraft.isNotEmpty()),
                    onCheckedChange = { enabled ->
                        if (enabled) {
                            onSaveAndEnableSafeWord(normalizedDraft)
                        } else {
                            onSafeWordEnabledChange(false)
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = safeWordDraft,
                        onValueChange = { if (it.length <= 64) safeWordDraft = it },
                        enabled = !safeWordLocked,
                        singleLine = true,
                        label = { Text("Safe word") },
                        placeholder = { Text("e.g. stolen") },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !safeWordLocked && normalizedDraft != settings.safeWord,
                        onClick = { onSafeWordChange(normalizedDraft) },
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text("Save", fontWeight = FontWeight.Bold)
                    }
                }

                if (normalizedDraft.isNotEmpty()) {
                    Text(
                        text = "Matches exactly \"$normalizedDraft\" (also \"${normalizedDraft.replaceFirstChar { it.uppercase() }}!\" / \".\"). Ignores sentences and \"?\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = poppy.inkMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (notificationAccessGranted) poppy.armedContainer else poppy.graceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = if (notificationAccessGranted) poppy.armedMint else poppy.graceAmber
                            )
                            Text(
                                text = if (notificationAccessGranted) {
                                    "Notification Access Granted"
                                } else {
                                    "Notification Access Needed"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = poppy.inkPrimary
                            )
                        }
                        if (!notificationAccessGranted) {
                            Text(
                                text = "Android 13–17 sideloaded apps: open App Info → ⋮ → Allow restricted settings first, then turn ON UnplugGuard in Notification access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = poppy.inkMuted
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onOpenAppInfo,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("App Info", fontWeight = FontWeight.Bold)
                                }
                                Button(
                                    onClick = onOpenNotificationAccess,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1.3f)
                                ) {
                                    Text("Allow Access", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = {
                    onDismiss()
                    onOpenBatteryDialog()
                },
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.BatterySaver,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text("Battery & Samsung Sleep Setup", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onRunFullSelfTest()
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.FactCheck,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text("Test All", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onCheckForUpdate()
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text("Update (v$appVersionName)", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}

@Composable
private fun SettingsGroupCard(
    eyebrow: String,
    content: @Composable () -> Unit
) {
    val poppy = GuardTheme.poppy
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = poppy.cardElevated,
        border = BorderStroke(1.5.dp, poppy.cardStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelSmall,
                color = poppy.violetPop
            )
            content()
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit
) {
    val poppy = GuardTheme.poppy
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) poppy.inkPrimary else poppy.inkMuted
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = poppy.inkMuted
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}
