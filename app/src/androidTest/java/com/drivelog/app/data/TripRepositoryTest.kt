package com.drivelog.app.data

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.data.db.TripProgress
import com.drivelog.app.data.trip.TripRepository
import com.drivelog.app.model.FuelRates
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TripRepositoryTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: TripRepository

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        repository = TripRepository(
            tripDao = database.tripDao(),
            tripPointDao = database.tripPointDao(),
            defaultTitle = { startTimeMillis -> "Trip at $startTimeMillis" },
        )
    }

    @After
    fun tearDown() = database.close()

    private suspend fun trip(id: Long) = checkNotNull(repository.observeTrip(id).first())

    @Test
    fun missingPlacesAreLookedUpOnceAndNewestFirst() = runTest {
        assertFalse(repository.needsPlaces.first())
        val old = finishedTrip(10_000)
        val new = finishedTrip(50_000)
        assertTrue(repository.needsPlaces.first())

        repository.fillInPlaces { "at ${it.timestampMillis}" }

        assertEquals("at 10100", trip(old).startPlace)
        assertEquals("at 50100", trip(new).endPlace)
        assertFalse(repository.needsPlaces.first())
        repository.fillInPlaces { error("nothing is missing") }
    }

    @Test
    fun aFailedLookupKeepsWhatIsThereForLater() = runTest {
        val old = finishedTrip(10_000)
        val new = finishedTrip(50_000)
        try {
            repository.fillInPlaces { if (it.tripId == old) throw IOException("offline") else "Leme" }
            fail("should pass the error on")
        } catch (_: IOException) {
        }

        assertEquals("Leme", trip(new).route)
        assertNull(trip(old).route)
        assertTrue(repository.needsPlaces.first())
    }

    @Test
    fun outlineOfALongTripHasFewPointsAndBothEnds() = runTest {
        val id = repository.startTrip(1_000)
        assertNull(repository.getOutline(id))
        val points = List(2_000) { point(id, 1_000L + it).copy(latitude = -22.9 + it * 0.0001) }
        database.tripDao().insertPoints(points)

        val outline = checkNotNull(repository.getOutline(id))
        assertTrue("${outline.xs.size} points", outline.xs.size in 50..150)
        assertEquals("starts in the south", 1f, outline.ys.first(), 0.001f)
        assertEquals("ends in the north", 0f, outline.ys.last(), 0.001f)
    }

    @Test
    fun namesOfTheUserAreNeverReplaced() = runTest {
        val id = finishedTrip(10_000)
        repository.fillInPlaces {
            // The user is faster than the server.
            repository.updatePlaces(id, "Home", null)
            "Leme"
        }
        assertEquals("Home", trip(id).startPlace)
        assertNull(trip(id).endPlace)
    }

    @Test
    fun newTripsKeepTheFuelRatesOfTheirDay() = runTest {
        var rates: FuelRates? = FuelRates(15.0, 95.0)
        val repository = TripRepository(database.tripDao(), database.tripPointDao(), { rates }) { "Trip" }
        val id = repository.startTrip(1_000)
        rates = FuelRates(12.0, 110.0)

        assertEquals(FuelRates(15.0, 95.0), trip(id).fuelRates)
        rates = null
        assertNull(trip(repository.startTrip(5_000)).fuelRates)
    }

    @Test
    fun activeTripIsHiddenFromHistoryUntilItIsFinished() = runTest {
        val id = repository.startTrip(startTimeMillis = 1_000)
        repository.saveProgress(progress(id), point(id, 2_000))

        val active = checkNotNull(repository.getActiveTrip())
        assertEquals(id, active.id)
        assertEquals("Trip at 1000", active.title)
        assertNull(active.endTimeMillis)
        assertTrue(repository.completedTrips.first().isEmpty())

        repository.finishTrip(progress(id, endTimeMillis = 61_000, distance = 842.5))

        assertNull(repository.getActiveTrip())
        val finished = active.copy(endTimeMillis = 61_000, totalDistanceMeters = 842.5, isActive = false)
        assertEquals(listOf(finished), repository.completedTrips.first())
        assertEquals(finished, repository.observeTrip(id).first())
    }

    @Test
    fun completedTripsAreNewestFirst() = runTest {
        for (start in listOf(2_000L, 3_000L, 1_000L)) finishedTrip(start)

        assertEquals(
            listOf(3_000L, 2_000L, 1_000L),
            repository.completedTrips.first().map { it.startTimeMillis },
        )
    }

    @Test
    fun finishedTripWithoutPointsIsDeleted() = runTest {
        val id = repository.startTrip(1_000)
        repository.finishTrip(progress(id, endTimeMillis = 2_000))
        assertNull(repository.observeTrip(id).first())
    }

    @Test
    fun interruptedTripsAreClosedAtTheLastKnownMoment() = runTest {
        val empty = repository.startTrip(500)
        val movingAtTheEnd = repository.startTrip(1_000)
        repository.saveProgress(progress(movingAtTheEnd, elapsed = 3_000), point(movingAtTheEnd, 9_000))
        val standingAtTheEnd = repository.startTrip(1_000)
        repository.saveProgress(progress(standingAtTheEnd, elapsed = 3_000), point(standingAtTheEnd, 2_000))
        repository.saveProgress(progress(standingAtTheEnd, elapsed = 20_000), point = null)

        repository.closeInterruptedTrips()

        assertNull(repository.getActiveTrip())
        assertNull(repository.observeTrip(empty).first())
        assertEquals(9_000L, repository.observeTrip(movingAtTheEnd).first()?.endTimeMillis)
        assertEquals(21_000L, repository.observeTrip(standingAtTheEnd).first()?.endTimeMillis)
    }

    @Test
    fun deletingATripDeletesOnlyItsOwnPoints() = runTest {
        val deleted = finishedTrip(1_000)
        val kept = finishedTrip(2_000)

        repository.deleteTrip(deleted)

        assertNull(repository.observeTrip(deleted).first())
        assertTrue(repository.getPoints(deleted).isEmpty())
        assertEquals(listOf(2_100L), repository.getPoints(kept).map { it.timestampMillis })
    }

    @Test
    fun pointWithoutATripIsRejected() {
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { repository.saveProgress(progress(99), point(tripId = 99, timestampMillis = 1)) }
        }
    }

    private suspend fun finishedTrip(start: Long): Long {
        val id = repository.startTrip(start)
        repository.saveProgress(progress(id), point(id, start + 100))
        repository.finishTrip(progress(id, endTimeMillis = start + 200))
        return id
    }

    private fun progress(
        id: Long,
        endTimeMillis: Long? = null,
        distance: Double = 0.0,
        elapsed: Long = 0,
    ) = TripProgress(id, endTimeMillis, distance, elapsed, 0, 0f, 0f, 0.0, isActive = endTimeMillis == null)

    private fun point(tripId: Long, timestampMillis: Long) = TripPoint(
        tripId = tripId,
        latitude = -22.9465,
        longitude = -43.1825,
        timestampMillis = timestampMillis,
        speedMps = 12.5f,
        altitudeMeters = 216.0,
        accuracyMeters = 4f,
        bearingDegrees = 90f,
    )
}
