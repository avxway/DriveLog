package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint

/** Evenly spaced values over the length of a trip, starting at 0 seconds. */
data class ChartSeries(val stepSeconds: Int, val values: List<Float>)

/** Round steps, so that the time axis can be labeled with round times. */
private val STEPS_SECONDS = listOf(1, 2, 5, 10, 15, 30, 60, 120, 300, 600, 1_800, 3_600)

/**
 * Reduces the points to about [maxSamples] evenly spaced values at most. Each is the average of the
 * points around it. Where there are none, it lies on the line between its neighbors, or stays the same
 * while the car stands, because then only the first point is stored. Null if there are too few points
 * for a chart.
 */
fun List<TripPoint>.toChartSeries(maxSamples: Int = 240, value: (TripPoint) -> Float): ChartSeries? {
    if (size < 2) return null
    val start = first().timestampMillis
    val length = last().timestampMillis - start
    if (length < 2_000) return null

    val stepSeconds = STEPS_SECONDS.firstOrNull { it * 1_000L * maxSamples >= length }
        ?: STEPS_SECONDS.last()
    val step = stepSeconds * 1_000L
    var next = 0
    val values = (0..(length / step).toInt()).map { sample ->
        val time = start + sample * step
        var sum = 0.0
        var count = 0
        while (next < size && this[next].timestampMillis < time + step / 2) {
            sum += value(this[next])
            count++
            next++
        }
        if (count > 0) {
            (sum / count).toFloat()
        } else {
            val before = this[next - 1]
            val after = if (before.speedMps == 0f) before else this.getOrElse(next) { before }
            val span = after.timestampMillis - before.timestampMillis
            val part = if (span > 0) (time - before.timestampMillis).toFloat() / span else 0f
            value(before) + (value(after) - value(before)) * part
        }
    }
    return ChartSeries(stepSeconds, values)
}
