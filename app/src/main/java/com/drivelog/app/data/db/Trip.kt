package com.drivelog.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "trips")
data class Trip(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val tag: String? = null,
    val notes: String? = null,
    val startTimeMillis: Long,
    /** Null while the trip is being recorded. */
    val endTimeMillis: Long? = null,
    val totalDistanceMeters: Double = 0.0,
    val elapsedDurationMillis: Long = 0,
    val movingDurationMillis: Long = 0,
    val avgSpeedMps: Float = 0f,
    val maxSpeedMps: Float = 0f,
    val elevationGainMeters: Double = 0.0,
    val isActive: Boolean = false,
    /** Which way of adding up climbs [elevationGainMeters] comes from. See [CURRENT_CLIMB_VERSION]. */
    @ColumnInfo(defaultValue = "0") val climbVersion: Int = 0,
)

/** Finished trips with an older version get their climb calculated again. Raise it when the rules change. */
const val CURRENT_CLIMB_VERSION = 1
