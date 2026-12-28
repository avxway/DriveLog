package com.drivelog.app

import android.content.Context
import android.database.sqlite.SQLiteException
import android.util.Log
import androidx.datastore.preferences.preferencesDataStore
import com.drivelog.app.car.CarControl
import com.drivelog.app.car.CarTrips
import com.drivelog.app.controls.screenIsOn
import com.drivelog.app.controls.widgetStates
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.places.PlaceNames
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.data.settings.resetSettingsIfCorrupt
import com.drivelog.app.data.transfer.AutoBackups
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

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
            fuelRates = { settingsRepository.fuelRates.first() },
            defaultTitle = { startTimeMillis ->
                appContext.getString(defaultTripTitle(startTimeMillis))
            },
        )
    }

    /** What completes trips in the background. Tried again at the next start if it fails. */
    fun startUpkeep() {
        fun launch(work: suspend () -> Unit) = applicationScope.launch {
            try {
                work()
            } catch (e: SQLiteException) {
                Log.w("AppContainer", "Could not update trips", e)
            }
        }
        launch { tripRepository.updateOldClimbs() }
        launch { placeNames.follow() }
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

    val placeNames by lazy { PlaceNames(appContext, tripRepository, settingsRepository) }

    val autoBackups by lazy { AutoBackups(appContext, settingsRepository, fileTransfer) }

    val tripRecorder by lazy { TripRecorder(tripRepository) }

    val tripTracker by lazy {
        TripTracker(appContext, tripRecorder, gpsLocationSource, applicationScope)
    }

    val carControl by lazy { CarControl(appContext, tripTracker, settingsRepository) }

    val carTrips by lazy { CarTrips(settingsRepository.car, tripTracker.state, carControl, applicationScope) }

    val widgetStates by lazy { widgetStates(tripTracker.state, settingsRepository, screenIsOn(appContext)) }
}
