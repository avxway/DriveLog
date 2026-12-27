package com.drivelog.app.format

import android.text.format.DateUtils
import androidx.annotation.StringRes
import com.drivelog.app.R
import com.drivelog.app.model.UnitSystem
import java.util.Locale

@get:StringRes
val UnitSystem.distanceLabel: Int
    get() = when (this) {
        UnitSystem.METRIC -> R.string.unit_kilometers
        UnitSystem.IMPERIAL -> R.string.unit_miles
    }

@get:StringRes
val UnitSystem.speedLabel: Int
    get() = when (this) {
        UnitSystem.METRIC -> R.string.unit_kmh
        UnitSystem.IMPERIAL -> R.string.unit_mph
    }

@get:StringRes
val UnitSystem.elevationLabel: Int
    get() = when (this) {
        UnitSystem.METRIC -> R.string.unit_meters
        UnitSystem.IMPERIAL -> R.string.unit_feet
    }

/** Distance in kilometers or miles with one decimal, without the unit. */
fun UnitSystem.formatDistance(meters: Double): String =
    String.format(Locale.getDefault(), "%.1f", distanceFromMeters(meters))

/** Speed in whole km/h or mph, without the unit. */
fun UnitSystem.formatSpeed(metersPerSecond: Float): String =
    String.format(Locale.getDefault(), "%.0f", speedFromMps(metersPerSecond))

/** Elevation in whole meters or feet, without the unit. */
fun UnitSystem.formatElevation(meters: Double): String =
    String.format(Locale.getDefault(), "%.0f", elevationFromMeters(meters))

/** For example 4:05 or 1:04:05. */
fun formatDuration(millis: Long): String = DateUtils.formatElapsedTime(millis / 1_000)
