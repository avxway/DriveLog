package com.drivelog.app.tracking

import kotlin.math.IEEErem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** One GPS reading. Values the receiver did not report are null. */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val speedMps: Float?,
    val altitudeMeters: Double?,
    val bearingDegrees: Float?,
    /** Time since boot, which unlike the wall clock never jumps during a trip. */
    val elapsedRealtimeMillis: Long,
    val verticalAccuracyMeters: Float? = null,
) {

    /**
     * Distance on the WGS84 ellipsoid, treating the area between the two points as flat. Accurate to
     * well under 0.1% at the distances between fixes, including gaps of some tens of kilometers.
     */
    fun distanceMetersTo(other: LocationFix): Double {
        val middleLatitude = (latitude + other.latitude) / 2 * RADIANS_PER_DEGREE
        val w = 1 - ECCENTRICITY_SQUARED * sin(middleLatitude) * sin(middleLatitude)
        val eastWestRadius = EQUATORIAL_RADIUS_METERS / sqrt(w)
        val northSouthRadius = eastWestRadius * (1 - ECCENTRICITY_SQUARED) / w

        // The shorter way around, for trips that cross the 180° meridian.
        val longitudeDegrees = (other.longitude - longitude).IEEErem(360.0)
        val east = longitudeDegrees * RADIANS_PER_DEGREE * eastWestRadius * cos(middleLatitude)
        val north = (other.latitude - latitude) * RADIANS_PER_DEGREE * northSouthRadius
        return hypot(east, north)
    }

    private companion object {
        const val RADIANS_PER_DEGREE = PI / 180
        const val EQUATORIAL_RADIUS_METERS = 6_378_137.0
        const val ECCENTRICITY_SQUARED = 0.00669437999014
    }
}
