package com.drivelog.app.controls

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatSpeed
import com.drivelog.app.format.speedLabel
import com.drivelog.app.format.statusLabel
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/** Everything the widget shows. */
data class WidgetState(val theme: AppTheme, val trip: WidgetTrip?) {

    /** True if the two differ only in [WidgetTrip.numbers], which can change without drawing the widget again. */
    fun looksLike(other: WidgetState) = copy(trip = trip?.copy(numbers = null)) ==
        other.copy(trip = other.trip?.copy(numbers = null))
}

data class WidgetTrip(
    @param:StringRes val status: Int,
    val numbers: WidgetNumbers?,
    val isPaused: Boolean,
    /** See [TrackingState.Active.timerBase]. */
    val timerBase: Long,
    /** The time shown while paused, or null while the timer runs by itself. */
    val pausedAtMillis: Long?,
)

data class WidgetNumbers(
    /** Null while paused, without GPS, and while nobody can see it. */
    val speed: String?,
    @param:StringRes val speedUnit: Int,
    val distance: String,
    @param:StringRes val distanceUnit: Int,
)

fun widgetStates(
    tracking: Flow<TrackingState>,
    settings: SettingsRepository,
    isScreenOn: Flow<Boolean>,
): Flow<WidgetState> =
    combine(tracking, settings.theme, settings.unitSystem, isScreenOn) { state, theme, units, isVisible ->
        WidgetState(theme, (state as? TrackingState.Active)?.toWidgetTrip(units, isVisible))
    }.distinctUntilChanged()

/** Without the speed if the widget is not [isVisible], so that it does not change every second for nobody. */
fun TrackingState.Active.toWidgetTrip(units: UnitSystem, isVisible: Boolean): WidgetTrip {
    val isPaused = status == TrackingStatus.PAUSED
    return WidgetTrip(
        status = statusLabel,
        numbers = WidgetNumbers(
            speed = currentSpeedMps?.takeIf { isVisible && !isPaused }?.let(units::formatSpeed),
            speedUnit = units.speedLabel,
            distance = units.formatDistance(totals.distanceMeters),
            distanceUnit = units.distanceLabel,
        ),
        isPaused = isPaused,
        // Moves on with every second of a pause, when it is not needed.
        timerBase = if (isPaused) 0 else timerBase,
        pausedAtMillis = totals.elapsedMillis.takeIf { isPaused },
    )
}

fun screenIsOn(context: Context): Flow<Boolean> = callbackFlow {
    val powerManager = context.getSystemService(PowerManager::class.java)
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            trySend(intent.action == Intent.ACTION_SCREEN_ON)
        }
    }
    val filter = IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) }
    ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    trySend(powerManager.isInteractive)
    awaitClose { context.unregisterReceiver(receiver) }
}.conflate().distinctUntilChanged()
