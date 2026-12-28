package com.drivelog.app.controls

import androidx.annotation.StringRes
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.statusLabel
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** Everything the widget shows. It is drawn again only when this changes, not every second. */
data class WidgetState(val theme: AppTheme, val trip: WidgetTrip?)

data class WidgetTrip(
    @param:StringRes val status: Int,
    val distance: String,
    @param:StringRes val distanceUnit: Int,
    val isPaused: Boolean,
    /** See [TrackingState.Active.timerBase]. */
    val timerBase: Long,
    /** The time shown while paused, or null while the timer runs by itself. */
    val pausedAtMillis: Long?,
)

fun widgetStates(tracking: Flow<TrackingState>, settings: SettingsRepository): Flow<WidgetState> =
    combine(tracking, settings.theme, settings.unitSystem) { state, theme, units ->
        WidgetState(theme, (state as? TrackingState.Active)?.toWidgetTrip(units))
    }.distinctUntilChanged()

fun TrackingState.Active.toWidgetTrip(units: UnitSystem): WidgetTrip {
    val isPaused = status == TrackingStatus.PAUSED
    return WidgetTrip(
        status = statusLabel,
        distance = units.formatDistance(totals.distanceMeters),
        distanceUnit = units.distanceLabel,
        isPaused = isPaused,
        // Moves on with every second of a pause, when it is not needed.
        timerBase = if (isPaused) 0 else timerBase,
        pausedAtMillis = totals.elapsedMillis.takeIf { isPaused },
    )
}
