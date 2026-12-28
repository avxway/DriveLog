package com.drivelog.app

import android.app.Application
import com.drivelog.app.controls.TripWidget
import kotlinx.coroutines.launch

class DriveLogApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Also brings a widget up to date that still shows a trip from before the app was closed.
        container.applicationScope.launch { TripWidget.follow(this@DriveLogApplication, container) }
        container.applicationScope.launch { container.updateOldTrips() }
    }
}
