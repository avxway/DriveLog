package com.drivelog.app.ui.record

import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.formatSpeed
import com.drivelog.app.format.speedLabel
import com.drivelog.app.format.statusLabel
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.tracking.GpsSignal
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import com.drivelog.app.tracking.TripTotals
import com.drivelog.app.ui.glass.DialogButton
import com.drivelog.app.ui.glass.GlassButton
import com.drivelog.app.ui.glass.GlassDialog
import com.drivelog.app.ui.glass.LimitedFontScale
import com.drivelog.app.ui.glass.flatGlass
import com.drivelog.app.ui.glass.forPage

@Composable
fun RecordScreen(viewModel: RecordViewModel, unitSystem: UnitSystem, contentPadding: PaddingValues) {
    val state by viewModel.trackingState.collectAsStateWithLifecycle()
    val keepScreenOn by viewModel.keepScreenOn.collectAsStateWithLifecycle()
    // Starts again when the permission dialog closes, which only pauses the screen.
    val gpsSignal by viewModel.gpsSignal
        .collectAsStateWithLifecycle(initialValue = null, minActiveState = Lifecycle.State.RESUMED)
    val onStart = rememberStartAction(viewModel::isGpsEnabled, viewModel::start)

    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.saveFailures.collect {
            Toast.makeText(context, R.string.trip_not_saved, Toast.LENGTH_LONG).show()
        }
    }

    val active = state as? TrackingState.Active
    val isRecording = active != null && active.status != TrackingStatus.PAUSED

    // Everything here is large already. Growing it further would leave no room for the speed.
    LimitedFontScale(1.3f) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .then(if (isRecording && keepScreenOn) Modifier.keepScreenOn() else Modifier)
                .padding(contentPadding.forPage(contentPadding.calculateTopPadding() + 12.dp)),
        ) {
            val panel = Modifier.flatGlass(RoundedCornerShape(36.dp)).padding(16.dp)
            val controls: @Composable () -> Unit = {
                Controls(active, onStart, viewModel::pause, viewModel::resume, viewModel::stop)
            }
            val totals = active?.totals ?: TripTotals()
            if (maxWidth > maxHeight) {
                Row(
                    Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Speedometer(active, gpsSignal, unitSystem, Modifier.weight(1f).fillMaxHeight().then(panel))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Metrics(totals, unitSystem, Modifier.weight(1f, fill = false).then(panel))
                        controls()
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Speedometer(active, gpsSignal, unitSystem, Modifier.weight(1f).fillMaxWidth().then(panel))
                    Metrics(totals, unitSystem, panel)
                    controls()
                }
            }
        }
    }
}

