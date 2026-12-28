package com.drivelog.app.tracking

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.trip.TripRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripRecorderTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: TripRepository
    private lateinit var recorder: TripRecorder

    private var wallClock = 1_000_000L
    private var uptime = 50_000L

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = TripRepository(database.tripDao(), database.tripPointDao()) { "Trip" }
        recorder = newRecorder()
    }

    @After
    fun tearDown() = database.close()

    private fun newRecorder() = TripRecorder(repository, { wallClock }, { uptime })

    private val active get() = recorder.state.value as TrackingState.Active

    private suspend fun drive(seconds: Int) = repeat(seconds) {
        uptime += 1_000
        wallClock += 1_000
        // 10 m/s along the equator, which is about 0.00009° of longitude a second.
        recorder.onFix(LocationFix(0.0, uptime / 1_000 * 10 / 111_319.49, 5f, 10f, 100.0, 90f, uptime))
    }

    @Test
    fun recordsPausesAndSavesATrip() = runBlocking {
        recorder.start()
        assertNull(active.currentSpeedMps)
        drive(11)
        assertEquals(TrackingStatus.RECORDING, active.status)
        assertEquals(10f, active.currentSpeedMps)

        recorder.pause()
        assertEquals(TrackingStatus.PAUSED, active.status)
        drive(60)
        recorder.resume()
        drive(6)
        recorder.stop()

        assertEquals(TrackingState.Idle, recorder.state.value)
        val trip = repository.completedTrips.first().single()
        assertEquals(150.0, trip.totalDistanceMeters, 0.5)
        assertEquals(17_000, trip.elapsedDurationMillis)
        assertEquals(15_000, trip.movingDurationMillis)
        assertEquals(10f, trip.avgSpeedMps, 0.05f)
        assertEquals(1_000_000L, trip.startTimeMillis)
        assertEquals(1_077_000L, trip.endTimeMillis)
        val points = repository.getPoints(trip.id)
        assertEquals(17, points.size)
        assertEquals(1_001_000L, points.first().timestampMillis)
        assertEquals(1_077_000L, points.last().timestampMillis)
    }

    @Test
    fun changingTheSystemClockDoesNotDisturbTheTrip() = runBlocking {
        recorder.start()
        drive(2)
        wallClock -= 3_600_000
        drive(2)
        recorder.stop()

        val trip = repository.completedTrips.first().single()
        assertEquals(1_004_000L, trip.endTimeMillis)
        assertEquals(
            listOf(1_001_000L, 1_002_000L, 1_003_000L, 1_004_000L),
            repository.getPoints(trip.id).map { it.timestampMillis },
        )
    }

    @Test
    fun carriesOnWithTheSameTripAfterTheAppWasKilled() = runBlocking {
        recorder.start()
        drive(11)
        val tripId = active.tripId

        recorder = newRecorder()
        uptime += 30_000
        wallClock += 30_000
        recorder.restore()
        assertEquals(tripId, active.tripId)
        drive(6)
        recorder.stop()

        val trip = repository.completedTrips.first().single()
        assertEquals(150.0, trip.totalDistanceMeters, 0.5)
        assertEquals(17_000, trip.elapsedDurationMillis)
        assertEquals(1_047_000L, trip.endTimeMillis)
        assertEquals(1_047_000L, repository.getPoints(tripId).last().timestampMillis)
    }

    @Test
    fun resumingCarriesOnWithATripThatWasPausedWhenTheAppWasKilled() = runBlocking {
        recorder.start()
        drive(11)
        recorder.pause()
        val tripId = active.tripId

        recorder = newRecorder()
        uptime += 600_000
        wallClock += 600_000
        recorder.resume()
        assertEquals(tripId, active.tripId)
        assertEquals(TrackingStatus.RECORDING, active.status)
        drive(6)
        recorder.stop()

        val trip = repository.completedTrips.first().single()
        assertEquals(150.0, trip.totalDistanceMeters, 0.5)
        assertEquals("the pause is left out", 17_000, trip.elapsedDurationMillis)
    }

    @Test
    fun stoppingAfterTheAppWasKilledKeepsWhatWasRecorded() = runBlocking {
        recorder.start()
        drive(11)
        recorder.pause()

        recorder = newRecorder()
        recorder.closeInterruptedTrip()

        assertEquals(TrackingState.Idle, recorder.state.value)
        assertEquals(100.0, repository.completedTrips.first().single().totalDistanceMeters, 0.5)
    }

    @Test
    fun timerBaseOnlyMovesWhilePaused() = runBlocking {
        recorder.start()
        assertEquals(uptime, active.timerBase)
        val base = active.timerBase
        drive(5)
        assertEquals(base, active.timerBase)
        recorder.pause()
        uptime += 60_000
        recorder.resume()
        assertEquals(base + 60_000, active.timerBase)
        assertEquals(5_000, uptime - active.timerBase)
    }

    @Test
    fun restoreWithoutAnOpenTripStaysIdle() = runBlocking {
        recorder.restore()
        assertEquals(TrackingState.Idle, recorder.state.value)
    }

    @Test
    fun startingAgainSavesAnInterruptedTripFirst() = runBlocking {
        recorder.start()
        drive(5)
        recorder = newRecorder()
        recorder.start()
        drive(3)
        recorder.stop()
        assertEquals(2, repository.completedTrips.first().size)
    }

    @Test
    fun commandsThatDoNotApplyAreIgnored() = runBlocking {
        recorder.pause()
        recorder.resume()
        recorder.stop()
        drive(1)
        assertEquals(TrackingState.Idle, recorder.state.value)

        recorder.start()
        val tripId = active.tripId
        recorder.start()
        drive(1)
        recorder.closeInterruptedTrip()
        assertEquals(tripId, active.tripId)
        assertEquals(tripId, repository.getActiveTrip()?.id)
    }

    @Test
    fun tripWithoutAnyGpsIsNotKept() = runBlocking {
        recorder.start()
        recorder.stop()
        assertTrue(repository.completedTrips.first().isEmpty())
        assertNull(repository.getActiveTrip())
    }
}
