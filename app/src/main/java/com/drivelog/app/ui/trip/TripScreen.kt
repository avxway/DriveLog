package com.drivelog.app.ui.trip

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.transfer.ExportFormat
import com.drivelog.app.data.transfer.exportFileName
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.elevationLabel
import com.drivelog.app.format.formatDay
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.formatElevation
import com.drivelog.app.format.formatRupees
import com.drivelog.app.format.formatSpeed
import com.drivelog.app.format.formatTime
import com.drivelog.app.format.speedLabel
import com.drivelog.app.model.FuelRates
import com.drivelog.app.model.SpeedBand
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.ui.glass.BackButton
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.FloatingRowHeight
import com.drivelog.app.ui.glass.GlassBackground
import com.drivelog.app.ui.glass.GlassCard
import com.drivelog.app.ui.glass.GlassDialog
import com.drivelog.app.ui.glass.GlassIconButton
import com.drivelog.app.ui.glass.GlassMenu
import com.drivelog.app.ui.glass.GlassScene
import com.drivelog.app.ui.glass.PageFade
import com.drivelog.app.ui.glass.fadeAtTop
import com.drivelog.app.ui.glass.forPage
import java.time.Instant
import java.time.ZoneId

@Composable
fun TripScreen(
    viewModel: TripViewModel,
    unitSystem: UnitSystem,
    fuelRates: FuelRates?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnBack by rememberUpdatedState(onBack)
    LaunchedEffect(state) {
        if (state is TripState.Gone) currentOnBack()
    }

    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.exportResults.collect { worked ->
            val message = if (worked) R.string.export_done else R.string.file_not_saved
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    val loaded = state as? TripState.Loaded
    GlassScene(
        content = {
            GlassBackground()
            if (loaded != null) {
                // Trips from before the fuel settings were made count with today's.
                val fuelCost = (loaded.trip.fuelRates ?: fuelRates)?.costOf(loaded.trip.totalDistanceMeters)
                TripContent(loaded.trip, loaded.track, unitSystem, fuelCost, contentPadding)
            }
        },
    ) {
        BackButton(onBack, contentPadding)
        if (loaded != null) {
            Row(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(contentPadding.forPage(contentPadding.calculateTopPadding() + 8.dp)),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { TripActions(loaded.trip, viewModel) }
        }
    }
}

@Composable
private fun TripActions(trip: Trip, viewModel: TripViewModel) {
    var isEditing by rememberSaveable { mutableStateOf(false) }
    var isDeleting by rememberSaveable { mutableStateOf(false) }

    GlassIconButton(R.drawable.ic_edit, R.string.edit, onClick = { isEditing = true })
    ExportButton(trip, viewModel)
    GlassIconButton(R.drawable.ic_delete, R.string.delete, onClick = { isDeleting = true })

    if (isEditing) {
        EditTripDialog(
            trip = trip,
            onSave = viewModel::updateDetails,
            onSavePlaces = viewModel::updatePlaces,
            onClose = { isEditing = false },
        )
    }
    if (isDeleting) {
        GlassDialog(
            title = stringResource(R.string.delete_title),
            onDismiss = { isDeleting = false },
            confirm = DialogButton(stringResource(R.string.delete)) {
                isDeleting = false
                viewModel.delete()
            },
            cancel = DialogButton(stringResource(R.string.cancel)) { isDeleting = false },
            isDestructive = true,
        ) { Text(stringResource(R.string.delete_body)) }
    }
}

@Composable
private fun ExportButton(trip: Trip, viewModel: TripViewModel) {
    var isMenuOpen by remember { mutableStateOf(false) }
    val currentTrip by rememberUpdatedState(trip)
    val context = LocalContext.current

    val launchers = ExportFormat.entries.associateWith { format ->
        rememberLauncherForActivityResult(CreateDocument(format.mimeType)) { target ->
            if (target != null) viewModel.export(currentTrip, format, target)
        }
    }
    Box {
        GlassIconButton(R.drawable.ic_export, R.string.export, onClick = { isMenuOpen = true })
        GlassMenu(isMenuOpen, onDismiss = { isMenuOpen = false }) {
            launchers.forEach { (format, launcher) ->
                DropdownMenuItem(
                    text = { Text(stringResource(format.label)) },
                    onClick = {
                        isMenuOpen = false
                        try {
                            launcher.launch(exportFileName(trip, format))
                        } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, R.string.no_file_app, Toast.LENGTH_LONG).show()
                        }
                    },
                )
            }
        }
    }
}

@get:StringRes
private val ExportFormat.label: Int
    get() = when (this) {
        ExportFormat.GPX -> R.string.export_gpx
        ExportFormat.GEOJSON -> R.string.export_geojson
    }

