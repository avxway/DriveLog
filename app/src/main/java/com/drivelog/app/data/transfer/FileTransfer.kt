package com.drivelog.app.data.transfer

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.trip.TripRepository
import java.io.IOException
import java.io.Writer
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first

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

    /**
     * Saves all trips to a new file in [folder], then deletes the oldest of these files until [keep] are left.
     * Other files are never touched. Without any trips nothing happens and the result is false, so that an empty
     * app, for example on a new phone, does not push the good backups out.
     */
    suspend fun autoBackUp(folder: Uri, keep: Int): Result<Boolean> = inBackground {
        if (tripRepository.completedTrips.first().isEmpty()) return@inBackground false
        val parent = DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val name = autoBackupName(LocalDateTime.now())
        val target = DocumentsContract.createDocument(contentResolver, parent, "application/json", name)
            ?: throw IOException("Cannot create a file in $folder")
        write(target) { backupRepository.writeBackup(it) }.getOrThrow()

        val children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder))
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val files = contentResolver.query(children, columns, null, null, null)?.use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1)) }
        }.orEmpty()
        val outdated = outdatedAutoBackups(files.map { it.second }, keep)
        for ((id, fileName) in files) {
            // The new backup is safe already, so a file that cannot be deleted does no harm.
            if (fileName in outdated) {
                runCatching {
                    DocumentsContract.deleteDocument(
                        contentResolver,
                        DocumentsContract.buildDocumentUriUsingTree(folder, id),
                    )
                }
            }
        }
        true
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

/** For example "DriveLog auto 2026-01-15 0930.json". In the order of their names, the files are in order of time. */
internal fun autoBackupName(time: LocalDateTime): String =
    "DriveLog auto " + DateTimeFormatter.ofPattern("yyyy-MM-dd HHmm", Locale.ROOT).format(time) + ".json"

/** Matches also what Android makes of the name if the file exists already, such as "… (1).json". */
private val AUTO_BACKUP_NAME = Regex("""DriveLog auto \d{4}-\d{2}-\d{2} \d{4}( \(\d+\))?\.json""")

/** Which of the files in a folder are automatic backups beyond the newest [keep]. */
internal fun outdatedAutoBackups(names: List<String>, keep: Int): Set<String> =
    names.filter(AUTO_BACKUP_NAME::matches).sortedDescending().drop(keep).toSet()
