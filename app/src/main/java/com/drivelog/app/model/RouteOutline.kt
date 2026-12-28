package com.drivelog.app.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max

/**
 * The shape of a route for a small picture without a map. [xs] and [ys] go from 0 to 1, from the top left. The
 * longer side fills the square and the shorter one is centered in it.
 */
class RouteOutline(val xs: FloatArray, val ys: FloatArray)

data class Position(val latitude: Double, val longitude: Double)

/** Null if the car hardly moved, because GPS errors would make up a route then. */
fun List<Position>.toOutline(): RouteOutline? {
    if (size < 2) return null
    val north = maxOf { it.latitude }
    val south = minOf { it.latitude }
    val west = minOf { it.longitude }
    val east = maxOf { it.longitude }
    // Degrees of longitude get narrower toward the poles.
    val narrowing = cos((north + south) / 2 * PI / 180)
    val width = (east - west) * narrowing
    val height = north - south
    val side = max(width, height)
    if (side < MIN_SIDE_DEGREES) return null
    val left = (1 - width / side) / 2
    val top = (1 - height / side) / 2
    return RouteOutline(
        xs = FloatArray(size) { (left + (this[it].longitude - west) * narrowing / side).toFloat() },
        ys = FloatArray(size) { (top + (north - this[it].latitude) / side).toFloat() },
    )
}

/** About 100 meters. */
private const val MIN_SIDE_DEGREES = 0.0009