/** The map stays in place while the details scroll, so dragging never does the wrong one. */
@Composable
private fun TripContent(
    trip: Trip,
    track: TripTrack,
    unitSystem: UnitSystem,
    fuelCost: Double?,
    contentPadding: PaddingValues,
) {
    // Buttons float above whatever is at the top.
    val top = contentPadding.calculateTopPadding() + FloatingRowHeight
    if (track.segments.isEmpty()) {
        TripDetails(trip, track, unitSystem, fuelCost, contentPadding.forPage(top))
        return
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val isWide = maxWidth > maxHeight
        val map: @Composable (Modifier) -> Unit = { modifier ->
            RouteMap(track.segments, topPadding = top, modifier.fillMaxWidth())
        }
        if (isWide) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    map(Modifier.weight(1f))
                    SpeedLegend(unitSystem, contentPadding.forPage(top = 8.dp))
                }
                // The buttons at the end float above this half.
                TripDetails(trip, track, unitSystem, fuelCost, contentPadding.forPage(top), Modifier.weight(1f))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                map(Modifier.weight(0.45f))
                SpeedLegend(unitSystem, PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 4.dp))
                TripDetails(
                    trip,
                    track,
                    unitSystem,
                    fuelCost,
                    contentPadding.forPage(top = PageFade),
                    Modifier.weight(0.55f).fadeAtTop(),
                )
            }
        }
    }
}

@Composable
private fun SpeedLegend(unitSystem: UnitSystem, padding: PaddingValues) {
    val medium = unitSystem.formatSpeed(SpeedBand.MEDIUM_FROM_MPS)
    val fast = unitSystem.formatSpeed(SpeedBand.FAST_ABOVE_MPS)
    FlowRow(
        modifier = Modifier.padding(padding),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LegendItem(SpeedBand.SLOW, "< $medium")
        LegendItem(SpeedBand.MEDIUM, "$medium–$fast")
        LegendItem(SpeedBand.FAST, "> $fast " + stringResource(unitSystem.speedLabel))
    }
}

@Composable
private fun LegendItem(band: SpeedBand, text: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Outlined like the route on the map. Yellow would be hard to see on a light theme without it.
        Surface(
            Modifier.size(12.dp),
            shape = CircleShape,
            color = band.color,
            border = BorderStroke(1.dp, Color.Black),
        ) {}
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun TripDetails(
    trip: Trip,
    track: TripTrack,
    unitSystem: UnitSystem,
    fuelCost: Double?,
    padding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Description(trip)
        GlassCard { Metrics(trip, unitSystem, fuelCost) }
        track.speed?.let { series ->
            TimeChart(
                title = chartTitle(R.string.speed, unitSystem.speedLabel),
                unit = stringResource(unitSystem.speedLabel),
                series = series,
                color = MaterialTheme.colorScheme.primary,
                startAtZero = true,
                toDisplay = unitSystem::speedFromMps,
            )
        }
        track.altitude?.let { series ->
            TimeChart(
                title = chartTitle(R.string.elevation, unitSystem.elevationLabel),
                unit = stringResource(unitSystem.elevationLabel),
                series = series,
                color = MaterialTheme.colorScheme.tertiary,
                startAtZero = false,
                toDisplay = { unitSystem.elevationFromMeters(it.toDouble()) },
            )
        }
    }
}

@Composable
private fun chartTitle(@StringRes name: Int, @StringRes unit: Int) =
    stringResource(name) + " (" + stringResource(unit) + ")"

@Composable
private fun Description(trip: Trip) {
    val day = remember(trip.startTimeMillis) {
        formatDay(Instant.ofEpochMilli(trip.startTimeMillis).atZone(ZoneId.systemDefault()).toLocalDate())
    }
    val end = trip.endTimeMillis?.let { " – " + formatTime(it) }.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = trip.title,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        trip.route?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
        Text(day, style = MaterialTheme.typography.titleMedium)
        Text(
            text = listOfNotNull(formatTime(trip.startTimeMillis) + end, trip.tag)
                .joinToString("  ·  "),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        trip.notes?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
private fun Metrics(trip: Trip, unitSystem: UnitSystem, fuelCost: Double?) {
    val distanceUnit = stringResource(unitSystem.distanceLabel)
    val speedUnit = stringResource(unitSystem.speedLabel)
    val elevationUnit = stringResource(unitSystem.elevationLabel)
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        maxItemsInEachRow = 3,
    ) {
        // Large text gets fewer columns.
        val minWidth = with(LocalDensity.current) { 78.sp.toDp() }
        val cell = Modifier.weight(1f).widthIn(min = minWidth)
        Metric(R.string.distance, unitSystem.formatDistance(trip.totalDistanceMeters) + " " + distanceUnit, cell)
        Metric(R.string.elapsed_time, formatDuration(trip.elapsedDurationMillis), cell)
        Metric(R.string.moving_time, formatDuration(trip.movingDurationMillis), cell)
        Metric(R.string.average_speed, unitSystem.formatSpeed(trip.avgSpeedMps) + " " + speedUnit, cell)
        Metric(R.string.max_speed, unitSystem.formatSpeed(trip.maxSpeedMps) + " " + speedUnit, cell)
        Metric(
            R.string.elevation_gain,
            unitSystem.formatElevation(trip.elevationGainMeters) + " " + elevationUnit,
            cell,
        )
        if (fuelCost != null) Metric(R.string.fuel_cost, formatRupees(fuelCost), cell)
    }
}

@Composable
private fun Metric(@StringRes label: Int, value: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val style = MaterialTheme.typography.titleLarge
        Text(
            text = value,
            style = style,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(maxFontSize = style.fontSize),
        )
    }
}
