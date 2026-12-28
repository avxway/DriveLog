package com.drivelog.app.ui.settings

import android.Manifest

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

import androidx.lifecycle.compose.LifecycleResumeEffect
import com.drivelog.app.R
import com.drivelog.app.car.CarControl
import com.drivelog.app.model.Car
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassDialog
import com.drivelog.app.ui.glass.GlassSwitch

private enum class Step { CHOOSE_CAR, NO_BLUETOOTH_PERMISSION, EXPLAIN_LOCATION }

/**
 * Turns on starting trips with the car. Asks for the permission to see paired devices, then for the car, and last
 * for the location "all the time", which can be refused: then a notification asks to start the trip.
 */
@Composable
fun CarRows(car: Car?, control: CarControl, onChoose: (Car?) -> Unit) {
    val context = LocalContext.current
    var step by rememberSaveable { mutableStateOf<Step?>(null) }
    var askedAt by rememberSaveable { mutableLongStateOf(0) }

    // The user can change this in the system settings and come back.
    var canStartAlone by remember { mutableStateOf(control.canStartAlone) }
    LifecycleResumeEffect(control) {
        canStartAlone = control.canStartAlone
        onPauseOrDispose {}
    }

    val bluetoothRequest = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        step = if (control.canSeeDevices) Step.CHOOSE_CAR else Step.NO_BLUETOOTH_PERMISSION
    }
    val alwaysRequest = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        canStartAlone = control.canStartAlone
        // Once refused for good, Android ignores the request.
        val isUnseen = SystemClock.elapsedRealtime() - askedAt < UNSEEN_MILLIS
        if (!canStartAlone && isUnseen) context.openAppSettings()
    }
    val basicRequest = rememberLauncherForActivityResult(RequestMultiplePermissions()) {
        canStartAlone = control.canStartAlone
        if (!canStartAlone) step = Step.EXPLAIN_LOCATION
    }

    fun chooseCar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !control.canSeeDevices) {
            bluetoothRequest.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT))
        } else {
            step = Step.CHOOSE_CAR
        }
    }

    SettingRow(
        title = R.string.car_start,
        detail = stringResource(R.string.car_start_detail),
        modifier = Modifier.toggleable(
            value = car != null,
            role = Role.Switch,
            onValueChange = { isOn -> if (isOn) chooseCar() else onChoose(null) },
        ),
    ) { GlassSwitch(car != null) }
    if (car != null) {
        Divider()
        SettingAction(R.string.car, car.name, onClick = ::chooseCar)
        Divider()
        if (canStartAlone) {
            SettingRow(R.string.car_mode_alone, R.string.car_mode_alone_detail)
        } else {
            SettingAction(R.string.car_mode_tap, R.string.car_mode_tap_detail) { step = Step.EXPLAIN_LOCATION }
        }
    }

    when (step) {
        Step.CHOOSE_CAR -> ChooseCarDialog(
            // Bluetooth may have been turned on since the dialog was last open.
            devices = remember { control.pairedDevices() },
            current = car,
            onChoose = {
                step = null
                onChoose(it)
                // The normal location permission must come first, and the notification needs its own.
                basicRequest.launch(basicPermissions)
            },
            onOpenBluetooth = {
                step = null
                context.open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            },
            onDismiss = { step = null },
        )

        Step.NO_BLUETOOTH_PERMISSION -> GlassDialog(
            title = stringResource(R.string.car_bluetooth_title),
            onDismiss = { step = null },
            confirm = DialogButton(stringResource(R.string.open_settings)) {
                step = null
                context.openAppSettings()
            },
            cancel = DialogButton(stringResource(R.string.cancel)) { step = null },
        ) { Text(stringResource(R.string.car_bluetooth_body)) }

        Step.EXPLAIN_LOCATION -> GlassDialog(
            title = stringResource(R.string.car_location_title),
            onDismiss = { step = null },
            confirm = DialogButton(stringResource(R.string.car_location_continue)) {
                step = null
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    askedAt = SystemClock.elapsedRealtime()
                    alwaysRequest.launch(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION))
                } else {
                    context.openAppSettings()
                }
            },
            cancel = DialogButton(stringResource(R.string.car_location_refuse)) { step = null },
        ) { Text(stringResource(R.string.car_location_body)) }

        null -> Unit
    }
}

@Composable
private fun ChooseCarDialog(
    devices: List<Car>,
    current: Car?,
    onChoose: (Car) -> Unit,
    onOpenBluetooth: () -> Unit,
    onDismiss: () -> Unit,
) {
    GlassDialog(
        title = stringResource(R.string.car_choose),
        onDismiss = onDismiss,
        confirm = DialogButton(stringResource(R.string.car_open_bluetooth), onClick = onOpenBluetooth),
        cancel = DialogButton(stringResource(R.string.cancel), onClick = onDismiss),
    ) {
        if (devices.isEmpty()) {
            Text(stringResource(R.string.car_none))
        } else {
            Column(Modifier.selectableGroup()) {
                devices.forEach { device ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = device.address == current?.address,
                                role = Role.RadioButton,
                                onClick = { onChoose(device) },
                            )
                            .heightIn(min = 52.dp)
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(device.name, Modifier.weight(1f))
                        if (device.address == current?.address) SelectedMark()
                    }
                }
            }
        }
    }
}

private val basicPermissions = buildList {
    add(Manifest.permission.ACCESS_FINE_LOCATION)
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

/** Nobody answers a question faster than this, so Android has not asked it. */
private const val UNSEEN_MILLIS = 400L

private fun Context.openAppSettings() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

private fun Context.open(intent: Intent) {
    // A few devices leave out some settings screens.
    runCatching { startActivity(intent) }
}