@Composable
private fun Speedometer(
    active: TrackingState.Active?,
    gpsSignal: GpsSignal?,
    unitSystem: UnitSystem,
    modifier: Modifier = Modifier,
) {
    val speed = if (active == null) 0f else active.currentSpeedMps
    Column(
        modifier.semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StatusLine(active, gpsSignal)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.weight(1f, fill = false).aspectRatio(ARC_RATIO)) {
            SpeedArc(speed ?: 0f, unitSystem, Modifier.matchParentSize())
            // As large as fits between the ends of the arc.
            Box(
                Modifier.fillMaxWidth(0.8f).fillMaxHeight(0.78f).align(BiasAlignment(0f, 0.9f)),
                contentAlignment = Alignment.Center,
            ) { SpeedNumber(speed, unitSystem) }
            Text(
                text = stringResource(unitSystem.speedLabel),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun SpeedNumber(speed: Float?, unitSystem: UnitSystem) {
    // Sized to the screen, not to the system font size: it is as large as it can be already.
    val density = LocalDensity.current
    Text(
        text = speed?.let(unitSystem::formatSpeed) ?: stringResource(R.string.no_speed),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        autoSize = with(density) {
            TextAutoSize.StepBased(
                minFontSize = 48.dp.toSp(),
                maxFontSize = 240.dp.toSp(),
                stepSize = 4.dp.toSp(),
            )
        },
    )
}

@Composable
private fun StatusLine(active: TrackingState.Active?, gpsSignal: GpsSignal?) {
    val colors = MaterialTheme.colorScheme
    val text = active?.statusLabel ?: when (gpsSignal) {
        GpsSignal.OFF -> R.string.gps_off
        GpsSignal.SEARCHING -> R.string.gps_searching
        GpsSignal.READY -> R.string.gps_ready
        null -> R.string.ready_to_record
    }
    val color = when (text) {
        R.string.ready_to_record -> colors.onSurfaceVariant
        R.string.gps_off -> colors.error
        R.string.status_recording, R.string.gps_ready -> colors.primary
        else -> colors.tertiary
    }
    Text(stringResource(text), style = MaterialTheme.typography.titleLarge, color = color)
}

@Composable
private fun Metrics(totals: TripTotals, unitSystem: UnitSystem, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Metric(
            stringResource(unitSystem.distanceLabel),
            unitSystem.formatDistance(totals.distanceMeters),
            Modifier.weight(1f),
        )
        Metric(
            stringResource(R.string.elapsed_time),
            formatDuration(totals.elapsedMillis),
            Modifier.weight(1f),
        )
        Metric(
            stringResource(R.string.moving_time),
            formatDuration(totals.movingMillis),
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun Metric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier.semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val style = MaterialTheme.typography.headlineMedium
        val labelStyle = MaterialTheme.typography.labelLarge
        Text(
            text = value,
            style = style,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(maxFontSize = style.fontSize),
        )
        Text(
            text = label,
            style = labelStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = labelStyle.fontSize),
        )
    }
}

@Composable
private fun Controls(
    active: TrackingState.Active?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    var isConfirmingStop by rememberSaveable { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme

    // The new buttons work from the first moment. Without animations in the system settings, they change at once.
    AnimatedContent(
        targetState = active?.let { it.status == TrackingStatus.PAUSED },
        transitionSpec = {
            fadeIn(tween(180)) + scaleIn(tween(220), initialScale = 0.94f) togetherWith fadeOut(tween(120))
        },
        label = "controls",
    ) { isPaused ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val button = Modifier.weight(1f)
            val green = colors.primary.copy(alpha = 0.88f)
            when (isPaused) {
                null -> BigButton(R.string.start, R.drawable.ic_play, green, colors.onPrimary, onStart, button)
                true -> BigButton(R.string.resume, R.drawable.ic_play, green, colors.onPrimary, onResume, button)
                false -> BigButton(
                    R.string.pause,
                    R.drawable.ic_pause,
                    colors.onSurface.copy(alpha = 0.14f),
                    colors.onSurface,
                    onPause,
                    button,
                )
            }
            if (isPaused != null) {
                BigButton(
                    R.string.stop,
                    R.drawable.ic_stop,
                    colors.errorContainer.copy(alpha = 0.8f),
                    colors.onErrorContainer,
                    { isConfirmingStop = true },
                    button,
                )
            }
        }
    }

    // The trip may also end through the notification while the dialog is open.
    if (isConfirmingStop && active == null) isConfirmingStop = false
    if (isConfirmingStop) {
        GlassDialog(
            title = stringResource(R.string.stop_title),
            onDismiss = { isConfirmingStop = false },
            confirm = DialogButton(stringResource(R.string.stop)) {
                isConfirmingStop = false
                onStop()
            },
            cancel = DialogButton(stringResource(R.string.keep_recording)) { isConfirmingStop = false },
            isDestructive = true,
        ) { Text(stringResource(R.string.stop_body)) }
    }
}

@Composable
private fun BigButton(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    tint: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 76.dp),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        tint = tint,
        contentColor = contentColor,
    ) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(32.dp))
        val style = MaterialTheme.typography.titleLarge
        Text(
            text = stringResource(label),
            modifier = Modifier.padding(start = 8.dp),
            style = style,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
        )
    }
}
