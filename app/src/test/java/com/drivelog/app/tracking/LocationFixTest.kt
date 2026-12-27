package com.drivelog.app.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class LocationFixTest {

    private fun distance(lat1: Double, lon1: Double, lat2: Double, lon2: Double) =
        fix(latitude = lat1, longitude = lon1).distanceMetersTo(fix(latitude = lat2, longitude = lon2))

    @Test
    fun matchesKnownLengthsOfADegreeOnTheEllipsoid() {
        assertEquals(1_113.195, distance(0.0, 0.0, 0.0, 0.01), 0.01)
        assertEquals(1_105.743, distance(0.0, 0.0, 0.01, 0.0), 0.01)
        assertEquals(558.0, distance(60.0, 10.0, 60.0, 10.01), 0.1)
        assertEquals(1_114.12, distance(60.0, 10.0, 60.01, 10.0), 0.05)
    }

    @Test
    fun takesTheShortWayAcrossThe180thMeridian() {
        assertEquals(2_226.39, distance(0.0, 179.99, 0.0, -179.99), 0.05)
    }

    @Test
    fun samePlaceIsZero() {
        assertEquals(0.0, distance(28.6, 77.2, 28.6, 77.2), 0.0)
    }
}
