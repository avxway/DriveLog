package com.drivelog.app.tracking

/** What the recorder is doing right now. */
sealed interface TrackingState {

    data object Idle : TrackingState

    data class Active(
        val tripId: Long,
        val status: TrackingStatus,
        val totals: TripTotals,
        /**
         * When the trip would have started had it never been paused, on the elapsedRealtime clock. It stays the
         * same until the next pause, so a timer that counts from here needs no updates.
         */
        val timerBase: Long,
        /** Null while there is no usable GPS signal. */
        val currentSpeedMps: Float?,
        /** False if location is switched off in the system settings. */
        val isGpsEnabled: Boolean,
    ) : TrackingState
}

enum class TrackingStatus {
    RECORDING,

    /** The car is standing still. Recording carries on by itself when it moves. */
    AUTO_PAUSED,

    /** Paused by the user. */
    PAUSED,
}
