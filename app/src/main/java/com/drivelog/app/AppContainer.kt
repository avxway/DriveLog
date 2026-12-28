package com.drivelog.app

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.datastore.preferences.preferencesDataStore
import com.drivelog.app.controls.widgetStates
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.data.settings.resetSettingsIfCorrupt
import com.drivelog.app.data.transfer.BackupRepository
import com.drivelog.app.data.transfer.FileTransfer
import com.drivelog.app.data.trip.TripRepository
import com.drivelog.app.data.trip.defaultTripTitle
import com.drivelog.app.tracking.GpsLocationSource
import com.drivelog.app.tracking.TripRecorder
import com.drivelog.app.tracking.TripTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

private val Context.settingsDataStore by preferencesDataStore(
    name = "settings",
    corruptionHandler = resetSettingsIfCorrupt,
)

/** App-wide singletons, created on first use. */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    /** For work that must finish even if the screen or service that started it goes away. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database by lazy { AppDatabase.create(appContext) }

    val tripRepository by lazy {
        TripRepository(
            tripDao = database.tripDao(),
            tripPointDao = database.tripPointDao(),
            defaultTitle = { startTimeMillis ->
                appContext.getString(defaultTripTitle(startTimeMillis))
            },
        )
    }

    /** Brings trips from older versions of the app up to date. Tried again at the next start if it fails. */
    suspend fun updateOldTrips() {
        try {
            tripRepository.updateOldClimbs()
        } catch (e: SQLiteException) {
            Log.w("AppContainer", "Could not update old trips", e)
        }
    }

    val settingsRepository by lazy { SettingsRepository(appContext.settingsDataStore) }

    val gpsLocationSource by lazy { GpsLocationSource(appContext) }

    val fileTransfer by lazy {
        FileTransfer(
            appContext.contentResolver,
            tripRepository,
            BackupRepository(database),
            applicationScope,
        )
    }

    val tripRecorder by lazy { TripRecorder(tripRepository) }

    val tripTracker by lazy {
        TripTracker(appContext, tripRecorder, gpsLocationSource, applicationScope)
    }

    val widgetStates by lazy { widgetStates(tripTracker.state, settingsRepository) }
}
