package com.drivelog.app.data.db

import androidx.room.Dao
import androidx.room.Query
import com.drivelog.app.model.Position

@Dao
interface TripPointDao {

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis, id")
    suspend fun getForTrip(tripId: Long): List<TripPoint>

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis, id LIMIT 1")
    suspend fun getFirst(tripId: Long): TripPoint?

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis DESC, id DESC LIMIT 1")
    suspend fun getLast(tripId: Long): TripPoint?

    @Query("SELECT COUNT(*) FROM trip_points WHERE tripId = :tripId")
    suspend fun count(tripId: Long): Int

    /** Every [step]th position. The ids of a trip follow each other, so this skips the rest without reading it. */
    @Query(
        "SELECT latitude, longitude FROM trip_points WHERE tripId = :tripId AND id % :step = 0 " +
            "ORDER BY timestampMillis, id",
    )
    suspend fun getPositions(tripId: Long, step: Int): List<Position>

    @Query("SELECT MAX(timestampMillis) FROM trip_points WHERE tripId = :tripId")
    suspend fun getLastTimestamp(tripId: Long): Long?
}
