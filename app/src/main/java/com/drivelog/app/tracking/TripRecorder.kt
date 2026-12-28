package com.drivelog.app.tracking

import android.database.sqlite.SQLiteException
import android.os.SystemClock
import android.util.Log
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.data.db.TripProgress
import com.drivelog.app.data.trip.TripRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Records one trip at a time: feeds GPS fixes through a [TripMeter], saves the result and publishes
 * it as [state]. [LocationTrackingService] drives it. Calls are handled one after the other.
 */
class TripRecorder(
    private val repository: TripRepository,
    private val wallClock: () -> Long = System::currentTimeMillis,
    private val elapsedRealtime: () -> Long = SystemClock::elapsedRealtime,
) {

    private class Recording(
        val tripId: Long,
        val startTimeMillis: Long,
        /** [startTimeMillis] on the elapsedRealtime clock. */
        val startedAt: Long,
        val meter: TripMeter,
    ) {
        var isGpsEnabled = true

        /** Wall clock time that keeps running evenly if the system clock is changed mid-trip. */
        fun timeAt(elapsedRealtimeMillis: Long) =
            startTimeMillis + (elapsedRealtimeMillis - startedAt)
    }

    private val mutex = Mutex()
    private var recording: Recording? = null

    private val _state = MutableStateFlow<TrackingState>(TrackingState.Idle)
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    private val _saveFailures = Channel<Unit>(Channel.CONFLATED)

    /** Emits when a trip could not be started or finished, most likely because the storage is full. */
    val saveFailures: Flow<Unit> = _saveFailures.receiveAsFlow()

    suspend fun start() = mutex.withLock {
        if (recording != null) return@withLock
        val startTimeMillis = wallClock()
        val startedAt = elapsedRealtime()
        val tripId = withDatabase {
            repository.closeInterruptedTrips()
            repository.startTrip(startTimeMillis)
        }
        if (tripId == null) {
            _saveFailures.trySend(Unit)
            return@withLock
        }
        begin(Recording(tripId, startTimeMillis, startedAt, TripMeter()), resumeAt = startedAt)
    }

    /**
     * Carries on with the trip that was being recorded when Android killed the app, if there is one.
     * The time in between is left out, like a pause.
     */
    suspend fun restore() = mutex.withLock { if (recording == null) restoreOpenTrip() }

    private suspend fun restoreOpenTrip() {
        val trip = repository.getActiveTrip() ?: return
        // If the clock was set back meanwhile, new points must still come after the old ones.
        val time = maxOf(
            wallClock(),
            trip.startTimeMillis + trip.elapsedDurationMillis,
            repository.getLastPointTime(trip.id) ?: 0,
        )
        val now = elapsedRealtime()
        val startedAt = now - (time - trip.startTimeMillis)
        begin(
            Recording(trip.id, trip.startTimeMillis, startedAt, TripMeter(trip.totals())),
            resumeAt = now,
        )
    }

    suspend fun pause() = mutex.withLock { recording?.change { now -> meter.pause(now) } }

    /** Also carries on with a paused trip after Android killed the app, like [restore]. */
    suspend fun resume() = mutex.withLock {
        val current = recording
        if (current == null) restoreOpenTrip() else current.change { now -> meter.resume(now) }
    }

    suspend fun stop() = mutex.withLock {
        val current = recording ?: return@withLock
        val now = elapsedRealtime()
        // If this fails, the trip is finished at its last saved point the next time the app opens.
        val isSaved = withDatabase {
            repository.finishTrip(current.progress(now, endTimeMillis = current.timeAt(now)))
        }
        if (isSaved == null) _saveFailures.trySend(Unit)
        recording = null
        publish()
    }

    suspend fun onFix(fix: LocationFix) = mutex.withLock {
        val current = recording ?: return@withLock
        val isOnRoute = current.meter.add(fix)
        val point = if (isOnRoute) current.pointAt(fix) else null
        save(current, point)
        publish()
    }

    suspend fun onGpsEnabledChanged(isEnabled: Boolean) = mutex.withLock {
        recording?.isGpsEnabled = isEnabled
        publish()
    }

    /** Updates the times in [state], which move on even without new fixes. */
    suspend fun refresh() = mutex.withLock { publish() }

    /** Finishes a trip that was cut off and could not be restored. Does nothing while recording. */
    suspend fun closeInterruptedTrip() = mutex.withLock {
        if (recording == null) withDatabase { repository.closeInterruptedTrips() }
    }

    private fun begin(new: Recording, resumeAt: Long) {
        new.meter.resume(resumeAt)
        recording = new
        publish()
    }

    private suspend fun Recording.change(action: Recording.(now: Long) -> Unit) {
        action(elapsedRealtime())
        save(this, point = null)
        publish()
    }

    private suspend fun save(current: Recording, point: TripPoint?) {
        // If this fails, the totals are saved again with the next fix.
        withDatabase { repository.saveProgress(current.progress(elapsedRealtime()), point) }
    }

    /** Null if the database failed, most likely because the storage is full. */
    private suspend fun <T> withDatabase(block: suspend () -> T): T? = try {
        block()
    } catch (e: SQLiteException) {
        Log.w("TripRecorder", "Could not save", e)
        null
    }

    private fun publish() {
        val current = recording
        _state.value = if (current == null) TrackingState.Idle else current.toState(elapsedRealtime())
    }

    private fun Recording.toState(now: Long): TrackingState.Active {
        val speed = meter.currentSpeedMps(now)
        val totals = meter.totals(now)
        return TrackingState.Active(
            tripId = tripId,
            status = when {
                meter.isPaused -> TrackingStatus.PAUSED
                speed != null && meter.isAutoPaused(now) -> TrackingStatus.AUTO_PAUSED
                else -> TrackingStatus.RECORDING
            },
            totals = totals,
            timerBase = now - totals.elapsedMillis,
            currentSpeedMps = speed,
            isGpsEnabled = isGpsEnabled,
        )
    }

    private fun Recording.progress(now: Long, endTimeMillis: Long? = null): TripProgress {
        val totals = meter.totals(now)
        return TripProgress(
            id = tripId,
            endTimeMillis = endTimeMillis,
            totalDistanceMeters = totals.distanceMeters,
            elapsedDurationMillis = totals.elapsedMillis,
            movingDurationMillis = totals.movingMillis,
            avgSpeedMps = totals.averageSpeedMps,
            maxSpeedMps = totals.maxSpeedMps,
            elevationGainMeters = totals.elevationGainMeters,
            isActive = endTimeMillis == null,
        )
    }

    private fun Recording.pointAt(fix: LocationFix) = TripPoint(
        tripId = tripId,
        latitude = fix.latitude,
        longitude = fix.longitude,
        timestampMillis = timeAt(fix.elapsedRealtimeMillis),
        speedMps = meter.lastSpeedMps,
        altitudeMeters = meter.lastAltitudeMeters,
        accuracyMeters = fix.accuracyMeters,
        bearingDegrees = fix.bearingDegrees ?: 0f,
    )

    private fun Trip.totals() = TripTotals(
        distanceMeters = totalDistanceMeters,
        elapsedMillis = elapsedDurationMillis,
        movingMillis = movingDurationMillis,
        maxSpeedMps = maxSpeedMps,
        elevationGainMeters = elevationGainMeters,
    )
}
