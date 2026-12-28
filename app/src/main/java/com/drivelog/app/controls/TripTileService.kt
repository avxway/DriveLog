package com.drivelog.app.controls

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.drivelog.app.DriveLogApplication
import com.drivelog.app.R
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.statusLabel
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.tracking.TrackingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** The Quick Settings tile. A tap starts a trip or, during one, offers Pause and Stop. */
class TripTileService : TileService() {

    private val container get() = (application as DriveLogApplication).container
    private var scope: CoroutineScope? = null

    /** Called whenever the tile comes into view. Until it goes away, it follows the recording live. */
    override fun onStartListening() {
        scope?.cancel()
        scope = MainScope().also {
            it.launch {
                combine(container.tripTracker.state, container.settingsRepository.unitSystem, ::Pair)
                    .collect { (state, units) -> show(state, units) }
            }
        }
    }

    override fun onStopListening() {
        scope?.cancel()
        scope = null
    }

    override fun onDestroy() {
        scope?.cancel()
        super.onDestroy()
    }

    private fun show(state: TrackingState, units: UnitSystem) {
        // Null if the tile was removed just now.
        val tile = qsTile ?: return
        val detail = when (state) {
            TrackingState.Idle -> getString(R.string.tile_start)
            // There is only room for one of the two.
            is TrackingState.Active -> if (state.statusLabel == R.string.status_recording) {
                units.formatDistance(state.totals.distanceMeters) + " " + getString(units.distanceLabel)
            } else {
                getString(state.statusLabel)
            }
        }
        tile.state = if (state is TrackingState.Active) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.label = getString(R.string.app_name)
            tile.subtitle = detail
        } else {
            tile.label = detail
        }
        tile.contentDescription = getString(R.string.app_name) + ", " + detail
        tile.updateTile()
    }

    override fun onClick() {
        val intent = if (container.tripTracker.state.value == TrackingState.Idle) {
            TripActionActivity.start(this)
        } else {
            TripActionActivity.showControls(this)
        }
        if (isLocked) unlockAndRun { open(intent) } else open(intent)
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
