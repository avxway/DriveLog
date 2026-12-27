package com.drivelog.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class UnitSystemTest {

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
