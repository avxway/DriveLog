package com.drivelog.app.tracking

/** Running totals of a trip. */
data class TripTotals(
    val distanceMeters: Double = 0.0,
    /** Recording time, including stops but not manual pauses. */
    val elapsedMillis: Long = 0,
    /** The part of [elapsedMillis] in which the car was moving. */
    val movingMillis: Long = 0,
    val maxSpeedMps: Float = 0f,
    val elevationGainMeters: Double = 0.0,
) {
    /** Average speed while moving. */
    val averageSpeedMps: Float
        get() = if (movingMillis > 0) (distanceMeters / (movingMillis / 1_000.0)).toFloat() else 0f
}

/**
 * Turns GPS fixes into trip totals. It drops inaccurate fixes and stops counting while the car stands
 * still. Pure Kotlin, so these rules can be tested without a device.
 *
 * Every time is a [LocationFix.elapsedRealtimeMillis] value. The meter starts paused.
 */
class TripMeter(initial: TripTotals = TripTotals()) {

    private var distanceMeters = initial.distanceMeters
    private var movingMillis = initial.movingMillis
    private var maxSpeedMps = initial.maxSpeedMps
    private val elevation = ElevationGain(initial.elevationGainMeters)

    private var elapsedBeforeResume = initial.elapsedMillis

    /** When recording last started or resumed, or null while paused. */
    private var resumedAt: Long? = null

    /** The last fix that passed the filters since recording started or resumed. */
    private var lastFix: LocationFix? = null

    /** The last fix that was too far away to believe, or null if the last one was fine. */
    private var lastJump: LocationFix? = null
    private var jumpsInARow = 0

    /** Speed at the last good fix, 0 while standing still. */
    var lastSpeedMps = 0f
        private set

    /** The last altitude reported, or 0 if there has been none. */
    var lastAltitudeMeters = 0.0
        private set

    val isPaused: Boolean get() = resumedAt == null

    /** Whether the car was moving at the last good fix. False while auto-paused. */
    var isMoving = false
        private set

    /** Starts the meter, or restarts it after [pause]. */
    fun resume(now: Long) {
        if (resumedAt == null) resumedAt = now
    }

    /** Stops counting until [resume]. Whatever the car does in between is left out of the trip. */
    fun pause(now: Long) {
        val since = resumedAt ?: return
        elapsedBeforeResume += now - since
        resumedAt = null
        lastFix = null
        forgetJumps()
        isMoving = false
        elevation.restart()
    }

    /** Adds a fix. Returns true if it belongs on the route, false if it was dropped or adds nothing. */
    fun add(fix: LocationFix): Boolean {
        val since = resumedAt ?: return false
        if (!(fix.accuracyMeters <= MAX_ACCURACY_METERS)) return false
        if ((fix.speedMps ?: 0f) > MAX_SPEED_MPS) return false

        val previous = lastFix
        if (previous == null) {
            // Android may first deliver a cached fix from before recording started or resumed.
            if (fix.elapsedRealtimeMillis < since) return false
            accept(fix, speedMps = fix.speedMps ?: 0f)
            return true
        }

        val millis = fix.elapsedRealtimeMillis - previous.elapsedRealtimeMillis
        if (millis <= 0) return false
        val meters = previous.distanceMetersTo(fix)
        val averageSpeedMps = (meters / (millis / 1_000.0)).toFloat()
        val isJump = averageSpeedMps > MAX_SPEED_MPS &&
            meters > previous.accuracyMeters + fix.accuracyMeters
        // The longer it takes, the more possible the same jump looks. So a fix that fits better with
        // where the last one jumped to is part of that jump.
        val staysAway = lastJump?.let { jump ->
            val sinceJump = fix.elapsedRealtimeMillis - jump.elapsedRealtimeMillis
            sinceJump in 1..MAX_GAP_MILLIS &&
                jump.distanceMetersTo(fix) / (sinceJump / 1_000.0) < averageSpeedMps
        } ?: false
        if (isJump || staysAway) return addJump(fix)
        forgetJumps()

        val wasMoving = isMoving
        accept(fix, speedMps = fix.speedMps ?: averageSpeedMps)

        val counts = if (millis <= MAX_GAP_MILLIS) {
            isMoving
        } else {
            // After a gap, such as a tunnel, the speed right now says nothing about the time in
            // between. Count it if the car clearly got somewhere.
            averageSpeedMps >= MIN_MOVING_SPEED_MPS &&
                meters > previous.accuracyMeters + fix.accuracyMeters
        }
        if (counts) {
            distanceMeters += meters
            movingMillis += millis
        }
        // The first fix after stopping is kept, so the route shows where the car stood.
        return counts || isMoving || wasMoving
    }

