package com.drivelog.app.data.transfer

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripPoint
import java.io.StringWriter
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupRepositoryTest {

    private val phone = createDatabase()
    private val otherPhone = createDatabase()

    @After
    fun close() {
        phone.close()
        otherPhone.close()
    }

    @Test
    fun everythingSurvivesABackupAndRestore() = runTest {
        phone.addTrip(start = 1_000, tag = "Commute", notes = "Snow \"and\" ice\n❄")
        phone.addTrip(start = 9_000)

        val result = BackupRepository(otherPhone).restoreBackup(phone.backUp()::reader)

        assertEquals(RestoreResult(restored = 2, alreadyPresent = 0), result)
        assertEquals(phone.contents(), otherPhone.contents())
    }

    @Test
    fun restoringTwiceAddsNothingAndKeepsEdits() = runTest {
        val id = phone.addTrip(start = 1_000)
        val backup = phone.backUp()
        phone.tripDao().updateDetails(id, "Renamed", null, null)
        phone.addTrip(start = 9_000)

        val result = BackupRepository(phone).restoreBackup(backup::reader)

        assertEquals(RestoreResult(restored = 0, alreadyPresent = 1), result)
        assertEquals(listOf("Renamed", "Trip"), phone.tripDao().getCompleted().map { it.title })
    }

    @Test
    fun tripBeingRecordedIsNotBackedUp() = runTest {
        phone.tripDao().insert(Trip(title = "Now", startTimeMillis = 5_000, isActive = true))

        assertEquals(0, BackupRepository(phone).writeBackup(StringWriter()))
    }

    @Test
    fun damagedOrForeignFilesChangeNothing() = runTest {
        phone.addTrip(start = 1_000)
        phone.addTrip(start = 9_000)
        val backup = phone.backUp()
        val files = listOf(
            "",
            "hello",
            "[]",
            "{}",
            """{"format":"other","version":1,"trips":[]}""",
            """{"trips":[]}""",
            backup.replace("\"version\":1", "\"version\":99"),
            backup.dropLast(40),
            backup.replace("\"startTimeMillis\":9000", "\"startTimeMillis\":\"soon\""),
            backup.replace("\"endTimeMillis\"", "\"other\""),
            backup.replace("45.5", "945.5"),
        )

        for (file in files) {
            assertThrows(file.take(40), InvalidBackupException::class.java) {
                kotlinx.coroutines.runBlocking {
                    BackupRepository(otherPhone).restoreBackup(file::reader)
                }
            }
        }

        assertTrue(otherPhone.contents().isEmpty())
    }

    @Test
    fun geoJsonHasTheRouteInLongitudeLatitudeOrder() = runTest {
        val id = phone.addTrip(start = 1_000, notes = null)
        val out = StringWriter()

        exportTrip(phone.tripDao().getCompleted().single(), phone.tripPointDao().getForTrip(id), ExportFormat.GEOJSON, out)

        val feature = JSONObject(out.toString())
        val geometry = feature.getJSONObject("geometry")
        assertEquals("LineString", geometry.getString("type"))
        val first = geometry.getJSONArray("coordinates").getJSONArray(0)
        assertEquals(listOf(7.25, 45.5, 210.0), (0..2).map(first::getDouble))
        val properties = feature.getJSONObject("properties")
        assertTrue(properties.isNull("notes"))
        assertEquals("1970-01-01T00:00:01Z", properties.getJSONArray("coordTimes").getString(0))
        assertEquals(12.3, properties.getJSONArray("speedsMps").getDouble(0), 0.0)
    }

    private fun createDatabase() = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        AppDatabase::class.java,
    ).build()

    private suspend fun AppDatabase.addTrip(
        start: Long,
        tag: String? = null,
        notes: String? = "Notes",
    ): Long {
        val id = tripDao().insert(
            Trip(
                title = "Trip",
                tag = tag,
                notes = notes,
                startTimeMillis = start,
                endTimeMillis = start + 2_000,
                totalDistanceMeters = 1_234.5678,
                elapsedDurationMillis = 2_000,
                movingDurationMillis = 1_900,
                avgSpeedMps = 12.3f,
                maxSpeedMps = 0.1f,
                elevationGainMeters = 9.87,
            ),
        )
        tripDao().insertPoints(
            listOf(0, 1).map { i ->
                TripPoint(
                    tripId = id,
                    latitude = 45.5 + i,
                    longitude = 7.25,
                    timestampMillis = start + i * 1_000,
                    speedMps = 12.3f,
                    altitudeMeters = 210.0,
                    accuracyMeters = 4.7f,
                    bearingDegrees = 359.9f,
                )
            },
        )
        return id
    }

    private suspend fun AppDatabase.backUp(): String =
        StringWriter().also { BackupRepository(this).writeBackup(it) }.toString()

    /** All trips and points without their ids, which may differ between phones. */
    private suspend fun AppDatabase.contents() = tripDao().getCompleted().map { trip ->
        trip.copy(id = 0) to
            tripPointDao().getForTrip(trip.id).map { it.copy(id = 0, tripId = 0) }
    }
}
