package com.drivelog.app.data.transfer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.net.toUri
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.MainActivity
import com.drivelog.app.R
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.model.AutoBackup
import com.drivelog.app.model.BackupResult
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/** Saves all trips to a folder of the user's choice every day or week. */
class AutoBackups(
    private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val fileTransfer: FileTransfer,
) {

    /**
     * Turns the schedule on, with a first backup right away, or off with null. Returns false if Android does not
     * give lasting access to the folder.
     */
    suspend fun set(backup: AutoBackup?): Boolean {
        val old = settingsRepository.autoBackup.first()
        if (backup != null && backup.folder != old?.folder) {
            try {
                // Without this, access to the folder ends when the phone restarts.
                context.contentResolver.takePersistableUriPermission(backup.folder.toUri(), FOLDER_ACCESS)
            } catch (_: SecurityException) {
                return false
            }
        }
        if (old != null && old.folder != backup?.folder) {
            // Fails if the user has taken it away already.
            runCatching {
                context.contentResolver.releasePersistableUriPermission(old.folder.toUri(), FOLDER_ACCESS)
            }
        }
        settingsRepository.setAutoBackup(backup)
        val workManager = WorkManager.getInstance(context)
        if (backup == null) {
            workManager.cancelUniqueWork(WORK_NAME)
        } else {
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                PeriodicWorkRequestBuilder<AutoBackupWorker>(backup.interval.days, TimeUnit.DAYS).build(),
            )
        }
        return true
    }

    /** Saves a backup now and removes the oldest ones. */
    suspend fun run() {
        val backup = settingsRepository.autoBackup.first() ?: return
        val result = fileTransfer.autoBackUp(backup.folder.toUri(), KEPT_BACKUPS)
        // There was nothing to save.
        if (result.getOrNull() == false) return
        settingsRepository.setLastBackup(BackupResult(System.currentTimeMillis(), result.isSuccess))
        val manager = context.getSystemService(NotificationManager::class.java)
        if (result.isSuccess) manager.cancel(NOTIFICATION_ID) else warn(manager)
    }

    /** A backup that fails in silence is worse than none. */
    private fun warn(manager: NotificationManager) {
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.settings_backup),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(context.getString(R.string.auto_backup_failed))
                .setContentText(context.getString(R.string.auto_backup_failed_detail))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .build(),
        )
    }

    private companion object {
        const val WORK_NAME = "auto-backup"
        const val KEPT_BACKUPS = 5
        const val CHANNEL_ID = "backup"
        const val NOTIFICATION_ID = 3
        const val FOLDER_ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}

class AutoBackupWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        (applicationContext as DriveLogApplication).container.autoBackups.run()
        // Also after a failure, because the next one is due anyway and the user has been told.
        return Result.success()
    }
}
