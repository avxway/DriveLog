package com.drivelog.app.ui.record

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.drivelog.app.R
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassDialog

private enum class Problem { NO_PRECISE_LOCATION, GPS_OFF }

/**
 * Returns the action for the Start button. It asks for whatever recording still needs, explains what
 * is missing, and calls [onReady] once nothing is, or [onGiveUp] if the user leaves it at that.
 */
@Composable
fun rememberStartAction(
    isGpsEnabled: () -> Boolean,
    onReady: () -> Unit,
    onGiveUp: () -> Unit = {},
): () -> Unit {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var problem by rememberSaveable { mutableStateOf<Problem?>(null) }

    fun continueStart() {
        problem = when {
            !context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION) -> Problem.NO_PRECISE_LOCATION
            !isGpsEnabled() -> Problem.GPS_OFF
            else -> null
        }
        if (problem == null) onReady()
    }

    // Notifications are optional, so only the location answer matters.
    val launcher = rememberLauncherForActivityResult(RequestMultiplePermissions()) { continueStart() }

    fun start() {
        problem = null
        val missing = missingPermissions(context, activity)
        if (missing.isEmpty()) continueStart() else launcher.launch(missing)
    }

    fun giveUp() {
        problem = null
        onGiveUp()
    }

    when (problem) {
        Problem.NO_PRECISE_LOCATION -> ProblemDialog(
            title = stringResource(R.string.permission_title),
            body = stringResource(R.string.permission_body),
            onOpenSettings = {
                context.openSettings(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
            // Android gives no way to tell whether it will still show its dialog, so offer both.
            onTryAgain = ::start,
            onDismiss = ::giveUp,
        )

        Problem.GPS_OFF -> ProblemDialog(
            title = stringResource(R.string.gps_off),
            body = stringResource(R.string.gps_off_body),
            onOpenSettings = {
                context.openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            },
            onTryAgain = null,
            onDismiss = ::giveUp,
        )

        null -> Unit
    }
    return ::start
}

/** Whether recording can start without asking for anything. */
fun canRecord(activity: Activity, isGpsEnabled: Boolean): Boolean =
    isGpsEnabled && missingPermissions(activity, activity).isEmpty()

private fun missingPermissions(context: Context, activity: Activity?): Array<String> = buildList {
    if (!context.isGranted(Manifest.permission.ACCESS_FINE_LOCATION)) {
        // Android 12 and later ignore a request for precise location alone.
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        !context.isGranted(Manifest.permission.POST_NOTIFICATIONS) &&
        // True once the user has said no. Recording works without, so do not ask at every start.
        activity != null &&
        !ActivityCompat.shouldShowRequestPermissionRationale(
            activity,
            Manifest.permission.POST_NOTIFICATIONS,
        )
    ) {
        add(Manifest.permission.POST_NOTIFICATIONS)
    }
}.toTypedArray()

private fun Context.isGranted(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

private fun Context.openSettings(intent: Intent) {
    // A few devices leave out some settings screens.
    runCatching { startActivity(intent) }
}

@Composable
private fun ProblemDialog(
    title: String,
    body: String,
    onOpenSettings: () -> Unit,
    onTryAgain: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    GlassDialog(
        title = title,
        onDismiss = onDismiss,
        confirm = DialogButton(stringResource(R.string.open_settings)) {
            onDismiss()
            onOpenSettings()
        },
        cancel = if (onTryAgain != null) {
            DialogButton(stringResource(R.string.try_again), onClick = onTryAgain)
        } else {
            DialogButton(stringResource(R.string.cancel), onClick = onDismiss)
        },
    ) { Text(body) }
}
