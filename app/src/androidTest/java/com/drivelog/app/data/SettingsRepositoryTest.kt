package com.drivelog.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.data.settings.resetSettingsIfCorrupt
import com.drivelog.app.model.AppTheme
import com.drivelog.app.model.AutoBackup
import com.drivelog.app.model.BackupInterval
import com.drivelog.app.model.BackupResult
import com.drivelog.app.model.Car
import com.drivelog.app.model.FuelRates
import com.drivelog.app.model.UnitSystem
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsRepositoryTest {

    private lateinit var directory: File
    private lateinit var file: File

    @Before
    fun setUp() {
        val cacheDir = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        directory = File(cacheDir, "settings-test").apply { mkdirs() }
        file = File(directory, "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun themeDefaultsToGlassAndSurvivesReopening() = runBlocking {
        withRepository(file) { repository ->
            assertEquals(AppTheme.GLASS, repository.theme.first())
            repository.setTheme(AppTheme.LIGHT)
        }
        withRepository(file) { repository ->
            assertEquals(AppTheme.LIGHT, repository.theme.first())
        }
    }

    @Test
    fun unitSystemDefaultsToMetricAndSurvivesReopening() = runBlocking {
        withRepository(file) { repository ->
            assertEquals(UnitSystem.METRIC, repository.unitSystem.first())
            repository.setUnitSystem(UnitSystem.IMPERIAL)
        }
        withRepository(file) { repository ->
            assertEquals(UnitSystem.IMPERIAL, repository.unitSystem.first())
        }
    }

    @Test
    fun corruptFileIsResetAndCanBeSavedAgain() = runBlocking {
        file.writeText("not a preferences file")

        withRepository(file) { repository ->
            assertEquals(UnitSystem.METRIC, repository.unitSystem.first())
            repository.setUnitSystem(UnitSystem.IMPERIAL)
            assertEquals(UnitSystem.IMPERIAL, repository.unitSystem.first())
        }
    }

    @Test
    fun optionalFeaturesAreOffUntilSetAndCanBeTurnedOff() = runBlocking {
        val backup = AutoBackup(BackupInterval.DAILY, "content://folder/a")
        withRepository(file) { repository ->
            assertNull(repository.fuelRates.first())
            assertNull(repository.car.first())
            assertNull(repository.autoBackup.first())
            assertTrue(repository.showPlaces.first())

            repository.setFuelRates(FuelRates(15.5, 94.72))
            repository.setCar(Car("AA:BB", "My car"))
            repository.setAutoBackup(backup)
            repository.setLastBackup(BackupResult(1_000, worked = false))
            repository.setShowPlaces(false)
        }
        withRepository(file) { repository ->
            assertEquals(FuelRates(15.5, 94.72), repository.fuelRates.first())
            assertEquals(Car("AA:BB", "My car"), repository.car.first())
            assertEquals(backup, repository.autoBackup.first())
            assertFalse(repository.showPlaces.first())

            repository.setAutoBackup(backup.copy(interval = BackupInterval.WEEKLY))
            assertEquals(BackupResult(1_000, worked = false), repository.lastBackup.first())
            repository.setAutoBackup(backup.copy(folder = "content://folder/b"))
            assertNull("another folder, another story", repository.lastBackup.first())

            repository.setFuelRates(null)
            repository.setCar(null)
            repository.setAutoBackup(null)
            assertNull(repository.fuelRates.first())
            assertNull(repository.car.first())
            assertNull(repository.autoBackup.first())
        }
    }

    @Test
    fun failedSaveKeepsTheOldSetting() = runBlocking {
        // The parent of the settings file is itself a file, so nothing can be written there.
        file.writeText("")
        val unwritable = File(file, "settings.preferences_pb")

        withRepository(unwritable) { repository ->
            repository.setUnitSystem(UnitSystem.IMPERIAL)
            assertEquals(UnitSystem.METRIC, repository.unitSystem.first())
        }
    }

    /** Opens the file in its own DataStore, then closes it so the file can be opened again. */
    private suspend fun withRepository(file: File, block: suspend (SettingsRepository) -> Unit) {
        val job = Job()
        val dataStore = PreferenceDataStoreFactory.create(
            corruptionHandler = resetSettingsIfCorrupt,
            scope = CoroutineScope(Dispatchers.IO + job),
            produceFile = { file },
        )
        block(SettingsRepository(dataStore))
        job.cancelAndJoin()
    }
}
