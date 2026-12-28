package com.drivelog.app.ui.record

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.tracking.GpsSignal
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TripTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class RecordViewModel(
    private val tripTracker: TripTracker,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    val trackingState: StateFlow<TrackingState> = tripTracker.state

    /** Collect only while the screen is in use, because that turns the GPS on. */
    val gpsSignal: Flow<GpsSignal?> = tripTracker.gpsSignal

    /** Emits when a trip could not be started or finished. */
    val saveFailures: Flow<Unit> = tripTracker.saveFailures

    val keepScreenOn: StateFlow<Boolean> = settingsRepository.keepScreenOn
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun isGpsEnabled() = tripTracker.isGpsEnabled

    fun start() = tripTracker.start()

    fun pause() = tripTracker.pause()

    fun resume() = tripTracker.resume()

    fun stop() = tripTracker.stop()

    companion object {
        fun factory(
            tripTracker: TripTracker,
            settingsRepository: SettingsRepository,
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { RecordViewModel(tripTracker, settingsRepository) } }
    }
}