    /**
     * Handles a fix that no car could have reached. A single one is a GPS error. If they keep coming,
     * the earlier position was the error, so the trip carries on from the new one. The jump itself is
     * never counted.
     */
    private fun addJump(fix: LocationFix): Boolean {
        lastJump = fix
        jumpsInARow++
        if (jumpsInARow < JUMPS_TO_BELIEVE) return false
        forgetJumps()
        elevation.restart()
        accept(fix, speedMps = fix.speedMps ?: 0f)
        return true
    }

    private fun forgetJumps() {
        lastJump = null
        jumpsInARow = 0
    }

    private fun accept(fix: LocationFix, speedMps: Float) {
        lastFix = fix
        isMoving = speedMps >= MIN_MOVING_SPEED_MPS
        lastSpeedMps = if (isMoving) speedMps else 0f
        fix.altitudeMeters?.let { lastAltitudeMeters = it }
        if (isMoving) {
            maxSpeedMps = maxOf(maxSpeedMps, speedMps)
            fix.altitudeMeters?.let(elevation::add)
        }
    }

    fun totals(now: Long) = TripTotals(
        distanceMeters = distanceMeters,
        elapsedMillis = elapsedBeforeResume + (resumedAt?.let { now - it } ?: 0),
        movingMillis = movingMillis,
        maxSpeedMps = maxSpeedMps,
        elevationGainMeters = elevation.meters,
    )

    /** Current speed, 0 while standing still, or null if there has been no good fix lately. */
    fun currentSpeedMps(now: Long): Float? {
        val fix = lastFix ?: return null
        return lastSpeedMps.takeIf { now - fix.elapsedRealtimeMillis <= SIGNAL_TIMEOUT_MILLIS }
    }

    companion object {
        /** Less accurate fixes are dropped. */
        const val MAX_ACCURACY_METERS = 20f

        /** Anything above this, 360 km/h, is a GPS error. */
        const val MAX_SPEED_MPS = 100f

        /** After this many impossible fixes in a row the new position is believed. */
        const val JUMPS_TO_BELIEVE = 5

        /** Below this, about 1.8 km/h, the car counts as standing still. */
        const val MIN_MOVING_SPEED_MPS = 0.5f

        /** Fixes normally arrive every second. Anything longer than this is a gap. */
        const val MAX_GAP_MILLIS = 10_000L

        /** How long the last speed stays valid without a new fix. */
        const val SIGNAL_TIMEOUT_MILLIS = 5_000L
    }
}

/**
 * Adds up climbs. GPS altitude wanders by several meters even on a flat road, so the readings are
 * smoothed and only changes of at least [MIN_CHANGE_METERS] count.
 */
private class ElevationGain(initialMeters: Double) {

    var meters = initialMeters
        private set

    private var smoothed: Double? = null
    private var reference = 0.0

    fun add(altitudeMeters: Double) {
        val before = smoothed
        if (before == null) {
            smoothed = altitudeMeters
            reference = altitudeMeters
            return
        }
        val current = before + SMOOTHING * (altitudeMeters - before)
        smoothed = current

        val change = current - reference
        if (change >= MIN_CHANGE_METERS) meters += change
        if (change >= MIN_CHANGE_METERS || change <= -MIN_CHANGE_METERS) reference = current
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
