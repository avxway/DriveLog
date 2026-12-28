package com.drivelog.app.controls

import android.Manifest
import android.app.NotificationManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Rect
import android.location.Criteria
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.MainActivity
import com.drivelog.app.tracking.TrackingNotification
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Puts the real widget on a home screen of its own and checks that it always agrees with the recording. */
@RunWith(AndroidJUnit4::class)
class TripWidgetTest {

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
    private lateinit var host: AppWidgetHost
    private lateinit var widget: AppWidgetHostView
    private var widgetId = 0
    private var meters = 0.0

    @Before
    fun setUp() {
        shell("appops set ${context.packageName} android:mock_location allow")
        waitUntil { addTestProvider() }
        locationManager.setTestProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shell("appwidget grantbind --package ${context.packageName} --user 0")

        val manager = AppWidgetManager.getInstance(context)
        host = AppWidgetHost(context, HOST_ID)
        widgetId = host.allocateAppWidgetId()
        val provider = ComponentName(context, TripWidgetReceiver::class.java)
        waitUntil { manager.bindAppWidgetIdIfAllowed(widgetId, provider) }
        instrumentation.runOnMainSync {
            widget = host.createView(context, widgetId, manager.getAppWidgetInfo(widgetId))
            host.startListening()
        }
    }

    @After
    fun tearDown() {
        tracker.stop()
        instrumentation.runOnMainSync { host.stopListening() }
        host.deleteAppWidgetId(widgetId)
        locationManager.removeTestProvider(LocationManager.GPS_PROVIDER)
    }

    @Test
    fun followsTheRecordingAndControlsIt() = runBlocking {
        waitUntil { "Start" in texts() }
        // Otherwise the start below finishes a trip that an earlier run has left open, as a second new one.
        tracker.finishInterruptedTrip()
        val before = container.tripRepository.completedTrips.first().map { it.id }.toSet()

        // Started from the app, which is then left.
        instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        tracker.start()
        waitUntil { state() != null }
        shell("input keyevent KEYCODE_HOME")
        waitUntil { "Pause" in texts() && "Stop" in texts() && "Start" !in texts() }

        drive(seconds = 6, speed = 25f)
        waitUntil { "Recording" in texts() && "0.1 km" in texts() && "90 km/h" in texts() }
        assertTimerRunsWithTheTrip()
        assertNothingOverlaps()

        // A finger on a button must not miss it because the numbers change.
        val button = onMain { button("Pause") }
        drive(seconds = 5, speed = 30f)
        waitUntil { "0.3 km" in texts() && "108 km/h" in texts() }
        assertSame(button, onMain { button("Pause") })

        press("Pause")
        waitUntil { state()?.status == TrackingStatus.PAUSED }
        waitUntil { "Resume" in texts() && "Paused" in texts() && "Pause" !in texts() && "108 km/h" !in texts() }
        waitUntil { "Resume" in notificationButtons() }
        val shown = timer().text.toString()
        delay(1_500)
        assertEquals("the timer stands still during a pause", shown, timer().text.toString())

        // The notification resumes, and the widget follows.
        notification()!!.actions.single { it.title == "Resume" }.actionIntent.send()
        waitUntil { state()?.status != TrackingStatus.PAUSED && "Pause" in texts() }
        assertTimerRunsWithTheTrip()

        press("Stop")
        waitUntil { tracker.state.value == TrackingState.Idle && notification() == null }
        waitUntil { "Start" in texts() && "Stop" !in texts() }
        val trip = container.tripRepository.completedTrips.first().single { it.id !in before }
        assertTrue("distance ${trip.totalDistanceMeters}", trip.totalDistanceMeters > 100)
        container.tripRepository.deleteTrip(trip.id)
    }

    private fun assertTimerRunsWithTheTrip() {
        val timer = timer()
        val offset = timer.base - state()!!.timerBase
        assertTrue("the timer is off by $offset ms", abs(offset) < 50)
    }

    /** At about the smallest size that the widget can have. */
    private fun assertNothingOverlaps() = instrumentation.runOnMainSync {
        val density = context.resources.displayMetrics.density
        val width = (220 * density).toInt()
        val height = (130 * density).toInt()
        widget.measure(
            View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
        )
        widget.layout(0, 0, width, height)
        val places = views().filterIsInstance<TextView>().associate { view ->
            view.text.toString() to Rect(0, 0, view.width, view.height)
                .also { widget.offsetDescendantRectToMyCoords(view, it) }
        }
        places.forEach { (text, place) ->
            assertTrue("$text is at $place", !place.isEmpty && Rect(0, 0, width, height).contains(place))
            places.filterKeys { it != text }.forEach { (other, otherPlace) ->
                assertFalse("$text covers $other", Rect.intersects(place, otherPlace))
            }
        }
    }

    private fun state() = tracker.state.value as? TrackingState.Active

    private fun notification() = notificationManager.activeNotifications
        .firstOrNull { it.id == TrackingNotification.ID }?.notification

    private fun notificationButtons() = notification()?.actions.orEmpty().map { it.title.toString() }

    private fun views(): List<View> {
        fun all(view: View): List<View> =
            listOf(view) + ((view as? ViewGroup)?.let { (0 until it.childCount).flatMap { i -> all(it.getChildAt(i)) } }.orEmpty())
        return all(widget).filter { it.visibility == View.VISIBLE }
    }

    private fun texts(): List<String> = views().filterIsInstance<TextView>().map { it.text.toString() }

    /** On the main thread, where the widget is never half redrawn. */
    private fun timer() = onMain { views().filterIsInstance<Chronometer>().single() }

    private fun press(label: String) = instrumentation.runOnMainSync {
        button(label).performClick()
    }

    private fun button(label: String): View {
        val text = views().single { it is TextView && it.text.toString() == label }
        return generateSequence(text) { it.parent as? View }.first { it.hasOnClickListeners() }
    }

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
                it.time = System.currentTimeMillis()
                it.elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
        delay(1_000)
    }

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

    /** Waits for the command to finish. */
    private fun shell(command: String) {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    private fun waitUntil(condition: () -> Boolean) = runBlocking {
        withTimeoutOrNull(15_000) {
            while (!onMain(condition)) delay(100)
            true
        } ?: throw AssertionError("Stuck at ${tracker.state.value}, widget: ${onMain(::texts)}")
    }

    private fun <T> onMain(block: () -> T): T {
        var result: Result<T>? = null
        instrumentation.runOnMainSync { result = runCatching(block) }
        return result!!.getOrThrow()
    }

    private companion object {
        const val HOST_ID = 4711
    }
}
