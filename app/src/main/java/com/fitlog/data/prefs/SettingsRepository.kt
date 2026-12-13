package com.fitlog.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fitlog_settings")

/**
 * 应用偏好。
 *
 * [plateKg]：插销式器械"一个配重块"折算多少 kg。商用器械主流是 5kg/片
 * （Tunturi 等厂商标注 weight per plate 5 kg），进口/家用器械常见 10lb≈4.5kg，
 * 所以默认 5kg，并允许在设置里改。
 */
data class AppSettings(
    val themeMode: String = "system",
    val plateKg: Double = 5.0,
    val restSeconds: Int = 90
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_mode")
        val PLATE = doublePreferencesKey("plate_kg")
        val REST = intPreferencesKey("rest_seconds")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themeMode = prefs[Keys.THEME] ?: "system",
            plateKg = prefs[Keys.PLATE] ?: 5.0,
            restSeconds = prefs[Keys.REST] ?: 90
        )
    }

    suspend fun setThemeMode(value: String) {
        context.dataStore.edit { it[Keys.THEME] = value }
    }

    suspend fun setPlateKg(value: Double) {
        context.dataStore.edit { it[Keys.PLATE] = value }
    }

    suspend fun setRestSeconds(value: Int) {
        context.dataStore.edit { it[Keys.REST] = value }
    }
}
