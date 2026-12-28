package com.drivelog.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {

    @Insert
    suspend fun insert(trip: Trip): Long

    @Query("DELETE FROM trips WHERE id = :tripId")
    suspend fun deleteById(tripId: Long)

    @Query("SELECT * FROM trips WHERE isActive = 0 ORDER BY startTimeMillis DESC")
    fun observeCompleted(): Flow<List<Trip>>

    @Query("SELECT * FROM trips WHERE id = :tripId")
    fun observeById(tripId: Long): Flow<Trip?>

    @Query("SELECT * FROM trips WHERE isActive = 1 ORDER BY startTimeMillis DESC LIMIT 1")
    suspend fun getActive(): Trip?

    @Query("UPDATE trips SET title = :title, tag = :tag, notes = :notes WHERE id = :tripId")
    suspend fun updateDetails(tripId: Long, title: String, tag: String?, notes: String?)

    @Query("SELECT EXISTS(SELECT 1 FROM trips WHERE isActive = 0 AND needsPlaces = 1)")
    fun observeNeedsPlaces(): Flow<Boolean>

    /** The newest first, because that is what the user looks at. */
    @Query("SELECT id FROM trips WHERE isActive = 0 AND needsPlaces = 1 ORDER BY startTimeMillis DESC")
    suspend fun getIdsWithoutPlaces(): List<Long>

    /** Saves what was looked up, unless the user has entered something meanwhile. */
    @Query(
        "UPDATE trips SET startPlace = :start, endPlace = :end, needsPlaces = 0 " +
            "WHERE id = :tripId AND needsPlaces = 1",
    )
    suspend fun fillInPlaces(tripId: Long, start: String?, end: String?)

    /** Saves what the user has entered. It is not looked up again. */
    @Query("UPDATE trips SET startPlace = :start, endPlace = :end, needsPlaces = 0 WHERE id = :tripId")
    suspend fun updatePlaces(tripId: Long, start: String?, end: String?)

    @Query("SELECT id FROM trips WHERE isActive = 0 AND climbVersion < $CURRENT_CLIMB_VERSION")
    suspend fun getIdsWithOldClimb(): List<Long>

    /** Keeps the climb if [meters] is null. */
    @Query(
        "UPDATE trips SET elevationGainMeters = COALESCE(:meters, elevationGainMeters), " +
            "climbVersion = $CURRENT_CLIMB_VERSION WHERE id = :tripId",
    )
    suspend fun updateClimb(tripId: Long, meters: Double?)

    @Query("SELECT * FROM trips WHERE isActive = 0 ORDER BY startTimeMillis")
    suspend fun getCompleted(): List<Trip>

    @Query(
        "SELECT EXISTS (SELECT 1 FROM trips " +
            "WHERE startTimeMillis = :startTimeMillis AND endTimeMillis = :endTimeMillis)",
    )
    suspend fun exists(startTimeMillis: Long, endTimeMillis: Long): Boolean

    @Insert
    suspend fun insertPoints(points: List<TripPoint>)

    @Update(entity = Trip::class)
    suspend fun updateProgress(progress: TripProgress)

    @Insert
    suspend fun insertPoint(point: TripPoint)

    @Transaction
    suspend fun saveProgress(progress: TripProgress, point: TripPoint?) {
        if (point != null) insertPoint(point)
        updateProgress(progress)
    }

    /** Saves the final totals, or deletes the trip if it never got a GPS point. */
    @Transaction
    suspend fun finish(progress: TripProgress) {
        updateProgress(progress)
        deleteIfEmpty(progress.id)
    }

    @Query(
        "DELETE FROM trips WHERE id = :tripId " +
            "AND NOT EXISTS (SELECT 1 FROM trip_points WHERE tripId = :tripId)",
    )
    suspend fun deleteIfEmpty(tripId: Long)

    /** Finishes trips that were cut off, for example by a reboot, at the last moment known. */
    @Transaction
    suspend fun closeActive() {
        deleteEmptyActive()
        finishActive()
    }

    @Query(
        "DELETE FROM trips WHERE isActive = 1 " +
            "AND NOT EXISTS (SELECT 1 FROM trip_points WHERE tripId = trips.id)",
    )
    suspend fun deleteEmptyActive()

    @Query(
        "UPDATE trips SET isActive = 0, endTimeMillis = MAX(" +
            "startTimeMillis + elapsedDurationMillis, " +
            "(SELECT MAX(timestampMillis) FROM trip_points WHERE tripId = trips.id)) " +
            "WHERE isActive = 1",
    )
    suspend fun finishActive()
}
