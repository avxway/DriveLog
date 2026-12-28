package com.drivelog.app.ui.record

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.drivelog.app.model.SpeedBand
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.ui.theme.LocalLook
import com.drivelog.app.ui.trip.color
import kotlin.math.roundToInt

/** Width divided by height of an arc of 240 degrees, whose ends lie half a radius below its center. */
const val ARC_RATIO = 4f / 3f

private const val START_ANGLE = 150f
private const val SWEEP_ANGLE = 240f

/**
 * An arc that fills up with the speed, in the color that the route has at that speed. It only moves when the
 * number next to it changes, so that a steady drive costs no battery. Android's setting to remove animations
 * turns the movement off.
 */
@Composable
fun SpeedArc(speedMps: Float, unitSystem: UnitSystem, modifier: Modifier = Modifier) {
    val shown = unitSystem.speedFromMps(speedMps).roundToInt()
    val part by animateFloatAsState(
        targetValue = (shown / unitSystem.fullArc).coerceIn(0f, 1f),
        animationSpec = tween(300),
        label = "speed",
    )
    val color by animateColorAsState(SpeedBand.of(speedMps).color, tween(300), label = "speed color")
    val trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    // Yellow is hard to see on white, so it gets the same outline as on the map.
    val isLight = LocalLook.current.isLight
    Spacer(
        modifier.drawBehind {
            val thickness = size.width * 0.045f
            arc(trackColor, 1f, thickness, inset = thickness / 2)
            if (part > 0.004f) {
                if (isLight) arc(Color.Black, part, thickness, inset = thickness / 2)
                val rim = if (isLight) 2.dp.toPx() else 0f
                arc(color, part, thickness - rim, inset = thickness / 2)
            }
        },
    )
}

/** The end of the scale: 140 km/h or 90 mph. Faster than that, the arc just stays full. */
private val UnitSystem.fullArc: Float
    get() = when (this) {
        UnitSystem.METRIC -> 140f
        UnitSystem.IMPERIAL -> 90f
    }

private fun DrawScope.arc(color: Color, part: Float, thickness: Float, inset: Float) = drawArc(
    color = color,
    startAngle = START_ANGLE,
    sweepAngle = SWEEP_ANGLE * part,
    useCenter = false,
    topLeft = Offset(inset, inset),
    size = Size(size.width - 2 * inset, size.width - 2 * inset),
    style = Stroke(thickness, cap = StrokeCap.Round),
)
