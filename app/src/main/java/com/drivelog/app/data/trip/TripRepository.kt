package com.drivelog.app.data.trip

import com.drivelog.app.data.db.CURRENT_CLIMB_VERSION
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripDao
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.data.db.TripPointDao
import com.drivelog.app.data.db.TripProgress
import com.drivelog.app.model.FuelRates
import com.drivelog.app.model.Position
import com.drivelog.app.model.RouteOutline
import com.drivelog.app.model.climbMeters
import com.drivelog.app.model.toOutline
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged

/** The only route to trip data for the rest of the app. */
class TripRepository(
    private val tripDao: TripDao,
    private val tripPointDao: TripPointDao,
    private val fuelRates: suspend () -> FuelRates? = { null },
    private val defaultTitle: (startTimeMillis: Long) -> String,
) {

    /** Finished trips, newest first. */
    val completedTrips: Flow<List<Trip>> = tripDao.observeCompleted().distinctUntilChanged()

    fun observeTrip(tripId: Long): Flow<Trip?> = tripDao.observeById(tripId)

    /** The trip being recorded, including one left open because the app was killed. */
    suspend fun getActiveTrip(): Trip? = tripDao.getActive()

    suspend fun getLastPointTime(tripId: Long): Long? = tripPointDao.getLastTimestamp(tripId)

    /** Creates an active trip with a default title and returns its id. */
    suspend fun startTrip(startTimeMillis: Long): Long {
        val fuel = fuelRates()
        return tripDao.insert(
            Trip(
                title = defaultTitle(startTimeMillis),
                startTimeMillis = startTimeMillis,
                isActive = true,
                climbVersion = CURRENT_CLIMB_VERSION,
                fuelKmPerLiter = fuel?.kmPerLiter,
                fuelPricePerLiter = fuel?.pricePerLiter,
            ),
        )
    }

    /**
     * Calculates the climb of older trips again, because it was often too low or 0 before. Nothing else in them
     * changes. Trips that are up to date cost nothing.
     */
    suspend fun updateOldClimbs() {
        for (tripId in tripDao.getIdsWithOldClimb()) {
            tripDao.updateClimb(tripId, tripPointDao.getForTrip(tripId).climbMeters())
        }
    }

    /** Saves the totals so far, together with the new point if there is one. */
    suspend fun saveProgress(progress: TripProgress, point: TripPoint?) =
        tripDao.saveProgress(progress, point)

    /** Saves the final totals. A trip without a single GPS point is deleted instead. */
    suspend fun finishTrip(progress: TripProgress) = tripDao.finish(progress)

    /** Finishes any trip left open because the app was killed. Never call this while recording. */
    suspend fun closeInterruptedTrips() = tripDao.closeActive()

    suspend fun updateDetails(tripId: Long, title: String, tag: String?, notes: String?) =
        tripDao.updateDetails(tripId, title, tag, notes)

    /** Saves names that the user has entered. */
    suspend fun updatePlaces(tripId: Long, start: String?, end: String?) =
        tripDao.updatePlaces(tripId, start, end)

    /** Whether the places of any finished trip still have to be looked up. */
    val needsPlaces: Flow<Boolean> = tripDao.observeNeedsPlaces().distinctUntilChanged()

    /**
     * Asks [placeOf] for the names of all places that are still missing. If it throws, the names found so far are
     * kept and the rest stay missing.
     */
    suspend fun fillInPlaces(placeOf: suspend (TripPoint) -> String?) {
        for (tripId in tripDao.getIdsWithoutPlaces()) {
            val start = tripPointDao.getFirst(tripId)?.let { placeOf(it) }
            val end = tripPointDao.getLast(tripId)?.let { placeOf(it) }
            tripDao.fillInPlaces(tripId, start, end)
        }
    }

    /** The rough shape of the route of a finished trip, from about a hundred of its points. */
    suspend fun getOutline(tripId: Long): RouteOutline? {
        val first = tripPointDao.getFirst(tripId) ?: return null
        val last = tripPointDao.getLast(tripId) ?: return null
        val step = (tripPointDao.count(tripId) / 100).coerceAtLeast(1)
        val between = tripPointDao.getPositions(tripId, step)
        return buildList {
            add(Position(first.latitude, first.longitude))
            addAll(between)
            add(Position(last.latitude, last.longitude))
        }.toOutline()
    }

    /** Points of a trip in the order they were recorded. */
    suspend fun getPoints(tripId: Long): List<TripPoint> = tripPointDao.getForTrip(tripId)

    /** Deletes a trip and, by cascade, all of its points. */
    suspend fun deleteTrip(tripId: Long) = tripDao.deleteById(tripId)
}
