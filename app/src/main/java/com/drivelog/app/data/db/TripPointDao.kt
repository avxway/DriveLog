package com.drivelog.app.data.db

import androidx.room.Dao
import androidx.room.Query

@Dao
interface TripPointDao {

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis, id")
    suspend fun getForTrip(tripId: Long): List<TripPoint>

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis, id LIMIT 1")
    suspend fun getFirst(tripId: Long): TripPoint?

    @Query("SELECT * FROM trip_points WHERE tripId = :tripId ORDER BY timestampMillis DESC, id DESC LIMIT 1")
    suspend fun getLast(tripId: Long): TripPoint?

    @Query("SELECT MAX(timestampMillis) FROM trip_points WHERE tripId = :tripId")
    suspend fun getLastTimestamp(tripId: Long): Long?
}
