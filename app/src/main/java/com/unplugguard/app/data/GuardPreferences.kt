package com.unplugguard.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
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
    val rearmOnPlugIn: Boolean = false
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
    }

    val settingsFlow: Flow<GuardSettings> = context.guardDataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE]
        val parsedTheme = ThemeMode.entries.firstOrNull { it.name == rawTheme } ?: ThemeMode.SYSTEM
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
            rearmOnPlugIn = prefs[Keys.REARM_ON_PLUG_IN] ?: false
        )
    }

    suspend fun setGraceSec(seconds: Int) {
        val clamped = if (seconds in ALLOWED_GRACE_OPTIONS) seconds else 3
        context.guardDataStore.edit { it[Keys.GRACE_SEC] = clamped }
    }

    suspend fun setStrobe(enabled: Boolean) {
        context.guardDataStore.edit { it[Keys.STROBE] = enabled }
    }

    suspend fun setVibrate(enabled: Boolean) {
        context.guardDataStore.edit { it[Keys.VIBRATE] = enabled }
    }

    suspend fun setAutoArmOnScreenOff(enabled: Boolean) {
        context.guardDataStore.edit { it[Keys.AUTO_ARM_ON_SCREEN_OFF] = enabled }
    }

    suspend fun setDisarmOnReplug(enabled: Boolean) {
        context.guardDataStore.edit { it[Keys.DISARM_ON_REPLUG] = enabled }
    }

    suspend fun setToneUri(uri: String) {
        context.guardDataStore.edit { it[Keys.TONE_URI] = uri }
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
        context.guardDataStore.edit { it[Keys.REARM_ON_PLUG_IN] = enabled }
    }

    companion object {
        const val TONE_BUILTIN_SIREN = "builtin_siren"
        val ALLOWED_GRACE_OPTIONS = listOf(0, 1, 3, 5)
    }
}
