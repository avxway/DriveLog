package com.drivelog.app.data.places

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.data.trip.TripRepository
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Looks up where trips started and ended, as soon as the phone is online. */
class PlaceNames(
    private val context: Context,
    private val tripRepository: TripRepository,
    private val settingsRepository: SettingsRepository,
) {

    /**
     * Whenever a trip has no places yet, has Android look them up once there is a connection, even if the app is
     * closed by then. Never returns.
     */
    suspend fun follow() {
        combine(settingsRepository.showPlaces, tripRepository.needsPlaces) { isOn, isNeeded -> isOn && isNeeded }
            .distinctUntilChanged()
            .collect { if (it) schedule() else cancel() }
    }

    private fun schedule() {
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<PlaceNamesWorker>()
                .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build(),
        )
    }

    private fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    /** Throws [IOException] if the server cannot be reached. What is missing then stays missing. */
    suspend fun lookUp() {
        val finder = PlaceFinder(::download)
        val language = Locale.getDefault().language
        // Another trip may have ended meanwhile.
        while (settingsRepository.showPlaces.first() && tripRepository.needsPlaces.first()) {
            tripRepository.fillInPlaces { finder.nameAt(it.latitude, it.longitude, language) }
        }
    }

    private suspend fun download(url: String): ByteArray? = withContext(Dispatchers.IO) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("User-Agent", "DriveLog")
            when (val code = connection.responseCode) {
                HttpURLConnection.HTTP_OK -> connection.inputStream.use { it.readBytes() }.unzipped()
                // Nothing there, such as in the middle of the sea.
                HttpURLConnection.HTTP_NO_CONTENT, HttpURLConnection.HTTP_NOT_FOUND -> null
                else -> throw IOException("The server answered $code")
            }
        } finally {
            connection.disconnect()
        }
    }

    /** Android unzips most answers by itself, but not all. */
    private fun ByteArray.unzipped(): ByteArray {
        val isZipped = size > 2 && this[0] == 0x1F.toByte() && this[1] == 0x8B.toByte()
        return if (isZipped) GZIPInputStream(inputStream()).use { it.readBytes() } else this
    }

    private companion object {
        const val WORK_NAME = "place-names"
        const val TIMEOUT_MILLIS = 15_000
    }
}

class PlaceNamesWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result = try {
        (applicationContext as DriveLogApplication).container.placeNames.lookUp()
        Result.success()
    } catch (_: IOException) {
        // Waits a minute, then twice as long each time, up to five hours.
        Result.retry()
    }
}
