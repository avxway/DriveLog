package com.drivelog.app.data.db

/**
 * The columns of [Trip] that change while recording. Saving only these leaves a title, tag or note
 * that the user edits during the trip alone.
 */
data class TripProgress(
    val id: Long,
    val endTimeMillis: Long?,
    val totalDistanceMeters: Double,
    val elapsedDurationMillis: Long,
    val movingDurationMillis: Long,
    val avgSpeedMps: Float,
    val maxSpeedMps: Float,
    val elevationGainMeters: Double,
    val isActive: Boolean,
)
