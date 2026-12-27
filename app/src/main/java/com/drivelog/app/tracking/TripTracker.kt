package com.drivelog.app.tracking

import android.content.Context
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** The app's remote control for recording. The UI uses only this, never GPS or the service. */
class TripTracker(
    private val context: Context,
    private val recorder: TripRecorder,
    private val gpsLocationSource: GpsLocationSource,
    private val applicationScope: CoroutineScope,
) {

    val state: StateFlow<TrackingState> = recorder.state

    val saveFailures: Flow<Unit> = recorder.saveFailures

    /** False if location is switched off in the system settings. */
    val isGpsEnabled: Boolean get() = gpsLocationSource.isEnabled

    /** Call only while the app is on screen and has the precise location permission. */
    fun start() {
        ContextCompat.startForegroundService(
            context,
            LocationTrackingService.intent(context, LocationTrackingService.ACTION_START),
        )
    }

    fun pause() = send(LocationTrackingService.ACTION_PAUSE)

    fun resume() = send(LocationTrackingService.ACTION_RESUME)

    fun stop() = send(LocationTrackingService.ACTION_STOP)

    /** Saves a trip that was cut off, for example by a reboot. Call when the app comes on screen. */
    fun closeInterruptedTrip() {
        applicationScope.launch {
            // Android may be about to restart the service, which then carries on with the trip.
            delay(RESTART_GRACE_MILLIS)
            recorder.closeInterruptedTrip()
        }
    }

    private fun send(action: String) {
        context.startService(LocationTrackingService.intent(context, action))
    }

    private companion object {
        const val RESTART_GRACE_MILLIS = 5_000L
    }
}
