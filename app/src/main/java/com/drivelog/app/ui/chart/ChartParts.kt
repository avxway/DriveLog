package com.drivelog.app.ui.chart

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drivelog.app.model.AxisRange
import com.drivelog.app.ui.theme.LocalLook
import com.patrykandpatrick.vico.compose.cartesian.CartesianChart
import com.patrykandpatrick.vico.compose.cartesian.CartesianChartHost
import com.patrykandpatrick.vico.compose.cartesian.Zoom
import com.patrykandpatrick.vico.compose.cartesian.axis.VerticalAxis
import com.patrykandpatrick.vico.compose.cartesian.axis.rememberAxisGuidelineComponent
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianLayerRangeProvider
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.marker.CartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.DefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.marker.rememberDefaultCartesianMarker
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoScrollState
import com.patrykandpatrick.vico.compose.cartesian.rememberVicoZoomState
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.Insets
import com.patrykandpatrick.vico.compose.common.ProvideVicoTheme
import com.patrykandpatrick.vico.compose.common.component.ShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberShapeComponent
import com.patrykandpatrick.vico.compose.common.component.rememberTextComponent
import com.patrykandpatrick.vico.compose.m3.common.rememberM3VicoTheme

@Composable
fun ChartTheme(content: @Composable () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ProvideVicoTheme(
        rememberM3VicoTheme(lineColor = colors.onSurface.copy(alpha = 0.16f), textColor = colors.onSurfaceVariant),
        content,
    )
}

/** A chart that always shows all of its data. Touching it shows the value at that place. */
@Composable
fun StaticChart(
    chart: CartesianChart,
    model: CartesianChartModel,
    description: String,
    modifier: Modifier = Modifier,
) {
    CartesianChartHost(
        chart = chart,
        model = model,
        modifier = modifier.semantics { contentDescription = description },
        scrollState = rememberVicoScrollState(scrollEnabled = false),
        zoomState = rememberVicoZoomState(zoomEnabled = false, initialZoom = Zoom.Content),
    )
}

fun AxisRange.toProvider() = CartesianLayerRangeProvider.fixed(minY = min, maxY = max)

/** Labels at the round numbers of [range], or at every second one if the text is large. */
@Composable
fun rememberValueAxis(range: AxisRange) = VerticalAxis.rememberStart(
    line = null,
    tick = null,
    guideline = rememberAxisGuidelineComponent(shape = RectangleShape),
    valueFormatter = remember { CartesianValueFormatter.decimal(decimalCount = 0) },
    itemPlacer = remember(range) { VerticalAxis.ItemPlacer.step({ range.step }) },
)

@Composable
fun rememberChartMarker(format: (CartesianMarker.Target) -> String): CartesianMarker {
    val colors = MaterialTheme.colorScheme
    return rememberDefaultCartesianMarker(
        label = rememberTextComponent(
            style = MaterialTheme.typography.labelLarge.copy(color = colors.onSurface),
            padding = Insets(horizontal = 10.dp, vertical = 6.dp),
            background = rememberShapeComponent(
                fill = Fill(LocalLook.current.raised),
                shape = RoundedCornerShape(8.dp),
                strokeFill = Fill(colors.outlineVariant),
                strokeThickness = 1.dp,
            ),
        ),
        valueFormatter = DefaultCartesianMarker.ValueFormatter { _, targets -> format(targets.first()) },
        indicator = remember { { color -> ShapeComponent(Fill(color), CircleShape) } },
        indicatorSize = 10.dp,
        guideline = rememberAxisGuidelineComponent(
            fill = Fill(colors.outline),
            shape = RectangleShape,
        ),
    )
}
