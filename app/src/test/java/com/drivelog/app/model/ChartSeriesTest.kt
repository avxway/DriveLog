package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartSeriesTest {

    @Test
    fun onePointPerSecondIsKeptAsItIs() {
        val series = (0..10).map { point(it, it.toFloat()) }.toChartSeries { it.speedMps }!!

        assertEquals(1, series.stepSeconds)
        assertEquals((0..10).map { it.toFloat() }, series.values)
    }

    @Test
    fun gapsAreFilledWithAStraightLine() {
        val series = listOf(point(0, 0f), point(1, 10f), point(5, 50f)).toChartSeries { it.speedMps }!!

        assertArrayEquals(
            floatArrayOf(0f, 10f, 20f, 30f, 40f, 50f),
            series.values.toFloatArray(),
            0.001f,
        )
    }

    @Test
    fun stopsStayAtZeroUntilTheCarMovesAgain() {
        val series = listOf(point(0, 10f), point(1, 0f), point(5, 3f)).toChartSeries { it.speedMps }!!

        assertEquals(listOf(10f, 0f, 0f, 0f, 0f, 3f), series.values)
    }

    @Test
    fun longTripsAreAveragedOverRoundSteps() {
        // Three hours that alternate between 10 and 20 m/s every second.
        val points = (0..10_800).map { point(it, if (it % 2 == 0) 10f else 20f) }

        val series = points.toChartSeries { it.speedMps }!!

        assertEquals(60, series.stepSeconds)
        assertEquals(181, series.values.size)
        assertTrue(series.values.all { it in 14.5f..15.5f })
    }

    @Test
    fun veryLongTripsStillGetAChart() {
        val series = listOf(point(0, 1f), point(2_000_000, 1f)).toChartSeries { it.speedMps }!!

        assertEquals(3_600, series.stepSeconds)
        assertTrue(series.values.all { it == 1f })
    }

    @Test
    fun tooFewPointsHaveNoChart() {
        assertNull(emptyList<TripPoint>().toChartSeries { it.speedMps })
        assertNull(listOf(point(0, 1f)).toChartSeries { it.speedMps })
        assertNull(listOf(point(0, 1f), point(1, 1f)).toChartSeries { it.speedMps })
    }
}
