package com.unplugguard.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.guardDataStore: DataStore<Preferences> by preferencesDataStore(name = "guard_prefs")

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

data class GuardSettings(
    val graceSec: Int = 3,
    val strobe: Boolean = true,
    val vibrate: Boolean = true,
    val autoArmOnScreenOff: Boolean = false,
    val disarmOnReplug: Boolean = false,
    /** Empty string = system default alarm URI; "builtin_siren" = dual-tone AudioTrack siren. */
    val toneUri: String = "",
    val batteryPopupDismissed: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val useDynamicColor: Boolean = false,
    val rearmOnPlugIn: Boolean = false,
    val maxProtection: Boolean = false,
    val safeWordEnabled: Boolean = false,
    val safeWord: String = "",
    val lastEvent: LastGuardEvent? = null
) {
    /**
     * When Max Protection is ON, enforce the strictest anti-theft rules regardless of
     * any individual persisted flag.
     */
    fun effective(): GuardSettings = if (maxProtection) {
        copy(
            graceSec = 0,
            strobe = true,
            vibrate = true,
            autoArmOnScreenOff = true,
            rearmOnPlugIn = true,
            disarmOnReplug = false
        )
    } else {
        this
    }

    val isSafeWordLockedByMaxProtection: Boolean
        get() = maxProtection && safeWordEnabled && SafeWordMatcher.isConfigured(safeWord)
}

data class PersistedGuardState(
    val status: GuardStatus = GuardStatus.IDLE,
    val unplugTimestampMs: Long? = null,
    val savedAlarmVolume: Int? = null
)

class GuardPreferences(private val context: Context) {

    private object Keys {
        val GRACE_SEC = intPreferencesKey("grace_sec")
        val STROBE = booleanPreferencesKey("strobe")
        val VIBRATE = booleanPreferencesKey("vibrate")
        val AUTO_ARM_ON_SCREEN_OFF = booleanPreferencesKey("auto_arm_on_screen_off")
        val DISARM_ON_REPLUG = booleanPreferencesKey("disarm_on_replug")
        val TONE_URI = stringPreferencesKey("tone_uri")
        val BATTERY_POPUP_DISMISSED = booleanPreferencesKey("battery_popup_dismissed")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_DYNAMIC_COLOR = booleanPreferencesKey("use_dynamic_color")
        val REARM_ON_PLUG_IN = booleanPreferencesKey("rearm_on_plug_in")
        val MAX_PROTECTION = booleanPreferencesKey("max_protection")
        val SAFE_WORD_ENABLED = booleanPreferencesKey("safe_word_enabled")
        val SAFE_WORD = stringPreferencesKey("safe_word")
        val LAST_EVENT_TS = longPreferencesKey("last_event_ts")
        val LAST_EVENT_OUTCOME = stringPreferencesKey("last_event_outcome")
        val LAST_EVENT_DURATION_SEC = intPreferencesKey("last_event_duration_sec")
        val ACTIVE_GUARD_STATUS = stringPreferencesKey("active_guard_status")
        val ACTIVE_UNPLUG_TS = longPreferencesKey("active_unplug_ts")
        val SAVED_ALARM_VOLUME = intPreferencesKey("saved_alarm_volume")
    }

    val persistedStateFlow: Flow<PersistedGuardState> = context.guardDataStore.data.map { prefs ->
        val rawStatus = prefs[Keys.ACTIVE_GUARD_STATUS]
        val status = GuardStatus.entries.firstOrNull { it.name == rawStatus } ?: GuardStatus.IDLE
        val unplugTs = prefs[Keys.ACTIVE_UNPLUG_TS]?.takeIf { it > 0L }
        val savedVol = prefs[Keys.SAVED_ALARM_VOLUME]?.takeIf { it >= 0 }
        PersistedGuardState(
            status = status,
            unplugTimestampMs = unplugTs,
            savedAlarmVolume = savedVol
        )
    }

