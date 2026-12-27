package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint

fun point(second: Int, speedMps: Float) = TripPoint(
    id = second + 1L,
    tripId = 1,
    latitude = 45.0,
    longitude = 7.0 + second * 0.0001,
    timestampMillis = 1_700_000_000_000 + second * 1_000L,
    speedMps = speedMps,
    altitudeMeters = 200.0,
    accuracyMeters = 5f,
    bearingDegrees = 90f,
)
