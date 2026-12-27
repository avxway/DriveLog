package com.drivelog.app.model

import com.drivelog.app.data.db.Trip
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class StatsPeriod { WEEK, MONTH }

data class Totals(val distanceMeters: Double, val movingMillis: Long, val tripCount: Int)

data class PeriodTotals(val firstDay: LocalDate, val totals: Totals)

fun List<Trip>.sumTotals() = Totals(
    distanceMeters = sumOf { it.totalDistanceMeters },
    movingMillis = sumOf { it.movingDurationMillis },
    tripCount = size,
)

/**
 * Totals of the last [count] weeks or months, oldest first and ending with the current one. A trip
 * belongs to the period in which it started.
 */
fun List<Trip>.totalsByPeriod(
    period: StatsPeriod,
    count: Int,
    today: LocalDate,
    zone: ZoneId,
    firstDayOfWeek: DayOfWeek,
): List<PeriodTotals> {
    fun firstDayOf(date: LocalDate): LocalDate = when (period) {
        StatsPeriod.WEEK -> date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))
        StatsPeriod.MONTH -> date.withDayOfMonth(1)
    }

    val tripsByPeriod = groupBy {
        firstDayOf(Instant.ofEpochMilli(it.startTimeMillis).atZone(zone).toLocalDate())
    }
    val current = firstDayOf(today)
    return (count - 1 downTo 0).map { ago ->
        val firstDay = when (period) {
            StatsPeriod.WEEK -> current.minusWeeks(ago.toLong())
            StatsPeriod.MONTH -> current.minusMonths(ago.toLong())
        }
        PeriodTotals(firstDay, tripsByPeriod[firstDay].orEmpty().sumTotals())
    }
}
