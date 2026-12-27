package com.drivelog.app.tracking

/** Meters per degree of latitude near the equator, close enough to lay out test routes. */
const val METERS_PER_DEGREE = 110_574.3

fun fix(
    seconds: Number = 0,
    meters: Double = 0.0,
    speed: Float? = 10f,
    accuracy: Float = 5f,
    altitude: Double? = null,
    latitude: Double = meters / METERS_PER_DEGREE,
    longitude: Double = 0.0,
) = LocationFix(
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracy,
    speedMps = speed,
    altitudeMeters = altitude,
    bearingDegrees = null,
    elapsedRealtimeMillis = (seconds.toDouble() * 1_000).toLong(),
)
