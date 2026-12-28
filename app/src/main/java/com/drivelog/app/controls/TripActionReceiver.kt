package com.drivelog.app.controls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.tracking.TrackingState
import kotlinx.coroutines.launch

/** Pause and Stop on the widget. Both work without showing anything of the app. */
class TripActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as DriveLogApplication).container
        val tracker = container.tripTracker
        when (intent.action) {
            ACTION_PAUSE -> tracker.pause()

            ACTION_STOP -> if (tracker.state.value != TrackingState.Idle) {
                tracker.stop()
            } else {
                // The widget was still showing a trip that ended with the app, so save that.
                val pendingResult = goAsync()
                container.applicationScope.launch {
                    tracker.finishInterruptedTrip()
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        private const val ACTION_PAUSE = "com.drivelog.app.action.WIDGET_PAUSE"
        private const val ACTION_STOP = "com.drivelog.app.action.WIDGET_STOP"

        fun pause(context: Context) = intent(context, ACTION_PAUSE)

        fun stop(context: Context) = intent(context, ACTION_STOP)

        private fun intent(context: Context, action: String) =
            Intent(context, TripActionReceiver::class.java).setAction(action)
    }
}
