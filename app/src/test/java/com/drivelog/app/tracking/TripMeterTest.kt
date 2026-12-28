package com.drivelog.app.tracking

import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.model.climbMeters
import com.drivelog.app.model.point
import java.util.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripMeterTest {

    private val meter = TripMeter().apply { resume(0) }

    private fun totalsAt(seconds: Int) = meter.totals(seconds * 1_000L)

    @Test
    fun steadyDriveAddsUpDistanceTimeAndSpeed() {
        for (s in 0..60) assertTrue(meter.add(fix(s, meters = s * 20.0, speed = if (s == 30) 25f else 20f)))

        val totals = totalsAt(60)
        assertEquals(1_200.0, totals.distanceMeters, 0.5)
        assertEquals(60_000, totals.movingMillis)
        assertEquals(60_000, totals.elapsedMillis)
        assertEquals(25f, totals.maxSpeedMps)
        assertEquals(20f, totals.averageSpeedMps, 0.01f)
    }

    @Test
    fun showsAsAutoPausedOnlyAfterStandingForThreeSeconds() {
        fun shown(seconds: Int) = meter.isAutoPaused(seconds * 1_000L)
        assertFalse("no position yet", shown(5))
        meter.add(fix(5, meters = 0.0, speed = 10f))
        assertFalse(shown(5))
        for (s in 6..9) meter.add(fix(s, meters = 10.0, speed = 0f))
        assertFalse(meter.isMoving)
        assertFalse(shown(8))
        assertTrue(shown(9))

        // Creeping forward for a moment starts the wait again.
        meter.add(fix(10, meters = 11.0, speed = 1f))
        assertFalse(shown(20))
        meter.add(fix(11, meters = 11.0, speed = 0f))
        assertFalse(shown(13))
        assertTrue(shown(14))

        meter.pause(15_000)
        assertFalse("paused by hand", shown(30))
    }

    @Test
    fun fixesWorseThanTwentyMetersAreDropped() {
        assertTrue(meter.add(fix(0, meters = 0.0)))
        assertFalse(meter.add(fix(1, meters = 500.0, speed = 90f, accuracy = 20.1f)))
        assertFalse(meter.add(fix(2, meters = 500.0, speed = 90f, accuracy = Float.NaN)))
        assertTrue(meter.add(fix(3, meters = 30.0, accuracy = 20f)))

        assertEquals(30.0, totalsAt(3).distanceMeters, 0.05)
        assertEquals(10f, totalsAt(3).maxSpeedMps)
    }

    @Test
    fun driftAtARedLightCountsForNothing() {
        meter.add(fix(0, meters = 0.0))
        meter.add(fix(1, meters = 10.0))
        val random = Random(1)
        val kept = (2..121).count { s ->
            meter.add(fix(s, meters = 10 + random.nextGaussian() * 3, speed = random.nextFloat() * 0.49f))
        }

        val totals = totalsAt(121)
        assertEquals(10.0, totals.distanceMeters, 0.05)
        assertEquals(1_000, totals.movingMillis)
        assertEquals(121_000, totals.elapsedMillis)
        assertFalse(meter.isMoving)
        assertEquals(0f, meter.currentSpeedMps(121_000))
        assertEquals("only the first standing fix belongs on the route", 1, kept)
    }

    @Test
    fun drivingOnAfterARedLightLeavesTheDriftOut() {
        meter.add(fix(0, meters = 0.0, speed = 0f))
        meter.add(fix(1, meters = 8.0, speed = 0.2f))
        meter.add(fix(2, meters = 9.0, speed = 1f))

        assertEquals(1.0, totalsAt(2).distanceMeters, 0.01)
        assertTrue(meter.isMoving)
    }

    @Test
    fun halfAMeterPerSecondCountsAsMoving() {
        meter.add(fix(0, meters = 0.0))
        meter.add(fix(1, meters = 0.5, speed = 0.5f))
        assertEquals(0.5, totalsAt(1).distanceMeters, 0.01)
    }

    @Test
    fun tunnelCountsEvenIfTheCarStandsStillAtTheExit() {
        meter.add(fix(0, meters = 0.0, speed = 20f))
        assertTrue(meter.add(fix(60, meters = 1_200.0, speed = 0f)))

        assertEquals(1_200.0, totalsAt(60).distanceMeters, 0.5)
        assertEquals(60_000, totalsAt(60).movingMillis)
    }

    @Test
    fun longGapInAParkingGarageDoesNotCount() {
        meter.add(fix(0, meters = 0.0, speed = 3f))
        meter.add(fix(3_600, meters = 60.0, speed = 3f))
        assertEquals(0.0, totalsAt(3_600).distanceMeters, 0.0)
        assertEquals(0, totalsAt(3_600).movingMillis)

        // A shorter gap, but no farther than the two accuracies can explain.
        meter.add(fix(3_612, meters = 69.0, speed = 3f))
        assertEquals(0.0, totalsAt(3_612).distanceMeters, 0.0)
    }

    @Test
    fun manualPauseLeavesOutTimeAndDistance() {
        meter.add(fix(0, meters = 0.0))
        meter.add(fix(10, meters = 100.0))
        meter.pause(10_000)
        assertFalse(meter.add(fix(15, meters = 5_000.0)))
        assertNull(meter.currentSpeedMps(11_000))
        assertEquals(10_000, totalsAt(500).elapsedMillis)

        meter.resume(600_000)
        assertFalse("a cached fix from before resuming", meter.add(fix(599, meters = 100.0)))
        meter.add(fix(601, meters = 9_000.0))
        meter.add(fix(602, meters = 9_010.0))

        val totals = totalsAt(610)
        assertEquals(110.0, totals.distanceMeters, 0.1)
        assertEquals(20_000, totals.elapsedMillis)
        assertEquals(11_000, totals.movingMillis)
    }

    @Test
    fun repeatedAndOutOfOrderFixesAreIgnored() {
        meter.add(fix(5, meters = 0.0))
        assertFalse(meter.add(fix(5, meters = 50.0)))
        assertFalse(meter.add(fix(4, meters = 50.0)))
        assertEquals(0.0, totalsAt(5).distanceMeters, 0.0)
    }

    @Test
    fun missingSpeedIsWorkedOutFromThePositions() {
        meter.add(fix(0, meters = 0.0, speed = null))
        meter.add(fix(1, meters = 15.0, speed = null))
        assertEquals(15f, meter.currentSpeedMps(1_000)!!, 0.05f)
        assertEquals(15.0, totalsAt(1).distanceMeters, 0.05)
    }

    @Test
    fun speedExpiresWhenTheSignalIsLost() {
        meter.add(fix(0, speed = 20f))
        assertEquals(20f, meter.currentSpeedMps(5_000))
        assertNull(meter.currentSpeedMps(5_001))
    }

    @Test
    fun elevationGainCountsClimbsButNotDescents() {
        for (s in 0..100) meter.add(fix(s, s * 20.0, 20f, altitude = 100.0 + s))
        for (s in 101..200) meter.add(fix(s, s * 20.0, 20f, altitude = 300.0 - s))
        // Smoothing trims the peak a little.
        assertEquals(90.0, totalsAt(200).elevationGainMeters, 10.0)
    }

    @Test
    fun noisyAltitudeOnAFlatRoadAddsNextToNothing() {
        val random = Random(7)
        for (s in 0..3_600) {
            meter.add(fix(s, s * 20.0, 20f, altitude = 100 + random.nextGaussian() * 3))
        }
        assertEquals(0.0, totalsAt(3_600).elevationGainMeters, 10.0)
    }

    @Test
    fun missingAltitudeDoesNotLookLikeAClimb() {
        meter.add(fix(0, 0.0, altitude = null))
        for (s in 1..60) meter.add(fix(s, s * 10.0, altitude = if (s % 5 == 0) null else 800.0))
        assertEquals(0.0, totalsAt(60).elevationGainMeters, 0.0)
        assertEquals(800.0, meter.lastAltitudeMeters, 0.0)
    }

    @Test
    fun altitudeThatIsStillSettlingAtTheStartIsNeitherSavedNorClimbed() {
        for (s in 0..200) {
            // Starts 80 m too low and slides up to the right value.
            val altitude = 700 - 80 * kotlin.math.exp(-s / 3.0)
            meter.add(fix(s, s * 15.0, 15f, altitude = altitude))
            val saved = meter.lastAltitudeMeters
            assertTrue("$saved after $s s", saved == 0.0 || saved > 680)
        }
        assertEquals(700.0, meter.lastAltitudeMeters, 0.1)
        assertEquals(0.0, totalsAt(200).elevationGainMeters, 10.0)
    }

    @Test
    fun liveClimbIsTheSameAsTheOneFromTheSavedPoints() {
        val saved = mutableListOf<TripPoint>()
        for (s in 0..900) {
            val altitude = 400 + 25 * kotlin.math.sin(s / 60.0) - 0.02 * s
            val speed = if (s % 200 < 20) 0f else 15f
            if (meter.add(fix(s, s * 15.0, speed, altitude = altitude))) {
                saved += point(s, meter.lastSpeedMps).copy(altitudeMeters = meter.lastAltitudeMeters)
            }
        }
        val live = totalsAt(900).elevationGainMeters
        assertTrue("$live", live > 60)
        assertEquals(live, saved.climbMeters()!!, 1.0)
    }

    @Test
    fun impossibleJumpsAreDropped() {
        meter.add(fix(0, meters = 0.0))
        for (s in 1..60) {
            val isGlitch = s % 10 in 5..7
            val added = meter.add(fix(s, meters = if (isGlitch) 9_000_000.0 else s * 10.0))
            assertEquals(!isGlitch, added)
        }
        assertFalse(meter.add(fix(61, meters = 610.0, speed = 500f)))

        val totals = totalsAt(61)
        assertEquals(600.0, totals.distanceMeters, 0.5)
        assertEquals(60_000, totals.movingMillis)
        assertEquals(10f, totals.maxSpeedMps)
    }

    @Test
    fun wrongFirstPositionIsLeftBehindWithoutCountingTheJump() {
        meter.add(fix(0, meters = 5_000_000.0))
        for (s in 1..60) meter.add(fix(s, meters = s * 10.0))

        // The new position is believed at its fifth fix.
        assertEquals(550.0, totalsAt(60).distanceMeters, 0.5)
        assertEquals(55_000, totalsAt(60).movingMillis)
    }

    @Test
    fun shortJumpsAreNotCountedEither() {
        for (error in listOf(150.0, 300.0, 400.0, 550.0, 2_000.0)) {
            val meter = TripMeter().apply { resume(0) }
            meter.add(fix(0, meters = -error))
            for (s in 1..60) meter.add(fix(s, meters = s * 15.0, speed = 15f))

            val meters = meter.totals(60_000).distanceMeters
            assertTrue("$meters m with an error of $error m", meters in 800.0..900.0)
        }
    }

    @Test
    fun glitchOfAFewSecondsIsCountedNeitherWay() {
        meter.add(fix(0, meters = 0.0))
        for (s in 1..60) {
            val glitch = if (s in 20..23) 300.0 else 0.0
            meter.add(fix(s, meters = s * 15.0 - glitch, speed = 15f))
        }

        assertEquals(900.0, totalsAt(60).distanceMeters, 0.5)
    }

    @Test
    fun oneGlitchAheadLosesNothing() {
        for (glitch in listOf(110.0, 143.0, 160.0)) {
            val meter = TripMeter().apply { resume(0) }
            for (s in 0..30) {
                meter.add(fix(s, meters = s * 36.0 + if (s == 10) glitch - 36 else 0.0, speed = 36f))
            }

            assertEquals(1_080.0, meter.totals(30_000).distanceMeters, 0.5)
        }
    }

    @Test
    fun tunnelAfterAGlitchStillCounts() {
        for (s in 0..10) meter.add(fix(s, meters = s * 25.0, speed = 25f))
        meter.add(fix(11, meters = 400.0, speed = 25f))
        for (s in 211..230) meter.add(fix(s, meters = s * 25.0, speed = 25f))

        assertEquals(5_750.0, totalsAt(230).distanceMeters, 0.5)
        assertEquals(230_000, totalsAt(230).movingMillis)
    }

    @Test
    fun savedTotalsAreCarriedOn() {
        val saved = TripTotals(1_000.0, elapsedMillis = 90_000, movingMillis = 60_000, maxSpeedMps = 30f, elevationGainMeters = 12.0)
        val restored = TripMeter(saved).apply { resume(5_000_000) }
        restored.add(fix(5_000, 0.0))
        restored.add(fix(5_001, 10.0))

        val totals = restored.totals(5_002_000)
        assertEquals(1_010.0, totals.distanceMeters, 0.05)
        assertEquals(92_000, totals.elapsedMillis)
        assertEquals(61_000, totals.movingMillis)
        assertEquals(30f, totals.maxSpeedMps)
        assertEquals(12.0, totals.elevationGainMeters, 0.0)
    }
}
