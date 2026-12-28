package com.drivelog.app.model

import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitSystemTest {

    @Test
    fun speedBandLimitsAreRoundInKilometersAndMatchInMiles() {
        val limits = listOf(SpeedBand.MEDIUM_FROM_MPS, SpeedBand.FAST_ABOVE_MPS)
        assertEquals(listOf(20, 50), limits.map { UnitSystem.METRIC.speedFromMps(it).roundToInt() })
        assertEquals(listOf(12, 31), limits.map { UnitSystem.IMPERIAL.speedFromMps(it).roundToInt() })
    }

    @Test
    fun metricConvertsToKilometersAndKmh() {
        assertEquals(12.5, UnitSystem.METRIC.distanceFromMeters(12_500.0), 1e-9)
        assertEquals(90.0, UnitSystem.METRIC.speedFromMps(25f), 1e-9)
    }

    @Test
    fun imperialConvertsToMilesAndMph() {
        assertEquals(10.0, UnitSystem.IMPERIAL.distanceFromMeters(16_093.44), 1e-9)
        assertEquals(60.0, UnitSystem.IMPERIAL.speedFromMps(26.8224f), 1e-4)
    }
}
