package com.drivelog.app.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RouteOutlineTest {

    @Test
    fun northIsUpAndTheShorterSideIsCentered() {
        val outline = listOf(Position(0.0, 10.0), Position(0.0, 10.2), Position(0.1, 10.2)).toOutline()!!
        assertArrayEquals(floatArrayOf(0f, 1f, 1f), outline.xs, 0.001f)
        assertArrayEquals(floatArrayOf(0.75f, 0.75f, 0.25f), outline.ys, 0.001f)
    }

    @Test
    fun keepsItsShapeFarFromTheEquator() {
        // At 60 degrees north, a degree of longitude is half as long.
        val outline = listOf(Position(59.95, 10.0), Position(60.05, 10.2)).toOutline()!!
        assertEquals(1f, outline.xs[1] - outline.xs[0], 0.01f)
        assertEquals(1f, outline.ys[0] - outline.ys[1], 0.01f)
    }

    @Test
    fun thereIsNoneWithoutARealRoute() {
        assertNull(emptyList<Position>().toOutline())
        assertNull(listOf(Position(1.0, 1.0)).toOutline())
        assertNull(List(50) { Position(1.0 + it % 3 * 0.0001, 1.0) }.toOutline())
    }
}
