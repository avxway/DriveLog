package com.drivelog.app.tracking

import android.os.SystemClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.transformLatest

/** Whether a trip that starts now would be recorded from its first meter. */
enum class GpsSignal {
    /** Location is switched off in the system settings. */
    OFF,
    SEARCHING,

    /** The position is accurate enough to record. */
    READY,
}

/** Turns what the GPS reports into a signal. It is lost again after a few seconds without a good fix. */
@OptIn(ExperimentalCoroutinesApi::class)
fun Flow<GpsEvent>.toSignal(now: () -> Long = SystemClock::elapsedRealtime): Flow<GpsSignal> = this
    .filter { event ->
        event !is GpsEvent.Fix ||
            event.fix.accuracyMeters <= TripMeter.MAX_ACCURACY_METERS &&
            // Android may first deliver an old one.
            now() - event.fix.elapsedRealtimeMillis <= TripMeter.SIGNAL_TIMEOUT_MILLIS
    }
    .transformLatest { event ->
        when (event) {
            is GpsEvent.Fix -> {
                emit(GpsSignal.READY)
                delay(TripMeter.SIGNAL_TIMEOUT_MILLIS)
                emit(GpsSignal.SEARCHING)
            }

            is GpsEvent.EnabledChanged -> emit(if (event.isEnabled) GpsSignal.SEARCHING else GpsSignal.OFF)
        }
    }
    .distinctUntilChanged()
