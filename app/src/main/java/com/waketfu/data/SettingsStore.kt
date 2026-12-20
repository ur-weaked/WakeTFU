package com.waketfu.data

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

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "waketfu_settings")

class SettingsStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val FOCUS_LOCK = booleanPreferencesKey("focus_lock_enabled")
        val MATH_COUNT = intPreferencesKey("math_count")
        val MATH_ADD = booleanPreferencesKey("math_add")
        val MATH_SUB = booleanPreferencesKey("math_sub")
        val MATH_MUL = booleanPreferencesKey("math_mul")
        val MATH_DIV = booleanPreferencesKey("math_div")
        val MATH_RESET = booleanPreferencesKey("math_reset_on_mistake")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.SYSTEM

        val add = prefs[Keys.MATH_ADD] ?: true
        val sub = prefs[Keys.MATH_SUB] ?: true
        val mul = prefs[Keys.MATH_MUL] ?: true
        val div = prefs[Keys.MATH_DIV] ?: false
        val hasAnyOp = add || sub || mul || div

        AppSettings(
            themeMode = theme,
            use24HourFormat = prefs[Keys.USE_24_HOUR] ?: false,
            focusLockEnabled = prefs[Keys.FOCUS_LOCK] ?: true,
            mathSettings = GlobalMathSettings(
                problemCount = (prefs[Keys.MATH_COUNT] ?: 3).coerceIn(1, 20),
                add = if (hasAnyOp) add else true,
                subtract = sub,
                multiply = mul,
                divide = div,
                resetOnMistake = prefs[Keys.MATH_RESET] ?: false
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUse24HourFormat(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_24_HOUR] = enabled }
    }

    suspend fun setFocusLockEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FOCUS_LOCK] = enabled }
    }

    suspend fun updateMathSettings(settings: GlobalMathSettings) {
        val safeAdd = if (settings.add || settings.subtract || settings.multiply || settings.divide) {
            settings.add
        } else {
            true
        }
        context.dataStore.edit {
            it[Keys.MATH_COUNT] = settings.problemCount.coerceIn(1, 20)
            it[Keys.MATH_ADD] = safeAdd
            it[Keys.MATH_SUB] = settings.subtract
            it[Keys.MATH_MUL] = settings.multiply
            it[Keys.MATH_DIV] = settings.divide
            it[Keys.MATH_RESET] = settings.resetOnMistake
        }
    }
}
