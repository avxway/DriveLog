package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint

/** Colors of the route on the map. The limits are 20 and 50 km/h, about 12 and 31 mph. */
enum class SpeedBand {
    SLOW,
    MEDIUM,
    FAST;

    companion object {
        const val MEDIUM_FROM_MPS = 20 / 3.6f
        const val FAST_ABOVE_MPS = 50 / 3.6f

        fun of(speedMps: Float): SpeedBand = when {
            speedMps > FAST_ABOVE_MPS -> FAST
            speedMps >= MEDIUM_FROM_MPS -> MEDIUM
            else -> SLOW
        }
    }
}

/** A stretch of the route driven within one speed band. */
data class RouteSegment(val band: SpeedBand, val points: List<TripPoint>)

/** Splits a route where the speed band changes. Neighboring segments share a point, so no gaps show. */
fun List<TripPoint>.toRouteSegments(): List<RouteSegment> {
    val segments = mutableListOf<RouteSegment>()
    var current = mutableListOf<TripPoint>()
    var currentBand: SpeedBand? = null
    zipWithNext { from, to ->
        val band = SpeedBand.of((from.speedMps + to.speedMps) / 2)
        if (band != currentBand) {
            currentBand?.let { segments += RouteSegment(it, current) }
            current = mutableListOf(from)
            currentBand = band
        }
        current += to
    }
    currentBand?.let { segments += RouteSegment(it, current) }
    return segments
}
