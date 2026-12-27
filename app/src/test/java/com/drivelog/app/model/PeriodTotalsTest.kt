package com.drivelog.app.model

import com.drivelog.app.data.db.Trip
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class PeriodTotalsTest {

    private val zone = ZoneId.of("Europe/Berlin")
    private val today = LocalDate.of(2026, 1, 15) // A Thursday.

    @Test
    fun weeksStartOnTheGivenDay() {
        val trips = listOf(
            trip("2026-01-11T23:59", 1_000.0), // Sunday
            trip("2026-01-12T00:01", 2_000.0), // Monday
            trip("2026-01-15T08:00", 4_000.0),
        )

        val fromMonday = trips.totals(StatsPeriod.WEEK, count = 2, DayOfWeek.MONDAY)
        assertEquals(listOf("2026-01-05", "2026-01-12"), fromMonday.map { it.firstDay.toString() })
        assertEquals(listOf(1_000.0, 6_000.0), fromMonday.map { it.totals.distanceMeters })

        val fromSunday = trips.totals(StatsPeriod.WEEK, count = 2, DayOfWeek.SUNDAY)
        assertEquals(listOf("2026-01-04", "2026-01-11"), fromSunday.map { it.firstDay.toString() })
        assertEquals(listOf(0.0, 7_000.0), fromSunday.map { it.totals.distanceMeters })
    }

    @Test
    fun monthsCrossTheYearAndOlderTripsAreLeftOut() {
        val trips = listOf(
            trip("2025-10-31T12:00", 1_000.0),
            trip("2025-12-31T23:30", 2_000.0),
            trip("2026-01-01T00:30", 4_000.0),
            trip("2026-01-02T10:00", 8_000.0),
        )

        val months = trips.totals(StatsPeriod.MONTH, count = 3, DayOfWeek.MONDAY)

        assertEquals(
            listOf("2025-11-01", "2025-12-01", "2026-01-01"),
            months.map { it.firstDay.toString() },
        )
        assertEquals(listOf(0.0, 2_000.0, 12_000.0), months.map { it.totals.distanceMeters })
        assertEquals(listOf(0, 1, 2), months.map { it.totals.tripCount })
        assertEquals(Totals(15_000.0, 240_000, 4), trips.sumTotals())
    }

    private fun List<Trip>.totals(period: StatsPeriod, count: Int, firstDayOfWeek: DayOfWeek) =
        totalsByPeriod(period, count, today, zone, firstDayOfWeek)

    private fun trip(start: String, distance: Double): Trip {
        val millis = LocalDateTime.parse(start).atZone(zone).toInstant().toEpochMilli()
        return Trip(
            title = "Trip",
            startTimeMillis = millis,
            endTimeMillis = millis + 60_000,
            totalDistanceMeters = distance,
            movingDurationMillis = 60_000,
        )
    }
}
