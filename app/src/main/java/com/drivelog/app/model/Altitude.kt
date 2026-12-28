package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint
import kotlin.math.abs

/**
 * What a point has if the GPS reported no altitude yet. The column cannot be empty, and a real reading is
 * never exactly 0.
 */
const val UNKNOWN_ALTITUDE = 0.0

/** This many readings close together mean that the altitude has settled. */
private const val SETTLED_READINGS = 5
private const val SETTLED_RANGE_METERS = 10.0

/** After this long, a phone whose altitude never gets better is taken at its word. */
private const val MAX_SETTLING_MILLIS = 60_000L

/**
 * Leaves out altitudes that cannot be trusted. A GPS receiver knows its position well before its height, so the
 * first readings of a trip can be off by a hundred meters and then slide to the right value.
 */
class AltitudeFilter {

    private val recent = ArrayDeque<Double>()
    private var isSettled = false
    private var acceptsAnyAccuracy = false

    /** When the last reading was accepted, or the first one arrived. */
    private var waitingSince: Long? = null

    /** Returns the altitude if it can be trusted, or null. [accuracyMeters] is null if the phone does not tell. */
    fun add(altitudeMeters: Double?, accuracyMeters: Float?, timeMillis: Long): Double? {
        if (altitudeMeters == null) return null
        val since = waitingSince ?: timeMillis.also { waitingSince = it }
        if (timeMillis - since >= MAX_SETTLING_MILLIS) {
            isSettled = true
            acceptsAnyAccuracy = true
        }
        if (!acceptsAnyAccuracy && accuracyMeters != null && !(accuracyMeters <= MAX_ACCURACY_METERS)) return null
        if (!isSettled) {
            recent.addLast(altitudeMeters)
            if (recent.size > SETTLED_READINGS) recent.removeFirst()
            isSettled = recent.isSettled()
        }
        if (!isSettled) return null
        waitingSince = timeMillis
        return altitudeMeters
    }

    /** Waits until the altitude has settled again, because the GPS was off for a while. */
    fun restart() {
        recent.clear()
        isSettled = false
        waitingSince = null
    }

    private companion object {
        const val MAX_ACCURACY_METERS = 20f
    }
}

private fun List<Double>.isSettled() = size == SETTLED_READINGS && max() - min() <= SETTLED_RANGE_METERS

/**
 * Adds up climbs, each from its lowest to its highest point. GPS altitude wanders by several meters even on a
 * flat road, so the readings are smoothed, and a climb counts from [MIN_CHANGE_METERS] on. It ends where the
 * road has gone down by as much.
 */
class ElevationGain(initialMeters: Double = 0.0) {

    var meters = initialMeters
        private set

    private var smoothed: Double? = null
    private var isClimbing = false

    /** The highest point of the climb, or the lowest one since the last climb. */
    private var extreme = 0.0

    fun add(altitudeMeters: Double) {
        val before = smoothed
        if (before == null) {
            smoothed = altitudeMeters
            extreme = altitudeMeters
            isClimbing = false
            return
        }
        val current = before + SMOOTHING * (altitudeMeters - before)
        smoothed = current
        if (isClimbing) {
            if (current > extreme) {
                meters += current - extreme
                extreme = current
            } else if (extreme - current >= MIN_CHANGE_METERS) {
                isClimbing = false
                extreme = current
            }
        } else if (current < extreme) {
            extreme = current
        } else if (current - extreme >= MIN_CHANGE_METERS) {
            meters += current - extreme
            isClimbing = true
            extreme = current
        }
    }

    /** Forgets the last altitude, so the next one is not compared with it. */
    fun restart() {
        smoothed = null
    }

    private companion object {
        const val SMOOTHING = 0.1
        const val MIN_CHANGE_METERS = 8.0
    }
}

/**
 * The altitude of each point, without the errors at the start that older versions of the app have saved. Points
 * without one get the altitude of the last point that has one, or of the next at the start. Null if none has.
 */
fun List<TripPoint>.trustedAltitudes(): List<Double>? {
    val known = indices.filter { this[it].altitudeMeters != UNKNOWN_ALTITUDE }
    if (known.isEmpty()) return null
    val start = this[known.first()].timestampMillis
    val first = known.indices.firstNotNullOfOrNull { i ->
        val window = known.subList(i, minOf(i + SETTLED_READINGS, known.size))
        when {
            this[known[i]].timestampMillis - start >= MAX_SETTLING_MILLIS -> known[i]
            // The first of them may still be on their way.
            window.map { this[it].altitudeMeters }.isSettled() ->
                window.first { abs(this[it].altitudeMeters - this[window.last()].altitudeMeters) <= 3 }
            else -> null
        }
    } ?: known.first() // Too short to tell, so take what is there.
    var last = this[first].altitudeMeters
    return mapIndexed { i, point ->
        if (i > first && point.altitudeMeters != UNKNOWN_ALTITUDE) last = point.altitudeMeters
        last
    }
}

/** The climb of a whole trip from its saved points, or null if they have no altitude. */
fun List<TripPoint>.climbMeters(): Double? {
    val altitudes = trustedAltitudes() ?: return null
    val gain = ElevationGain()
    forEachIndexed { i, point -> if (point.speedMps > 0f) gain.add(altitudes[i]) }
    return gain.meters
}
