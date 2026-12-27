package com.drivelog.app.model

import kotlin.math.floor

/** Ends of a chart axis with five labels, all at round numbers. */
data class AxisRange(val min: Double, val max: Double) {
    /** Distance between two labels. */
    val step: Double get() = (max - min) / 4
}

/** Distances between two labels to choose from: 1, 2, 5, then 10, 15, 20... 75, 100, 150... */
private val steps = sequenceOf(1.0, 2.0, 5.0) + generateSequence(10.0) { it * 10 }
    .flatMap { power -> sequenceOf(1.0, 1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 7.5).map { it * power } }

/** The smallest range from [low] to [high] with labels at least [minStep] apart. */
fun axisRange(low: Double, high: Double, minStep: Double): AxisRange =
    steps.filter { it >= minStep }
        .map { step ->
            val min = floor(low / step) * step
            AxisRange(min, min + 4 * step)
        }
        .first { it.max >= high }
