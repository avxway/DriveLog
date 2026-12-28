package com.drivelog.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.res.Resources
import android.text.format.DateUtils
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
import com.drivelog.app.model.AutoBackup
import com.drivelog.app.model.BackupInterval
import com.drivelog.app.model.BackupResult
import com.drivelog.app.ui.glass.GlassMenu
import java.time.LocalDate

@Composable
fun BackupRows(viewModel: SettingsViewModel) {
    val context = LocalContext.current
    val isTransferring by viewModel.isTransferring.collectAsStateWithLifecycle()

    val backUp = rememberLauncherForActivityResult(CreateDocument("application/json")) { target ->
        if (target != null) viewModel.backUp(target)
    }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { source ->
        if (source != null) viewModel.restore(source)
    }
    fun <T> ActivityResultLauncher<T>.open(input: T) = try {
        launch(input)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_LONG).show()
    }

    SettingAction(R.string.back_up, R.string.back_up_detail, enabled = !isTransferring) {
        backUp.open("DriveLog backup ${LocalDate.now()}.json")
    }
    Divider()
    SettingAction(R.string.restore, R.string.restore_detail, enabled = !isTransferring) {
        // Some file apps do not know the JSON type, so all files are offered.
        restore.open(arrayOf("*/*"))
    }
}

/** Offers to save a backup regularly, and says how the last one went. */
@Composable
fun AutoBackupRow(backup: AutoBackup?, last: BackupResult?, onChange: (AutoBackup?) -> Unit) {
    val context = LocalContext.current
    var isMenuOpen by remember { mutableStateOf(false) }
    // Survives a restart of the app while the folder is being chosen.
    var chosenInterval by rememberSaveable { mutableStateOf(BackupInterval.WEEKLY) }
    val chooseFolder = rememberLauncherForActivityResult(OpenDocumentTree()) { folder ->
        if (folder != null) onChange(AutoBackup(chosenInterval, folder.toString()))
    }

    fun choose(interval: BackupInterval) {
        chosenInterval = interval
        try {
            chooseFolder.launch(backup?.folder?.toUri())
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_LONG).show()
        }
    }

    val detail = when {
        backup == null -> stringResource(R.string.auto_backup_off)
        last == null -> stringResource(backup.interval.label) + "  ·  " + stringResource(R.string.auto_backup_waiting)
        else -> {
            val time = DateUtils.formatDateTime(
                context,
                last.timeMillis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH,
            )
            stringResource(backup.interval.label) + "  ·  " +
                stringResource(if (last.worked) R.string.auto_backup_last else R.string.auto_backup_last_failed, time)
        }
    }
    Box {
        SettingAction(R.string.auto_backup, detail) { isMenuOpen = true }
        GlassMenu(isMenuOpen, onDismiss = { isMenuOpen = false }) {
            @Composable
            fun Choice(label: Int, onClick: () -> Unit) = DropdownMenuItem(
                text = { Text(stringResource(label)) },
                onClick = {
                    isMenuOpen = false
                    onClick()
                },
            )
            BackupInterval.entries.forEach { interval ->
                Choice(interval.label) {
                    if (backup == null) choose(interval) else onChange(backup.copy(interval = interval))
                }
            }
            if (backup != null) {
                Choice(R.string.auto_backup_folder) { choose(backup.interval) }
                Choice(R.string.auto_backup_turn_off) { onChange(null) }
            }
        }
    }
}

@get:StringRes
private val BackupInterval.label: Int
    get() = when (this) {
        BackupInterval.DAILY -> R.string.daily
        BackupInterval.WEEKLY -> R.string.weekly
    }

fun BackupMessage.text(resources: Resources): String = when (this) {
    is BackupMessage.Saved -> resources.getQuantityString(R.plurals.backup_saved, trips, trips)
    is BackupMessage.Restored -> with(result) {
        val restoredText = resources.getQuantityString(R.plurals.trips_restored, restored, restored)
        if (alreadyPresent == 0) {
            restoredText
        } else {
            restoredText + " " + resources.getString(R.string.already_present, alreadyPresent)
        }
    }
    BackupMessage.NotSaved -> resources.getString(R.string.file_not_saved)
    BackupMessage.NotABackup -> resources.getString(R.string.not_a_backup)
    BackupMessage.NoFolderAccess -> resources.getString(R.string.auto_backup_no_access)
    BackupMessage.NotRestored -> resources.getString(R.string.not_restored)
}
