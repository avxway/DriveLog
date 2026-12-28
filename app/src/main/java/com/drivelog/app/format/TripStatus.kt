package com.drivelog.app.format

import androidx.annotation.StringRes
import com.drivelog.app.R
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus

/** What a trip is doing in a few words, the same wherever it is shown. A missing GPS signal goes first. */
@get:StringRes
val TrackingState.Active.statusLabel: Int
    get() = when {
        status == TrackingStatus.PAUSED -> R.string.status_paused
        !isGpsEnabled -> R.string.gps_off
        currentSpeedMps == null -> R.string.gps_searching
        status == TrackingStatus.AUTO_PAUSED -> R.string.status_auto_paused
        else -> R.string.status_recording
    }
