package com.drivelog.app.model

/** Display units. Everything is stored and computed in meters and meters per second. */
enum class UnitSystem(
    private val metersPerDistanceUnit: Double,
    private val metersPerElevationUnit: Double,
) {
    METRIC(1_000.0, 1.0),
    IMPERIAL(1_609.344, 0.3048);

    /** Meters to kilometers or miles. */
    fun distanceFromMeters(meters: Double): Double = meters / metersPerDistanceUnit

    /** Meters per second to km/h or mph. */
    fun speedFromMps(metersPerSecond: Float): Double =
        metersPerSecond * SECONDS_PER_HOUR / metersPerDistanceUnit

    /** Meters to meters or feet. */
    fun elevationFromMeters(meters: Double): Double = meters / metersPerElevationUnit

    private companion object {
        const val SECONDS_PER_HOUR = 3_600.0
    }
}
