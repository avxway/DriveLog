package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteSegmentTest {

    @Test
    fun routeIsSplitWhereTheSpeedBandChangesWithoutGaps() {
        val points = listOf(5f, 5f, 20f, 20f, 30f, 30f, 5f).mapIndexed { i, speed -> point(i, speed) }

        val segments = points.toRouteSegments()

        assertEquals(
            listOf(SpeedBand.SLOW, SpeedBand.MEDIUM, SpeedBand.FAST, SpeedBand.MEDIUM),
            segments.map { it.band },
        )
        segments.zipWithNext { a, b -> assertEquals(a.points.last(), b.points.first()) }
        assertEquals(points, segments.first().points + segments.drop(1).flatMap { it.points.drop(1) })
    }

    @Test
    fun fewerThanTwoPointsHaveNoRoute() {
        assertTrue(emptyList<TripPoint>().toRouteSegments().isEmpty())
        assertTrue(listOf(point(0, 10f)).toRouteSegments().isEmpty())
    }

    @Test
    fun bandLimits() {
        assertEquals(SpeedBand.SLOW, SpeedBand.of(49 / 3.6f))
        assertEquals(SpeedBand.MEDIUM, SpeedBand.of(50 / 3.6f))
        assertEquals(SpeedBand.MEDIUM, SpeedBand.of(89 / 3.6f))
        assertEquals(SpeedBand.FAST, SpeedBand.of(90 / 3.6f))
    }
}
