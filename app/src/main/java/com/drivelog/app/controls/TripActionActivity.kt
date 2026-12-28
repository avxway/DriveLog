package com.drivelog.app.controls

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.R
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.statusLabel
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassDialog
import com.drivelog.app.ui.record.canRecord
import com.drivelog.app.ui.record.rememberStartAction
import com.drivelog.app.ui.theme.DriveLogTheme
import com.drivelog.app.ui.theme.look
import kotlinx.coroutines.flow.combine

/**
 * A see-through screen behind the widget and the Quick Settings tile. It starts or resumes a trip and closes
 * again, usually before anyone sees it.
 *
 * Android only lets an app use the location if recording starts while the app is on screen, and only a screen
 * can ask for a permission that is still missing. This one does both without opening the whole app.
 */
class TripActionActivity : ComponentActivity() {

    private val container get() = (application as DriveLogApplication).container
    private val tracker get() = container.tripTracker

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val action = intent.action
        if (action != ACTION_SHOW_CONTROLS && canRecord(this, tracker.isGpsEnabled)) {
            perform(action)
            return
        }
        setContent {
            val appearance by remember {
                combine(container.settingsRepository.theme, container.settingsRepository.unitSystem, ::Pair)
            }.collectAsStateWithLifecycle(null)
            appearance?.let { (theme, units) ->
                DriveLogTheme(theme.look(isSystemInDarkTheme())) {
                    if (action == ACTION_SHOW_CONTROLS) Controls(units) else AskFirst(action)
                }
            }
        }
    }

    private fun perform(action: String?) {
        when (action) {
            ACTION_START -> tracker.start()
            ACTION_RESUME -> tracker.resume()
        }
        finish()
    }

    @Composable
    private fun AskFirst(action: String?) {
        val start = rememberStartAction(
            isGpsEnabled = tracker::isGpsEnabled,
            onReady = { perform(action) },
            onGiveUp = ::finish,
        )
        // Not again after a rotation, while Android's own dialog is still open.
        var hasAsked by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!hasAsked) {
                hasAsked = true
                start()
            }
        }
    }

    @Composable
    private fun Controls(units: UnitSystem) {
        val state by tracker.state.collectAsStateWithLifecycle()
        val trip = state as? TrackingState.Active
        if (trip == null) {
            // Ended meanwhile, for example with the button in the notification.
            LaunchedEffect(Unit) { finish() }
            return
        }
        val isPaused = trip.status == TrackingStatus.PAUSED
        GlassDialog(
            title = stringResource(trip.statusLabel),
            onDismiss = ::finish,
            confirm = DialogButton(stringResource(R.string.stop)) {
                tracker.stop()
                finish()
            },
            cancel = DialogButton(stringResource(if (isPaused) R.string.resume else R.string.pause)) {
                if (isPaused) tracker.resume() else tracker.pause()
                finish()
            },
            isDestructive = true,
        ) {
            Text(
                text = units.formatDistance(trip.totals.distanceMeters) + " " +
                    stringResource(units.distanceLabel) + "  ·  " + formatDuration(trip.totals.elapsedMillis),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
    }

    companion object {
        private const val ACTION_START = "com.drivelog.app.action.SHOW_START"
        private const val ACTION_RESUME = "com.drivelog.app.action.SHOW_RESUME"
        private const val ACTION_SHOW_CONTROLS = "com.drivelog.app.action.SHOW_CONTROLS"

        fun start(context: Context) = intent(context, ACTION_START)

        fun resume(context: Context) = intent(context, ACTION_RESUME)

        /** Offers Pause or Resume, and Stop. */
        fun showControls(context: Context) = intent(context, ACTION_SHOW_CONTROLS)

        private fun intent(context: Context, action: String) =
            Intent(context, TripActionActivity::class.java)
                .setAction(action)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    }
}
