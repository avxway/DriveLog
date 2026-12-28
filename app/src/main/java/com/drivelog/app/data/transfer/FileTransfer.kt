package com.drivelog.app.data.transfer

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.trip.TripRepository
import java.io.IOException
import java.io.Writer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async

/**
 * Reads and writes the files the user picks in Android's file dialog. The work runs in
 * [applicationScope], so leaving the screen does not cut a file short.
 */
class FileTransfer(
    private val contentResolver: ContentResolver,
    private val tripRepository: TripRepository,
    private val backupRepository: BackupRepository,
    private val applicationScope: CoroutineScope,
) {

    suspend fun export(trip: Trip, format: ExportFormat, target: Uri): Result<Unit> =
        write(target) { out -> exportTrip(trip, tripRepository.getPoints(trip.id), format, out) }

    /** The result is the number of trips saved. */
    suspend fun backUp(target: Uri): Result<Int> = write(target) { backupRepository.writeBackup(it) }

    suspend fun restore(source: Uri): Result<RestoreResult> = inBackground {
        backupRepository.restoreBackup {
            val input = contentResolver.openInputStream(source) ?: throw IOException("Cannot open $source")
            input.bufferedReader()
        }.also { tripRepository.updateOldClimbs() }
    }

    private suspend fun <T> write(target: Uri, block: suspend (Writer) -> T): Result<T> = inBackground {
        // "wt" also shortens the file if a longer one is being replaced. If this fails, an existing
        // file is still intact and must not be deleted.
        val output = contentResolver.openOutputStream(target, "wt")
            ?: throw IOException("Cannot open $target")
        try {
            output.bufferedWriter().use { block(it) }
        } catch (e: Exception) {
            // Do not leave a broken file behind. Not every provider can delete.
            runCatching { DocumentsContract.deleteDocument(contentResolver, target) }
            throw e
        }
    }

    private suspend fun <T> inBackground(block: suspend () -> T): Result<T> =
        applicationScope.async(Dispatchers.IO) { runCatching { block() } }.await()
}
