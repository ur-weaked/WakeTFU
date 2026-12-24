package com.waketfu.data

import android.content.Context
import android.os.UserManager
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.waketfu.widget.ClockWidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.io.File

class SettingsStore(context: Context) {
    private val appContext = context.applicationContext
    private val dataStore: DataStore<Preferences> = getOrCreateDataStore(appContext)

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val FOCUS_LOCK = booleanPreferencesKey("focus_lock_enabled")
        val GREETING_SEEN = booleanPreferencesKey("greeting_seen")
        val MATH_COUNT = intPreferencesKey("math_count")
        val MATH_ADD = booleanPreferencesKey("math_add")
        val MATH_SUB = booleanPreferencesKey("math_sub")
        val MATH_MUL = booleanPreferencesKey("math_mul")
        val MATH_DIV = booleanPreferencesKey("math_div")
        val MATH_RESET = booleanPreferencesKey("math_reset_on_mistake")
    }

    val settings: Flow<AppSettings> = dataStore.data.map { prefs ->
        val theme = prefs[Keys.THEME_MODE]
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.SYSTEM

        val add = prefs[Keys.MATH_ADD] ?: true
        val sub = prefs[Keys.MATH_SUB] ?: true
        val mul = prefs[Keys.MATH_MUL] ?: true
        val div = prefs[Keys.MATH_DIV] ?: true
        val hasAnyOp = add || sub || mul || div

        val use24 = prefs[Keys.USE_24_HOUR] ?: false
        cacheUse24HourFormat(appContext, use24)

        AppSettings(
            themeMode = theme,
            use24HourFormat = use24,
            focusLockEnabled = prefs[Keys.FOCUS_LOCK] ?: true,
            greetingSeen = prefs[Keys.GREETING_SEEN] ?: false,
            mathSettings = GlobalMathSettings(
                problemCount = (prefs[Keys.MATH_COUNT] ?: 4).coerceIn(1, 20),
                add = if (hasAnyOp) add else true,
                subtract = sub,
                multiply = mul,
                divide = div,
                resetOnMistake = prefs[Keys.MATH_RESET] ?: false
            )
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setUse24HourFormat(enabled: Boolean) {
        cacheUse24HourFormat(appContext, enabled)
        dataStore.edit { it[Keys.USE_24_HOUR] = enabled }
        ClockWidgetProvider.refresh(appContext)
    }

    suspend fun setFocusLockEnabled(enabled: Boolean) {
        dataStore.edit { it[Keys.FOCUS_LOCK] = enabled }
    }

    suspend fun setGreetingSeen(seen: Boolean) {
        dataStore.edit { it[Keys.GREETING_SEEN] = seen }
    }

    suspend fun updateMathSettings(settings: GlobalMathSettings) {
        val safeAdd = if (settings.add || settings.subtract || settings.multiply || settings.divide) {
            settings.add
        } else {
            true
        }
        dataStore.edit {
            it[Keys.MATH_COUNT] = settings.problemCount.coerceIn(1, 20)
            it[Keys.MATH_ADD] = safeAdd
            it[Keys.MATH_SUB] = settings.subtract
            it[Keys.MATH_MUL] = settings.multiply
            it[Keys.MATH_DIV] = settings.divide
            it[Keys.MATH_RESET] = settings.resetOnMistake
        }
    }

    companion object {
        private const val PREFS_NAME = "waketfu_settings"
        private const val RELATIVE_PATH = "datastore/$PREFS_NAME.preferences_pb"
        private const val MIRROR_PREFS_NAME = "waketfu_time_format_mirror"
        private const val MIRROR_KEY_USE_24_HOUR = "use_24_hour"

        @Volatile
        private var cachedUse24Hour: Boolean? = null

        @Volatile
        private var INSTANCE: DataStore<Preferences>? = null

        fun cacheUse24HourFormat(context: Context, enabled: Boolean) {
            cachedUse24Hour = enabled
            runCatching {
                val deContext = context.applicationContext.createDeviceProtectedStorageContext()
                deContext.getSharedPreferences(MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(MIRROR_KEY_USE_24_HOUR, enabled)
                    .apply()
            }
        }

        fun readUse24HourFormat(context: Context): Boolean {
            cachedUse24Hour?.let { return it }
            return runCatching {
                val deContext = context.applicationContext.createDeviceProtectedStorageContext()
                deContext.getSharedPreferences(MIRROR_PREFS_NAME, Context.MODE_PRIVATE)
                    .getBoolean(MIRROR_KEY_USE_24_HOUR, false)
            }.getOrDefault(false).also { cachedUse24Hour = it }
        }

        private fun getOrCreateDataStore(appContext: Context): DataStore<Preferences> =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val deContext = appContext.createDeviceProtectedStorageContext()
                    PreferenceDataStoreFactory.create(
                        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                        produceFile = {
                            migrateToDeviceProtectedStorageIfPossible(appContext, deContext)
                            File(deContext.filesDir, RELATIVE_PATH)
                        }
                    ).also { INSTANCE = it }
                }
            }

        private fun migrateToDeviceProtectedStorageIfPossible(
            ceContext: Context,
            deContext: Context
        ) {
            runCatching {
                val userManager = ceContext.getSystemService(Context.USER_SERVICE) as? UserManager
                if (userManager?.isUserUnlocked != true) return
                val ceFile = File(ceContext.filesDir, RELATIVE_PATH)
                val deFile = File(deContext.filesDir, RELATIVE_PATH)
                if (ceFile.exists() && !deFile.exists()) {
                    deFile.parentFile?.mkdirs()
                    ceFile.copyTo(target = deFile, overwrite = true)
                    ceFile.delete()
                }
            }
        }
    }
}
