package com.drivelog.app.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import com.drivelog.app.MainActivity
import com.drivelog.app.R
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.formatSpeed
import com.drivelog.app.format.speedLabel
import com.drivelog.app.model.UnitSystem

/** The notification that stays visible while a trip is being recorded. */
class TrackingNotification(private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    /** What the notification shows. Two equal contents look the same, so only one is posted. */
    data class Content(
        val title: String,
        val text: String,
        val isPaused: Boolean,
        /** See [TrackingState.Active.timerBase]. Null while there is no running time to show. */
        val timerBase: Long?,
    )

    fun contentFor(state: TrackingState.Active, units: UnitSystem): Content {
        val distance = units.formatDistance(state.totals.distanceMeters) + " " +
            context.getString(units.distanceLabel)
        val speed = state.currentSpeedMps
        val detail = when {
            // The running timer is gone then, so the time goes here.
            state.status == TrackingStatus.PAUSED -> formatDuration(state.totals.elapsedMillis)
            !state.isGpsEnabled -> context.getString(R.string.gps_off)
            speed == null -> context.getString(R.string.gps_searching)
            else -> units.formatSpeed(speed) + " " + context.getString(units.speedLabel)
        }
        val title = when (state.status) {
            TrackingStatus.RECORDING -> R.string.status_recording
            TrackingStatus.AUTO_PAUSED -> R.string.status_auto_paused
            TrackingStatus.PAUSED -> R.string.status_paused
        }
        return Content(
            title = context.getString(title),
            text = listOfNotNull(distance, detail).joinToString(" · "),
            isPaused = state.status == TrackingStatus.PAUSED,
            timerBase = state.timerBase.takeIf { state.status != TrackingStatus.PAUSED },
        )
    }

    /** Shown for the moment until the recorder is running. */
    fun startingContent() =
        Content(context.getString(R.string.status_recording), text = "", isPaused = false, timerBase = null)

    fun update(content: Content) = manager.notify(ID, build(content))

    fun build(content: Content): Notification {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val pauseOrResume = if (content.isPaused) {
            action(R.string.resume, LocationTrackingService.ACTION_RESUME)
        } else {
            action(R.string.pause, LocationTrackingService.ACTION_PAUSE)
        }
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_record)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setContentIntent(openAppIntent())
            .addAction(pauseOrResume)
            .addAction(action(R.string.stop, LocationTrackingService.ACTION_STOP))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                setShowWhen(content.timerBase != null)
                setUsesChronometer(content.timerBase != null)
                content.timerBase?.let {
                    // The notification wants a wall clock time.
                    setWhen(System.currentTimeMillis() - (SystemClock.elapsedRealtime() - it))
                }
            }
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // Only totals, no location, so it may show on the lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun openAppIntent() = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(@StringRes label: Int, action: String) = NotificationCompat.Action(
        0,
        context.getString(label),
        PendingIntent.getService(
            context,
            0,
            LocationTrackingService.intent(context, action),
            PendingIntent.FLAG_IMMUTABLE,
        ),
    )

    companion object {
        const val ID = 1
        private const val CHANNEL_ID = "recording"
    }
}
