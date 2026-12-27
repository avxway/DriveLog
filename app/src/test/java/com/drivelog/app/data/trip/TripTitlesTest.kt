package com.drivelog.app.data.trip

import com.drivelog.app.R
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TripTitlesTest {

    private fun titleAt(hour: Int, minute: Int): Int {
        val start = LocalDateTime.of(2026, 1, 15, hour, minute).toInstant(ZoneOffset.UTC)
        return defaultTripTitle(start.toEpochMilli(), ZoneOffset.UTC)
    }

    @Test
    fun titleChangesAtEachPartOfDayBoundary() {
        assertEquals(R.string.trip_title_night, titleAt(4, 59))
        assertEquals(R.string.trip_title_morning, titleAt(5, 0))
        assertEquals(R.string.trip_title_morning, titleAt(11, 59))
        assertEquals(R.string.trip_title_afternoon, titleAt(12, 0))
        assertEquals(R.string.trip_title_afternoon, titleAt(16, 59))
        assertEquals(R.string.trip_title_evening, titleAt(17, 0))
        assertEquals(R.string.trip_title_evening, titleAt(20, 59))
        assertEquals(R.string.trip_title_night, titleAt(21, 0))
        assertEquals(R.string.trip_title_night, titleAt(0, 0))
    }

    @Test
    fun titleUsesTheLocalTimeOfTheZone() {
        val start = LocalDateTime.of(2026, 1, 15, 2, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals(R.string.trip_title_morning, defaultTripTitle(start, ZoneId.of("Asia/Kolkata")))
    }
}
