package com.drivelog.app.data.db

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drivelog.app.data.trip.TripRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Opens databases as older versions of the app have left them. No trip may get lost or change. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val helper = MigrationTestHelper(instrumentation, AppDatabase::class.java)

    @Before
    @After
    fun deleteDatabase() {
        context.deleteDatabase(NAME)
    }

    @Test
    fun everyTripAndPointOfVersion1IsKept() = runBlocking {
        val altitudes = List(400) { s -> if (s < 100) 200 - s * 0.07 else minOf(193 + (s - 100) * 0.1, 207.0) }
        helper.createDatabase(NAME, 1).use { old ->
            old.addTrip(id = 3, title = "Müller's \"drive\"", tag = "Commute", notes = "Line 1\nLine 2", altitudes)
            old.addTrip(id = 7, title = "No altitude", tag = null, notes = null, List(5) { 0.0 })
            old.addTrip(id = 9, title = "No points", tag = null, notes = null, emptyList())
            old.addTrip(id = 12, title = "Cut off", tag = null, notes = null, List(3) { 50.0 }, isActive = true)
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
        try {
            val repository = TripRepository(database.tripDao(), database.tripPointDao()) { "Trip" }
            val before = database.tripDao().getCompleted()
            assertEquals(listOf(3L, 7L, 9L), before.map { it.id })
            assertEquals(expectedTrip(3, "Müller's \"drive\"", "Commute", "Line 1\nLine 2"), before.first())
            assertEquals(12L, repository.getActiveTrip()?.id)

            repository.updateOldClimbs()

            val after = database.tripDao().getCompleted()
            assertEquals(14.0, after.first().elevationGainMeters, 1.5)
            assertEquals("kept, because it cannot be known better", 1.5, after[1].elevationGainMeters, 0.0)
            assertEquals(1.5, after[2].elevationGainMeters, 0.0)
            // Nothing but the climb changes.
            fun Trip.withoutClimb() = copy(elevationGainMeters = 0.0, climbVersion = 0)
            assertEquals(before.map { it.withoutClimb() }, after.map { it.withoutClimb() })

            val points = repository.getPoints(3)
            assertEquals(altitudes, points.map { it.altitudeMeters })
            assertEquals(expectedPoint(points[1].id, tripId = 3, second = 1, altitudes[1]), points[1])
            assertEquals(3, repository.getPoints(12).size)

            assertEquals(emptyList<Long>(), database.tripDao().getIdsWithOldClimb())
        } finally {
            database.close()
        }
    }

    @Test
    fun everyTripOfVersion2IsKept() = runBlocking {
        helper.createDatabase(NAME, 2).use { old ->
            old.addTrip(id = 3, title = "Drive", tag = "Commute", notes = "Notes", List(5) { 20.0 })
            // Already recalculated.
            old.execSQL("UPDATE trips SET climbVersion = 1")
        }

        val database = Room.databaseBuilder(context, AppDatabase::class.java, NAME).build()
        try {
            val trip = database.tripDao().getCompleted().single()
            assertEquals(expectedTrip(3, "Drive", "Commute", "Notes").copy(climbVersion = 1), trip)
            assertEquals(emptyList<Long>(), database.tripDao().getIdsWithOldClimb())
            assertEquals("places to look up", listOf(3L), database.tripDao().getIdsWithoutPlaces())
            assertEquals(5, database.tripPointDao().getForTrip(3).size)
        } finally {
            database.close()
        }
    }

    private fun expectedTrip(id: Long, title: String, tag: String?, notes: String?) = Trip(
        id = id,
        title = title,
        tag = tag,
        notes = notes,
        startTimeMillis = START + id * 10_000_000,
        endTimeMillis = START + id * 10_000_000 + 400_000,
        totalDistanceMeters = 6_000.25,
        elapsedDurationMillis = 400_000,
        movingDurationMillis = 390_000,
        avgSpeedMps = 15.5f,
        maxSpeedMps = 22.25f,
        elevationGainMeters = 1.5,
    )

    private fun expectedPoint(id: Long, tripId: Long, second: Int, altitude: Double) = TripPoint(
        id = id,
        tripId = tripId,
        latitude = -22.9 + second * 0.0001,
        longitude = -43.2,
        timestampMillis = START + tripId * 10_000_000 + second * 1_000,
        speedMps = 15.5f,
        altitudeMeters = altitude,
        accuracyMeters = 4.5f,
        bearingDegrees = 90f,
    )

    /** In plain SQL, because the classes of today do not fit the old tables. */
    private fun SupportSQLiteDatabase.addTrip(
        id: Long,
        title: String,
        tag: String?,
        notes: String?,
        altitudes: List<Double>,
        isActive: Boolean = false,
    ) {
        val trip = expectedTrip(id, title, tag, notes)
        insert(
            "trips",
            SQLiteDatabase.CONFLICT_FAIL,
            ContentValues().apply {
                put("id", id)
                put("title", title)
                put("tag", tag)
                put("notes", notes)
                put("startTimeMillis", trip.startTimeMillis)
                put("endTimeMillis", trip.endTimeMillis.takeIf { !isActive })
                put("totalDistanceMeters", trip.totalDistanceMeters)
                put("elapsedDurationMillis", trip.elapsedDurationMillis)
                put("movingDurationMillis", trip.movingDurationMillis)
                put("avgSpeedMps", trip.avgSpeedMps)
                put("maxSpeedMps", trip.maxSpeedMps)
                put("elevationGainMeters", trip.elevationGainMeters)
                put("isActive", isActive)
            },
        )
        altitudes.forEachIndexed { second, altitude ->
            val point = expectedPoint(0, id, second, altitude)
            insert(
                "trip_points",
                SQLiteDatabase.CONFLICT_FAIL,
                ContentValues().apply {
                    put("tripId", id)
                    put("latitude", point.latitude)
                    put("longitude", point.longitude)
                    put("timestampMillis", point.timestampMillis)
                    put("speedMps", point.speedMps)
                    put("altitudeMeters", point.altitudeMeters)
                    put("accuracyMeters", point.accuracyMeters)
                    put("bearingDegrees", point.bearingDegrees)
                },
            )
        }
    }

    private companion object {
        const val NAME = "migration-test.db"
        const val START = 1_700_000_000_000
    }
}