    val settingsFlow: Flow<GuardSettings> = context.guardDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE]
        val parsedTheme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
        val lastTs = prefs[Keys.LAST_EVENT_TS] ?: 0L
        val lastOutcomeRaw = prefs[Keys.LAST_EVENT_OUTCOME]
        val lastOutcome = GuardEventOutcome.entries.firstOrNull { it.name == lastOutcomeRaw }
        val lastEvent = if (lastTs > 0L && lastOutcome != null) {
            LastGuardEvent(
                timestampMs = lastTs,
                outcome = lastOutcome,
                durationSec = (prefs[Keys.LAST_EVENT_DURATION_SEC] ?: 0).coerceAtLeast(0)
            )
        } else {
            null
        }
        GuardSettings(
            graceSec = prefs[Keys.GRACE_SEC] ?: 3,
            strobe = prefs[Keys.STROBE] ?: true,
            vibrate = prefs[Keys.VIBRATE] ?: true,
            autoArmOnScreenOff = prefs[Keys.AUTO_ARM_ON_SCREEN_OFF] ?: false,
            disarmOnReplug = prefs[Keys.DISARM_ON_REPLUG] ?: false,
            toneUri = prefs[Keys.TONE_URI] ?: "",
            batteryPopupDismissed = prefs[Keys.BATTERY_POPUP_DISMISSED] ?: false,
            themeMode = parsedTheme,
            useDynamicColor = prefs[Keys.USE_DYNAMIC_COLOR] ?: false,
            rearmOnPlugIn = prefs[Keys.REARM_ON_PLUG_IN] ?: false,
            maxProtection = prefs[Keys.MAX_PROTECTION] ?: false,
            safeWordEnabled = prefs[Keys.SAFE_WORD_ENABLED] ?: false,
            safeWord = prefs[Keys.SAFE_WORD] ?: "",
            lastEvent = lastEvent
        ).effective()
    }

    suspend fun setGraceSec(seconds: Int) {
        val clamped = if (seconds in ALLOWED_GRACE_OPTIONS) seconds else 3
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.GRACE_SEC] = clamped
        }
    }

    suspend fun setStrobe(enabled: Boolean) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.STROBE] = enabled
        }
    }

    suspend fun setVibrate(enabled: Boolean) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.VIBRATE] = enabled
        }
    }

    suspend fun setAutoArmOnScreenOff(enabled: Boolean) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.AUTO_ARM_ON_SCREEN_OFF] = enabled
        }
    }

    suspend fun setDisarmOnReplug(enabled: Boolean) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.DISARM_ON_REPLUG] = enabled
        }
    }

    suspend fun setToneUri(uri: String) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.TONE_URI] = uri
        }
    }

    suspend fun setBatteryPopupDismissed(dismissed: Boolean) {
        context.guardDataStore.edit { it[Keys.BATTERY_POPUP_DISMISSED] = dismissed }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.guardDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.guardDataStore.edit { it[Keys.USE_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setRearmOnPlugIn(enabled: Boolean) {
        context.guardDataStore.edit {
            if (it[Keys.MAX_PROTECTION] != true) it[Keys.REARM_ON_PLUG_IN] = enabled
        }
    }

    suspend fun setMaxProtection(enabled: Boolean) {
        context.guardDataStore.edit { prefs ->
            prefs[Keys.MAX_PROTECTION] = enabled
            if (enabled) {
                prefs[Keys.GRACE_SEC] = 0
                prefs[Keys.STROBE] = true
                prefs[Keys.VIBRATE] = true
                prefs[Keys.AUTO_ARM_ON_SCREEN_OFF] = true
                prefs[Keys.REARM_ON_PLUG_IN] = true
                prefs[Keys.DISARM_ON_REPLUG] = false
            }
        }
    }

    suspend fun setSafeWordEnabled(enabled: Boolean) {
        context.guardDataStore.edit { prefs ->
            val currentWord = prefs[Keys.SAFE_WORD].orEmpty()
            val locked = prefs[Keys.MAX_PROTECTION] == true &&
                prefs[Keys.SAFE_WORD_ENABLED] == true &&
                SafeWordMatcher.isConfigured(currentWord)
            if (locked && !enabled) return@edit
            if (enabled && !SafeWordMatcher.isConfigured(currentWord)) return@edit
            prefs[Keys.SAFE_WORD_ENABLED] = enabled
        }
    }

    suspend fun setSafeWord(word: String) {
        val cleaned = truncateSafely(SafeWordMatcher.normalize(word), 64)
        context.guardDataStore.edit { prefs ->
            val locked = prefs[Keys.MAX_PROTECTION] == true &&
                prefs[Keys.SAFE_WORD_ENABLED] == true &&
                SafeWordMatcher.isConfigured(prefs[Keys.SAFE_WORD].orEmpty())
            if (locked) return@edit
            prefs[Keys.SAFE_WORD] = cleaned
            if (cleaned.isEmpty()) {
                prefs[Keys.SAFE_WORD_ENABLED] = false
            }
        }
    }

    suspend fun saveAndEnableSafeWord(word: String) {
        val cleaned = truncateSafely(SafeWordMatcher.normalize(word), 64)
        context.guardDataStore.edit { prefs ->
            val locked = prefs[Keys.MAX_PROTECTION] == true &&
                prefs[Keys.SAFE_WORD_ENABLED] == true &&
                SafeWordMatcher.isConfigured(prefs[Keys.SAFE_WORD].orEmpty())
            if (locked) return@edit
            if (cleaned.isEmpty()) return@edit
            prefs[Keys.SAFE_WORD] = cleaned
            prefs[Keys.SAFE_WORD_ENABLED] = true
        }
    }

    private fun truncateSafely(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        var end = maxChars
        if (end > 0 && Character.isHighSurrogate(text[end - 1])) {
            end -= 1
        }
        return text.substring(0, end)
    }

    suspend fun saveActiveGuardState(status: GuardStatus, unplugTimestampMs: Long? = null) {
        context.guardDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_GUARD_STATUS] = status.name
            if (unplugTimestampMs != null && unplugTimestampMs > 0L) {
                prefs[Keys.ACTIVE_UNPLUG_TS] = unplugTimestampMs
            } else if (status == GuardStatus.IDLE || status == GuardStatus.ARMED) {
                prefs.remove(Keys.ACTIVE_UNPLUG_TS)
            }
        }
    }

    suspend fun saveSavedAlarmVolume(volume: Int?) {
        context.guardDataStore.edit { prefs ->
            if (volume != null && volume >= 0) {
                prefs[Keys.SAVED_ALARM_VOLUME] = volume
            } else {
                prefs.remove(Keys.SAVED_ALARM_VOLUME)
            }
        }
    }

    suspend fun clearActiveGuardState() {
        context.guardDataStore.edit { prefs ->
            prefs.remove(Keys.ACTIVE_GUARD_STATUS)
            prefs.remove(Keys.ACTIVE_UNPLUG_TS)
            prefs.remove(Keys.SAVED_ALARM_VOLUME)
        }
    }

    suspend fun recordLastEvent(event: LastGuardEvent) {
        context.guardDataStore.edit { prefs ->
            prefs[Keys.LAST_EVENT_TS] = event.timestampMs
            prefs[Keys.LAST_EVENT_OUTCOME] = event.outcome.name
            prefs[Keys.LAST_EVENT_DURATION_SEC] = event.durationSec.coerceAtLeast(0)
        }
    }

    suspend fun clearLastEvent() {
        context.guardDataStore.edit { prefs ->
            prefs.remove(Keys.LAST_EVENT_TS)
            prefs.remove(Keys.LAST_EVENT_OUTCOME)
            prefs.remove(Keys.LAST_EVENT_DURATION_SEC)
        }
    }

    companion object {
        const val TONE_BUILTIN_SIREN = "builtin_siren"
        val ALLOWED_GRACE_OPTIONS = listOf(0, 1, 3, 5)
    }
}
