package com.drivelog.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AxisRangeTest {

    @Test
    fun labelsAreRoundAndCoverAllValues() {
        assertEquals(AxisRange(0.0, 120.0), axisRange(0.0, 114.0, minStep = 5.0))
        assertEquals(AxisRange(520.0, 600.0), axisRange(521.3, 582.0, minStep = 5.0))
        assertEquals(AxisRange(-20.0, 20.0), axisRange(-12.0, 14.0, minStep = 5.0))
        assertEquals(AxisRange(0.0, 300.0), axisRange(0.0, 201.5, minStep = 1.0))
        assertEquals(AxisRange(0.0, 4.0), axisRange(0.0, 0.0, minStep = 1.0))
        assertEquals(AxisRange(0.0, 20_000.0), axisRange(0.0, 16_500.0, minStep = 1.0))
    }
}
