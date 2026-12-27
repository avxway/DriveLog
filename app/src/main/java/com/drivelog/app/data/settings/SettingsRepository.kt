package com.drivelog.app.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.UnitSystem
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Replaces a damaged settings file with defaults. Without this, every later save would fail. */
val resetSettingsIfCorrupt = ReplaceFileCorruptionHandler { emptyPreferences() }

class SettingsRepository(private val dataStore: DataStore<Preferences>) {

    // Settings that cannot be read fall back to defaults instead of crashing the app.
    private val preferences: Flow<Preferences> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    val theme: Flow<AppTheme> = preferences
        .map { preferences ->
            AppTheme.entries.find { it.name == preferences[THEME] } ?: AppTheme.GLASS
        }
        .distinctUntilChanged()

    suspend fun setTheme(theme: AppTheme) = save { it[THEME] = theme.name }

    val unitSystem: Flow<UnitSystem> = preferences
        .map { preferences ->
            UnitSystem.entries.find { it.name == preferences[UNIT_SYSTEM] } ?: UnitSystem.METRIC
        }
        .distinctUntilChanged()

    suspend fun setUnitSystem(unitSystem: UnitSystem) = save { it[UNIT_SYSTEM] = unitSystem.name }

    /** Whether the screen stays on while the recording screen is open during a trip. */
    val keepScreenOn: Flow<Boolean> = preferences.map { it[KEEP_SCREEN_ON] ?: true }.distinctUntilChanged()

    suspend fun setKeepScreenOn(keepScreenOn: Boolean) = save { it[KEEP_SCREEN_ON] = keepScreenOn }

    /** Saves a change. If that fails, for example on full storage, the old settings stay. */
    private suspend fun save(change: (MutablePreferences) -> Unit) {
        try {
            dataStore.edit { change(it) }
        } catch (e: IOException) {
            Log.w("SettingsRepository", "Could not save the settings", e)
        }
    }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val UNIT_SYSTEM = stringPreferencesKey("unit_system")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
    }
}
