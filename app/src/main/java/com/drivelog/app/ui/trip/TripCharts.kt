package com.drivelog.app.ui.trip

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.drivelog.app.format.formatDuration
import com.drivelog.app.model.ChartSeries
import com.drivelog.app.model.axisRange
import com.drivelog.app.ui.chart.ChartTheme
import com.drivelog.app.ui.chart.StaticChart
import com.drivelog.app.ui.chart.rememberChartMarker
import com.drivelog.app.ui.chart.rememberValueAxis
import com.drivelog.app.ui.chart.toProvider
import com.drivelog.app.ui.glass.GlassCard
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.LineCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.CartesianLayerPadding
import com.patrykandpatrick.vico.compose.cartesian.layer.LineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLine
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberLineCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.marker.LineCartesianLayerMarkerTarget
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import kotlin.math.roundToInt

/**
 * A line over the time since the start of the trip.
 *
 * @param unit shown when a point is touched.
 * @param startAtZero whether the axis starts at zero or just below the lowest value.
 * @param toDisplay converts to the user's units.
 */
@Composable
fun TimeChart(
    title: String,
    unit: String,
    series: ChartSeries,
    color: Color,
    startAtZero: Boolean,
    modifier: Modifier = Modifier,
    toDisplay: (Float) -> Double,
) {
    val values = remember(series, unit) { series.values.map(toDisplay) }
    val model = remember(values) {
        val times = values.indices.map { it * series.stepSeconds }
        CartesianChartModel(LineCartesianLayerModel.build { series(times, values) })
    }
    val range = remember(values) {
        // At least 20 units high, so small wobbles do not look like mountains.
        axisRange(if (startAtZero) 0.0 else values.min(), values.max(), minStep = 5.0)
    }
    val labelSpacing = remember(series) { labelSpacing(series) }

    GlassCard(modifier) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        ChartTheme {
            val line = LineCartesianLayer.rememberLine(
                fill = remember(color) { LineCartesianLayer.LineFill.single(Fill(color)) },
                areaFill = remember(color) {
                    LineCartesianLayer.AreaFill.single(
                        Fill(Brush.verticalGradient(listOf(color.copy(alpha = 0.32f), color.copy(alpha = 0f)))),
                    )
                },
            )
            StaticChart(
                chart = rememberCartesianChart(
                    rememberLineCartesianLayer(
                        lineProvider = remember(line) { LineCartesianLayer.LineProvider.series(line) },
                        rangeProvider = remember(range) { range.toProvider() },
                    ),
                    startAxis = rememberValueAxis(range),
                    bottomAxis = HorizontalAxis.rememberBottom(
                        guideline = null,
                        valueFormatter = remember {
                            CartesianValueFormatter { _, seconds, _ -> formatSeconds(seconds) }
                        },
                        itemPlacer = remember(labelSpacing) {
                            HorizontalAxis.ItemPlacer.aligned(spacing = { labelSpacing })
                        },
                    ),
                    // Room for half a label, or the last one is cut off if it is close to the end.
                    layerPadding = { CartesianLayerPadding(unscalableEnd = 14.dp) },
                    marker = rememberChartMarker { target ->
                        val value = (target as LineCartesianLayerMarkerTarget).points.first().entry.y
                        "${formatSeconds(target.x)}  ·  ${value.roundToInt()} $unit"
                    },
                ),
                model = model,
                description = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp),
            )
        }
    }
}

private fun formatSeconds(seconds: Double) = formatDuration((seconds * 1_000).toLong())

/** Number of steps between time labels, for at most five labels at round times. */
private fun labelSpacing(series: ChartSeries): Int {
    val length = series.stepSeconds * (series.values.size - 1)
    val roundTimes = listOf(1, 2, 5, 10, 30, 60, 120, 300, 600, 900, 1_800).asSequence() +
        generateSequence(3_600) { it * 2 }
    return roundTimes.first { it * 4 >= length && it % series.stepSeconds == 0 } / series.stepSeconds
}
