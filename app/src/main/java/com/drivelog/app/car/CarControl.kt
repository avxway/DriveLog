package com.drivelog.app.car

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.drivelog.app.R
import com.drivelog.app.controls.TripActionActivity
import com.drivelog.app.data.settings.SettingsRepository
import com.drivelog.app.model.Car
import com.drivelog.app.tracking.TripTracker

/** Everything that [CarTrips] and Settings need from Android. */
class CarControl(
    private val context: Context,
    private val tracker: TripTracker,
    private val settingsRepository: SettingsRepository,
) : CarTrips.Actions {

    private val notifications = context.getSystemService(NotificationManager::class.java)

    /** Android 12 and later show no devices, and report no connections, without this. */
    val canSeeDevices: Boolean
        get() = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || isGranted(Manifest.permission.BLUETOOTH_CONNECT)

    /** Whether a trip can start while the app is closed. Before Android 10 the normal permission was enough. */
    val canStartAlone: Boolean
        get() = isGranted(Manifest.permission.ACCESS_FINE_LOCATION) &&
            (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
                isGranted(Manifest.permission.ACCESS_BACKGROUND_LOCATION))

    /** Everything that the phone has been paired with. Empty while Bluetooth is off. */
    fun pairedDevices(): List<Car> = try {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        adapter?.bondedDevices.orEmpty()
            .map { Car(it.address, it.name ?: it.address) }
            .sortedBy { it.name.lowercase() }
    } catch (_: SecurityException) {
        emptyList()
    }

    /** Turns starting and stopping with [car] on, or off with null. */
    suspend fun choose(car: Car?) {
        settingsRepository.setCar(car)
        if (car == null) hideReminder()
        // Off, so that other devices do not wake the app up.
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, CarReceiver::class.java),
            if (car != null) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
            },
            PackageManager.DONT_KILL_APP,
        )
    }

    override fun start(): Boolean {
        if (!canStartAlone || !tracker.isGpsEnabled) return false
        return try {
            tracker.start()
            true
        } catch (e: IllegalStateException) {
            Log.w("CarControl", "Not allowed to start from the background", e)
            false
        }
    }

    override fun stop() = tracker.stop()

    override fun showReminder(car: Car) {
        notifications.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.settings_car),
                // Shows on top of other apps, because it is only of use right now.
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        notifications.notify(
            NOTIFICATION_ID,
            NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_record)
                .setContentTitle(context.getString(R.string.car_connected, car.name))
                .setContentText(context.getString(R.string.car_connected_detail))
                .setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        TripActionActivity.start(context),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setTimeoutAfter(REMINDER_MILLIS)
                .build(),
        )
    }

    override fun hideReminder() = notifications.cancel(NOTIFICATION_ID)

    private fun isGranted(permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val CHANNEL_ID = "car"
        const val NOTIFICATION_ID = 2
        const val REMINDER_MILLIS = 15 * 60_000L
    }
}
