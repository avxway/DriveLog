package com.drivelog.app.tracking

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real service with a simulated GPS, controlled through its notification. */
@RunWith(AndroidJUnit4::class)
class LocationTrackingServiceTest {

    @get:Rule
    val permissions: GrantPermissionRule = GrantPermissionRule.grant(
        *listOfNotNull(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
        ).toTypedArray(),
    )

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val container = (context.applicationContext as DriveLogApplication).container
    private val tracker = container.tripTracker
    private val locationManager = context.getSystemService(LocationManager::class.java)
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private var meters = 0.0

    @Before
    fun setUp() {
        shell("appops set ${context.packageName} android:mock_location allow")
        waitUntilBlocking { addTestProvider() }
        locationManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
        instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    @After
    fun tearDown() {
        tracker.stop()
        locationManager.removeTestProvider(LocationManager.GPS_PROVIDER)
    }

    @Test
    fun recordsInTheBackgroundAndIsControlledFromTheNotification() = runBlocking {
        val before = container.tripRepository.completedTrips.first().map { it.id }.toSet()
        tracker.start()
        waitUntil { state() != null && notification() != null }
        shell("input keyevent KEYCODE_HOME")

        // The service takes a moment to listen, and unlike a real GPS this one does not go on by itself.
        withTimeout(10_000) { while (state()?.currentSpeedMps == null) drive(seconds = 1, speed = 20f) }
        drive(seconds = 4, speed = 20f)
        waitUntil { state()!!.totals.distanceMeters > 70 }
        assertEquals(20f, state()!!.currentSpeedMps)
        waitUntil { "0.1 km" in text() && "72 km/h" in text() }

        press("Pause")
        waitUntil { state()?.status == TrackingStatus.PAUSED && title() == "Paused" }
        val paused = state()!!.totals
        drive(seconds = 2, speed = 20f)
        assertEquals(paused, state()!!.totals)

        press("Resume")
        waitUntil { state()?.status == TrackingStatus.RECORDING }
        drive(seconds = 3, speed = 20f)
        // Shows after three seconds.
        drive(seconds = 5, speed = 0f)
        waitUntil { state()?.status == TrackingStatus.AUTO_PAUSED && title() == "Auto-paused" }

        // Older versions of Android do not tell apps when a simulated provider is switched off.
        if (Build.VERSION.SDK_INT >= 29) {
            locationManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, false)
            waitUntil { state()?.isGpsEnabled == false }
            locationManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
            waitUntil { state()?.isGpsEnabled == true }
        }

        press("Stop")
        waitUntil { tracker.state.value == TrackingState.Idle && notification() == null }
        val trip = container.tripRepository.completedTrips.first().single { it.id !in before }
        assertTrue("distance ${trip.totalDistanceMeters}", trip.totalDistanceMeters in 70.0..150.0)
        assertTrue(container.tripRepository.getPoints(trip.id).size in 6..12)
        container.tripRepository.deleteTrip(trip.id)
    }

    @Test
    fun quickStopAndStartKeepsRecordingInTheForeground() = runBlocking {
        tracker.start()
        waitUntil { state() != null }
        val first = state()!!.tripId
        tracker.stop()
        tracker.start()
        waitUntil { state() != null && state()!!.tripId != first }
        delay(1_500)
        assertTrue(state() != null)
        assertTrue(notification()!!.flags and Notification.FLAG_FOREGROUND_SERVICE != 0)
    }

    private fun state() = tracker.state.value as? TrackingState.Active

    private fun notification() = notificationManager.activeNotifications
        .firstOrNull { it.id == TrackingNotification.ID }?.notification

    private fun title() = notification()?.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()

    private fun text() =
        notification()?.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()

    private fun press(label: String) =
        notification()!!.actions.single { it.title == label }.actionIntent.send()

    private suspend fun drive(seconds: Int, speed: Float) = repeat(seconds) {
        meters += speed
        locationManager.setTestProviderLocation(
            LocationManager.GPS_PROVIDER,
            Location(LocationManager.GPS_PROVIDER).also {
                it.latitude = 0.0
                it.longitude = meters / 111_319.49
                it.altitude = 100.0
                it.accuracy = 5f
                it.speed = speed
                it.bearing = 90f
                it.time = System.currentTimeMillis()
                it.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
        delay(1_000)
    }

    /** The app op that allows this takes a moment to apply. */
    @Suppress("DEPRECATION")
    private fun addTestProvider(): Boolean = try {
        locationManager.addTestProvider(
            LocationManager.GPS_PROVIDER,
            false, false, false, false, true, true, true,
            Criteria.POWER_LOW, Criteria.ACCURACY_FINE,
        )
        true
    } catch (e: SecurityException) {
        false
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).close()
    }

    private suspend fun waitUntil(condition: () -> Boolean) {
        withTimeoutOrNull(10_000) {
            while (!condition()) delay(50)
            true
        } ?: throw AssertionError("Stuck at ${tracker.state.value}, notification: ${title()} ${text()}")
    }

    private fun waitUntilBlocking(condition: () -> Boolean) = runBlocking { waitUntil(condition) }
}
