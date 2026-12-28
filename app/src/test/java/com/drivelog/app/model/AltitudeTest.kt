package com.drivelog.app.model

import com.drivelog.app.data.db.TripPoint
import java.util.Random
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up trips with the elevation problems that real ones have shown. One reading a second. */
class AltitudeTest {

    private fun trip(vararg altitudes: Double, speed: Float = 15f): List<TripPoint> =
        altitudes.mapIndexed { second, altitude -> point(second, speed).copy(altitudeMeters = altitude) }

    private fun trip(seconds: Int, altitude: (Int) -> Double) = trip(*DoubleArray(seconds, altitude))

    private fun filter(seconds: IntRange, accuracy: Float?, altitude: (Int) -> Double?): List<Double?> {
        val filter = AltitudeFilter()
        return seconds.map { filter.add(altitude(it), accuracy, it * 1_000L) }
    }

    // Climb

    @Test
    fun aRiseAfterASmallDipCounts() {
        // 7 m down and 14 m up. This used to be a climb of 0.
        val climb = trip(400) { s -> if (s < 100) 200 - s * 0.07 else minOf(193 + (s - 100) * 0.1, 207.0) }.climbMeters()!!
        assertEquals(14.0, climb, 1.5)
    }

    @Test
    fun riseAfterTheAltitudeHasSlidDownAtTheStartCounts() {
        // 60 m too high at first, right after a minute, then a climb of 12 m.
        val climb = trip(600) { s -> 300 + 60 * exp(-s / 15.0) + ((s - 200) * 0.1).coerceIn(0.0, 12.0) }.climbMeters()!!
        assertEquals(12.0, climb, 1.5)
    }

    @Test
    fun hillsAddUp() {
        // Five hills, each 30 m from bottom to top, 4 minutes long.
        val climb = trip(1_200) { s -> 500 - 15 * sin(s * 2 * PI / 240 + PI / 2) }.climbMeters()!!
        assertEquals(150.0, climb, 15.0)
    }

    @Test
    fun aFlatRoadWithNoiseIsNoClimb() {
        val random = Random(3)
        assertEquals(0.0, trip(3_600) { 200 + random.nextGaussian() * 3 }.climbMeters()!!, 0.0)
        // Slow wandering, up to 3 m either way.
        assertEquals(0.0, trip(3_600) { s -> 200 + 3 * sin(s / 60.0) }.climbMeters()!!, 0.0)
    }

    @Test
    fun missingAltitudeAtTheStartIsNotAClimb() {
        // Older versions saved 0 until the first altitude came. The chart then jumped by 700 m.
        val points = trip(120) { s -> if (s < 20) 0.0 else 700.0 }
        assertEquals(0.0, points.climbMeters()!!, 0.0)
        assertTrue(points.trustedAltitudes()!!.all { it == 700.0 })
    }

    @Test
    fun standingStillNeverClimbs() {
        assertEquals(0.0, trip(*DoubleArray(100) { 100.0 + it }, speed = 0f).climbMeters()!!, 0.0)
    }

    @Test
    fun withoutAnyAltitudeThereIsNoAnswer() {
        assertNull(trip(50) { 0.0 }.climbMeters())
        assertNull(emptyList<TripPoint>().climbMeters())
    }

    // The start of a saved trip

    @Test
    fun jumpAtTheStartOfASavedTripIsLeftOut() {
        // Off by 80 m, then right within three seconds.
        val altitudes = trip(780.0, 781.0, 740.0, 712.0, 701.0, 700.0, 700.0, 701.0, 700.0, 700.0).trustedAltitudes()!!
        assertTrue("$altitudes", altitudes.all { it in 699.0..702.0 })
    }

    @Test
    fun aGapInTheAltitudeKeepsTheLastOne() {
        val altitudes = trip(*DoubleArray(10) { 100.0 }, 0.0, 0.0, 103.0).trustedAltitudes()!!
        assertEquals(listOf(100.0, 100.0, 103.0), altitudes.takeLast(3))
    }

    @Test
    fun aVeryShortTripKeepsWhatItHas() {
        assertEquals(listOf(50.0, 50.0, 90.0), trip(0.0, 50.0, 90.0).trustedAltitudes())
    }

    // Live readings

    @Test
    fun liveAltitudeStartsOnceItHasSettled() {
        val altitudes = filter(0..99, accuracy = 5f) { s -> 700 + 90 * exp(-s / 4.0) }
        val first = altitudes.filterNotNull().first()
        assertEquals(700.0, first, 10.0)
        assertTrue("later ones all pass", altitudes.dropWhile { it == null }.none { it == null })
    }

    @Test
    fun inaccurateAltitudesAreIgnored() {
        val filter = AltitudeFilter()
        repeat(30) { assertNull(filter.add(900.0, 45f, it * 1_000L)) }
        val good = (30..40).map { filter.add(700.0, 6f, it * 1_000L) }
        assertEquals(700.0, good.last()!!, 0.0)
        assertNull(filter.add(850.0, 60f, 41_000))
        assertEquals(701.0, filter.add(701.0, 6f, 42_000)!!, 0.0)
    }

    @Test
    fun aPhoneThatIsNeverAccurateIsStillUsedAfterAMinute() {
        val altitudes = filter(0..120, accuracy = 48f) { 300.0 }
        assertTrue(altitudes.take(60).all { it == null })
        assertTrue(altitudes.drop(60).all { it == 300.0 })
    }

    @Test
    fun missingReadingsPassAsMissing() {
        assertTrue(filter(0..200, accuracy = null) { null }.all { it == null })
    }
}
