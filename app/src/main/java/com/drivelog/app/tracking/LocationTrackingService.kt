package com.drivelog.app.tracking

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.drivelog.app.AppContainer
import com.drivelog.app.DriveLogApplication
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the app alive and GPS running while a trip is recorded, and shows the notification. The
 * recording itself is up to [TripRecorder]. Control it through [TripTracker].
 */
class LocationTrackingService : Service() {

    private val scope = MainScope()
    private lateinit var container: AppContainer
    private lateinit var recorder: TripRecorder
    private lateinit var notification: TrackingNotification
    private lateinit var content: TrackingNotification.Content

    override fun onCreate() {
        super.onCreate()
        container = (application as DriveLogApplication).container
        recorder = container.tripRecorder
        notification = TrackingNotification(this)
        content = notification.startingContent()
        scope.launch { feedRecorder() }
        scope.launch { updateNotification() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> if (enterForeground()) run(startId) { recorder.start() } else stopSelf(startId)

            // Android killed the app while recording and has now restarted the service.
            null -> if (enterForeground()) run(startId) { recorder.restore() } else stopSelf(startId)

            // Without a recording, this is a trip that was paused when Android killed the app.
            ACTION_RESUME -> if (recorder.state.value != TrackingState.Idle || enterForeground()) {
                run(startId) { recorder.resume() }
            } else {
                stopSelf(startId)
            }

            ACTION_PAUSE -> {
                run(startId) { recorder.pause() }
                // If Android kills the app while paused, it must not start recording by itself.
                return START_NOT_STICKY
            }

            ACTION_STOP -> {
                run(startId) { recorder.stop() }
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        // Something other than the Stop command ended the service, so save the trip.
        if (recorder.state.value != TrackingState.Idle) {
            container.applicationScope.launch { recorder.stop() }
        }
        super.onDestroy()
    }

    /**
     * Returns false if recording is not possible: Android does not allow it now, or the precise
     * location permission is missing.
     */
    private fun enterForeground(): Boolean {
        try {
            ServiceCompat.startForeground(
                this,
                TrackingNotification.ID,
                notification.build(content),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Not allowed to use location", e)
            return false
        } catch (e: IllegalStateException) {
            Log.w(TAG, "Not allowed to start from the background", e)
            return false
        }
        return ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    /** Runs a command, then stops the service if no trip is being recorded and no command follows. */
    private fun run(startId: Int, command: suspend () -> Unit) {
        scope.launch {
            command()
            // Removes the notification too. Leaving the foreground by hand could undo a new start.
            if (recorder.state.value == TrackingState.Idle) stopSelf(startId)
        }
    }

    /** GPS is on only while recording, not while paused. */
    private suspend fun feedRecorder() {
        recorder.state
            .map { it is TrackingState.Active && it.status != TrackingStatus.PAUSED }
            .distinctUntilChanged()
            .collectLatest { isRecording ->
                if (!isRecording) return@collectLatest
                coroutineScope {
                    launch { refreshEverySecond() }
                    container.gpsLocationSource.events().collect { event ->
                        when (event) {
                            is GpsEvent.Fix -> recorder.onFix(event.fix)
                            is GpsEvent.EnabledChanged -> recorder.onGpsEnabledChanged(event.isEnabled)
                        }
                    }
                }
            }
    }

    private suspend fun refreshEverySecond() {
        while (true) {
            val state = recorder.state.value as? TrackingState.Active ?: return
            // Wake up just as the displayed time moves on to the next second.
            delay(1_000 - state.totals.elapsedMillis % 1_000)
            recorder.refresh()
        }
    }

    private suspend fun updateNotification() {
        combine(recorder.state, container.settingsRepository.unitSystem) { state, units ->
            (state as? TrackingState.Active)?.let { notification.contentFor(it, units) }
        }
            .filterNotNull()
            .distinctUntilChanged()
            .collect {
                content = it
                notification.update(it)
            }
    }

    companion object {
        const val ACTION_START = "com.drivelog.app.action.START"
        const val ACTION_PAUSE = "com.drivelog.app.action.PAUSE"
        const val ACTION_RESUME = "com.drivelog.app.action.RESUME"
        const val ACTION_STOP = "com.drivelog.app.action.STOP"

        private const val TAG = "LocationTrackingService"

        fun intent(context: Context, action: String): Intent =
            Intent(context, LocationTrackingService::class.java).setAction(action)
    }
}
