package com.drivelog.app.data.settings

import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.AutoBackup
import com.drivelog.app.model.BackupInterval
import com.drivelog.app.model.BackupResult
import com.drivelog.app.model.Car
import com.drivelog.app.model.FuelRates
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

    /** Null until both have been entered. */
    val fuelRates: Flow<FuelRates?> = preferences
        .map { FuelRates.of(it[FUEL_KM_PER_LITER], it[FUEL_PRICE_PER_LITER]) }
        .distinctUntilChanged()

    suspend fun setFuelRates(rates: FuelRates?) = save {
        it.set(FUEL_KM_PER_LITER, rates?.kmPerLiter)
        it.set(FUEL_PRICE_PER_LITER, rates?.pricePerLiter)
    }

    /** Whether to look up where trips start and end. */
    val showPlaces: Flow<Boolean> = preferences.map { it[SHOW_PLACES] ?: true }.distinctUntilChanged()

    suspend fun setShowPlaces(showPlaces: Boolean) = save { it[SHOW_PLACES] = showPlaces }

    /** The car that starts and stops trips, or null if that is off. */
    val car: Flow<Car?> = preferences
        .map { preferences -> preferences[CAR_ADDRESS]?.let { Car(it, preferences[CAR_NAME] ?: it) } }
        .distinctUntilChanged()

    suspend fun setCar(car: Car?) = save {
        it.set(CAR_ADDRESS, car?.address)
        it.set(CAR_NAME, car?.name)
    }

    /** Null if it is off. Change it through [com.drivelog.app.data.transfer.AutoBackups]. */
    val autoBackup: Flow<AutoBackup?> = preferences
        .map { preferences ->
            val interval = BackupInterval.entries.find { it.name == preferences[BACKUP_INTERVAL] }
            val folder = preferences[BACKUP_FOLDER]
            if (interval != null && folder != null) AutoBackup(interval, folder) else null
        }
        .distinctUntilChanged()

    suspend fun setAutoBackup(backup: AutoBackup?) = save {
        // What became of backups in another folder says nothing about this one.
        if (backup?.folder != it[BACKUP_FOLDER]) {
            it.remove(BACKUP_TIME)
            it.remove(BACKUP_WORKED)
        }
        it.set(BACKUP_INTERVAL, backup?.interval?.name)
        it.set(BACKUP_FOLDER, backup?.folder)
    }

    /** How the last automatic backup went. Null before the first one. */
    val lastBackup: Flow<BackupResult?> = preferences
        .map { preferences ->
            preferences[BACKUP_TIME]?.let { BackupResult(it, preferences[BACKUP_WORKED] ?: false) }
        }
        .distinctUntilChanged()

    suspend fun setLastBackup(result: BackupResult) = save {
        it[BACKUP_TIME] = result.timeMillis
        it[BACKUP_WORKED] = result.worked
    }

    private fun <T : Any> MutablePreferences.set(key: Preferences.Key<T>, value: T?) {
        if (value == null) remove(key) else this[key] = value
    }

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
        val FUEL_KM_PER_LITER = doublePreferencesKey("fuel_km_per_liter")
        val FUEL_PRICE_PER_LITER = doublePreferencesKey("fuel_price_per_liter")
        val SHOW_PLACES = booleanPreferencesKey("show_places")
        val CAR_ADDRESS = stringPreferencesKey("car_address")
        val CAR_NAME = stringPreferencesKey("car_name")
        val BACKUP_INTERVAL = stringPreferencesKey("backup_interval")
        val BACKUP_FOLDER = stringPreferencesKey("backup_folder")
        val BACKUP_TIME = longPreferencesKey("backup_time")
        val BACKUP_WORKED = booleanPreferencesKey("backup_worked")
    }
}
