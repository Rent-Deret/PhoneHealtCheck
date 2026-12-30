package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.TempUnit
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.phoneCareDataStore by preferencesDataStore(name = "phonecare_prefs")

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val samplingIntervalSec: Int = 2,
    val thermalWarningThresholdC: Float = 42f,
    val notificationsEnabled: Boolean = false,
)

class PreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val SAMPLING_INTERVAL = intPreferencesKey("sampling_interval_sec")
        val THERMAL_THRESHOLD = floatPreferencesKey("thermal_warning_c")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    }

    val preferencesFlow: Flow<AppPreferences> = context.phoneCareDataStore.data.map { prefs ->
        val theme = runCatching {
            ThemeMode.valueOf(prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)

        val unit = runCatching {
            TempUnit.valueOf(prefs[Keys.TEMP_UNIT] ?: TempUnit.CELSIUS.name)
        }.getOrDefault(TempUnit.CELSIUS)

        AppPreferences(
            themeMode = theme,
            tempUnit = unit,
            samplingIntervalSec = (prefs[Keys.SAMPLING_INTERVAL] ?: 2).coerceIn(1, 10),
            thermalWarningThresholdC = (prefs[Keys.THERMAL_THRESHOLD] ?: 42f).coerceIn(36f, 50f),
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: false,
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.phoneCareDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setTempUnit(unit: TempUnit) {
        context.phoneCareDataStore.edit { it[Keys.TEMP_UNIT] = unit.name }
    }

    suspend fun setSamplingIntervalSec(seconds: Int) {
        context.phoneCareDataStore.edit { it[Keys.SAMPLING_INTERVAL] = seconds.coerceIn(1, 10) }
    }

    suspend fun setThermalWarningThresholdC(tempC: Float) {
        context.phoneCareDataStore.edit { it[Keys.THERMAL_THRESHOLD] = tempC.coerceIn(36f, 50f) }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.phoneCareDataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }
}
