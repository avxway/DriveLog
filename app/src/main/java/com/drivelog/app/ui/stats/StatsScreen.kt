package com.drivelog.app.ui.stats

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drivelog.app.R
import com.drivelog.app.format.distanceLabel
import com.drivelog.app.format.formatDistance
import com.drivelog.app.format.formatDuration
import com.drivelog.app.format.formatShortDay
import com.drivelog.app.format.formatShortMonth
import com.drivelog.app.model.PeriodTotals
import com.drivelog.app.model.StatsPeriod
import com.drivelog.app.model.Totals
import com.drivelog.app.model.UnitSystem
import com.drivelog.app.model.axisRange
import com.drivelog.app.ui.chart.ChartTheme
import com.drivelog.app.ui.chart.StaticChart
import com.drivelog.app.ui.chart.rememberChartMarker
import com.drivelog.app.ui.chart.rememberValueAxis
import com.drivelog.app.ui.chart.toProvider
import com.drivelog.app.ui.glass.EmptyState
import com.drivelog.app.ui.glass.GlassCard
import com.drivelog.app.ui.glass.GlassPage
import com.drivelog.app.ui.glass.GlassTabs
import com.drivelog.app.ui.glass.drawBars
import com.patrykandpatrick.vico.compose.cartesian.axis.HorizontalAxis
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianChartModel
import com.patrykandpatrick.vico.compose.cartesian.data.CartesianValueFormatter
import com.patrykandpatrick.vico.compose.cartesian.data.ColumnCartesianLayerModel
import com.patrykandpatrick.vico.compose.cartesian.layer.ColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.layer.rememberColumnCartesianLayer
import com.patrykandpatrick.vico.compose.cartesian.rememberCartesianChart
import com.patrykandpatrick.vico.compose.common.Fill
import com.patrykandpatrick.vico.compose.common.component.rememberLineComponent

@Composable
fun StatsScreen(viewModel: StatsViewModel, unitSystem: UnitSystem, contentPadding: PaddingValues) {
    val loadedStats by viewModel.stats.collectAsStateWithLifecycle()
    var period by rememberSaveable { mutableStateOf(StatsPeriod.WEEK) }
    val stats = loadedStats ?: return
    val periods = stats.byPeriod.getValue(period)
    if (stats.allTime.tripCount == 0) {
        EmptyState(R.string.stats_empty_title, R.string.stats_empty_body, contentPadding) { line, accent ->
            drawBars(line, accent)
        }
        return
    }

    GlassPage(R.string.tab_stats, contentPadding) {
        PeriodPicker(period, onSelect = { period = it })
        TotalsSection(period.currentLabel, periods.last().totals, unitSystem)
        DistanceChart(period, periods, unitSystem)
        TotalsSection(R.string.all_time, stats.allTime, unitSystem)
    }
}

@get:StringRes
private val StatsPeriod.currentLabel: Int
    get() = when (this) {
        StatsPeriod.WEEK -> R.string.this_week
        StatsPeriod.MONTH -> R.string.this_month
    }

@get:StringRes
private val StatsPeriod.pickerLabel: Int
    get() = when (this) {
        StatsPeriod.WEEK -> R.string.weekly
        StatsPeriod.MONTH -> R.string.monthly
    }

@get:StringRes
private val StatsPeriod.chartLabel: Int
    get() = when (this) {
        StatsPeriod.WEEK -> R.string.distance_per_week
        StatsPeriod.MONTH -> R.string.distance_per_month
    }

@Composable
private fun PeriodPicker(selected: StatsPeriod, onSelect: (StatsPeriod) -> Unit) {
    GlassTabs(
        count = StatsPeriod.entries.size,
        selected = selected.ordinal,
        onSelect = { onSelect(StatsPeriod.entries[it]) },
        height = 48.dp,
        modifier = Modifier.fillMaxWidth(),
    ) { index ->
        val period = StatsPeriod.entries[index]
        val isSelected = period == selected
        val colors = MaterialTheme.colorScheme
        Text(
            text = stringResource(period.pickerLabel),
            color = if (isSelected) colors.primary else colors.onSurface,
            fontWeight = if (isSelected) FontWeight.Bold else null,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun TotalsSection(@StringRes title: Int, totals: Totals, unitSystem: UnitSystem) {
    GlassCard {
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = unitSystem.formatDistance(totals.distanceMeters) + " " +
                stringResource(unitSystem.distanceLabel),
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.SemiBold,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(32.dp)) {
            Figure(R.string.moving_time, formatDuration(totals.movingMillis))
            Figure(R.string.trips, totals.tripCount.toString())
        }
    }
}

@Composable
private fun Figure(@StringRes label: Int, value: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun DistanceChart(
    period: StatsPeriod,
    periods: List<PeriodTotals>,
    unitSystem: UnitSystem,
) {
    val unit = stringResource(unitSystem.distanceLabel)
    val title = stringResource(period.chartLabel) + " ($unit)"
    val labels = remember(period, periods) {
        periods.map {
            when (period) {
                StatsPeriod.WEEK -> formatShortDay(it.firstDay)
                StatsPeriod.MONTH -> formatShortMonth(it.firstDay)
            }
        }
    }
    val distances = periods.map { unitSystem.distanceFromMeters(it.totals.distanceMeters) }
    val model = remember(distances) {
        CartesianChartModel(ColumnCartesianLayerModel.build { series(distances) })
    }
    val range = remember(distances) { axisRange(0.0, distances.max(), minStep = 1.0) }

    GlassCard {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        ChartTheme {
            val column = rememberLineComponent(
                fill = Fill(MaterialTheme.colorScheme.primary),
                thickness = 20.dp,
                shape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
            )
            StaticChart(
                chart = rememberCartesianChart(
                    rememberColumnCartesianLayer(
                        columnProvider = remember(column) {
                            ColumnCartesianLayer.ColumnProvider.series(column)
                        },
                        rangeProvider = remember(range) { range.toProvider() },
                    ),
                    startAxis = rememberValueAxis(range),
                    bottomAxis = HorizontalAxis.rememberBottom(
                        tick = null,
                        guideline = null,
                        valueFormatter = remember(labels) {
                            // The formatter must never return an empty text.
                            CartesianValueFormatter { _, x, _ -> labels.getOrNull(x.toInt()) ?: " " }
                        },
                        // Every other label fits also on a narrow screen. The current period has one.
                        itemPlacer = remember {
                            HorizontalAxis.ItemPlacer.aligned(spacing = { 2 }, offset = { 1 })
                        },
                    ),
                    marker = rememberChartMarker { target ->
                        val index = target.x.toInt()
                        val distance = unitSystem.formatDistance(periods[index].totals.distanceMeters)
                        "${labels[index]}  ·  $distance $unit"
                    },
                ),
                model = model,
                description = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
            )
        }
    }
}
