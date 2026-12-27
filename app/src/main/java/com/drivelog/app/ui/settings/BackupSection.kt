package com.drivelog.app.ui.settings

import android.content.ActivityNotFoundException
import android.content.res.Resources
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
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
    BackupMessage.NotRestored -> resources.getString(R.string.not_restored)
}
