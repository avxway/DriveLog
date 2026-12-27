package com.drivelog.app.data.trip

import androidx.annotation.StringRes
import com.drivelog.app.R
import java.time.Instant
import java.time.ZoneId

/** Default title for a trip, such as "Morning Drive", from the local time it started. */
@StringRes
fun defaultTripTitle(startTimeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Int =
    when (Instant.ofEpochMilli(startTimeMillis).atZone(zone).hour) {
        in 5..11 -> R.string.trip_title_morning
        in 12..16 -> R.string.trip_title_afternoon
        in 17..20 -> R.string.trip_title_evening
        else -> R.string.trip_title_night
    }
