package com.drivelog.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
import com.drivelog.app.data.db.Trip
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDay
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.formatSpeed
import com.drivelog.app.format.formatTime
import com.drivelog.app.format.speedLabel
import com.drivelog.app.model.RouteOutline
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.ui.glass.EmptyState
import com.drivelog.app.ui.glass.GlassCard
import com.drivelog.app.ui.glass.PageFade
import com.drivelog.app.ui.glass.PageTitle
import com.drivelog.app.ui.glass.drawRoad
import com.drivelog.app.ui.glass.fadeAtTop
import com.drivelog.app.ui.glass.forPage
import com.drivelog.app.ui.glass.raisedGlass
import java.time.LocalDate

@Composable
fun HistoryScreen(
    viewModel: HistoryViewModel,
    unitSystem: UnitSystem,
    contentPadding: PaddingValues,
    onOpenTrip: (tripId: Long) -> Unit,
) {
    val tripsByDay by viewModel.tripsByDay.collectAsStateWithLifecycle()
    val days = tripsByDay ?: return
    if (days.isEmpty()) {
        NoTrips(contentPadding)
        return
    }
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding())
            .fadeAtTop(),
        contentPadding = contentPadding.forPage(top = 0.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The list stays at its first item, so new trips appear below this and not above the screen.
        item(key = "title", contentType = "title") {
            PageTitle(R.string.tab_history, Modifier.padding(top = PageFade))
        }
        days.forEach { (day, trips) ->
            stickyHeader(key = "day $day", contentType = "day") { DayHeader(day) }
            items(trips, key = { it.id }, contentType = { "trip" }) { trip ->
                val outline by produceState(viewModel.loadedOutline(trip.id), trip.id) {
                    value = viewModel.outline(trip.id)
                }
                TripCard(trip, outline, unitSystem, onClick = { onOpenTrip(trip.id) })
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate) {
    // Cards scroll behind it.
    Text(
        text = formatDay(day),
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier
            .padding(top = PageFade, bottom = 4.dp)
            .raisedGlass(CircleShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .semantics { heading() },
    )
}

@Composable
private fun TripCard(trip: Trip, outline: RouteOutline?, unitSystem: UnitSystem, onClick: () -> Unit) {
    GlassCard(onClick = onClick) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                // Large text needs the room.
                if (LocalDensity.current.fontScale <= 1.3f) RouteThumbnail(outline)
                TripHeadline(trip, unitSystem)
            }
            val details = listOfNotNull(
                formatTime(trip.startTimeMillis),
                formatDuration(trip.elapsedDurationMillis),
                stringResource(
                    R.string.average_short,
                    unitSystem.formatSpeed(trip.avgSpeedMps),
                    stringResource(unitSystem.speedLabel),
                ),
                trip.tag,
            )
            Text(
                text = details.joinToString("  ·  "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun TripHeadline(trip: Trip, unitSystem: UnitSystem) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = trip.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = unitSystem.formatDistance(trip.totalDistanceMeters) + " " +
                    stringResource(unitSystem.distanceLabel),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        trip.route?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NoTrips(contentPadding: PaddingValues) {
    EmptyState(R.string.history_empty_title, R.string.history_empty_body, contentPadding) { line, accent ->
        drawRoad(line, accent)
    }
}
