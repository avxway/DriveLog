package com.drivelog.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drivelog.app.data.trip.TripRepository
import com.drivelog.app.model.PeriodTotals
import com.drivelog.app.model.StatsPeriod
import com.drivelog.app.model.Totals
import com.drivelog.app.model.sumTotals
import com.drivelog.app.model.totalsByPeriod
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

data class Stats(val allTime: Totals, val byPeriod: Map<StatsPeriod, List<PeriodTotals>>)

class StatsViewModel(tripRepository: TripRepository) : ViewModel() {

    /** Null until loaded. */
    val stats: StateFlow<Stats?> = tripRepository.completedTrips
        .map { trips ->
            Stats(
                allTime = trips.sumTotals(),
                byPeriod = StatsPeriod.entries.associateWith { period ->
                    trips.totalsByPeriod(
                        period = period,
                        count = PERIOD_COUNT,
                        today = LocalDate.now(),
                        zone = ZoneId.systemDefault(),
                        firstDayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek,
                    )
                },
            )
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        private const val PERIOD_COUNT = 8

        fun factory(tripRepository: TripRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { StatsViewModel(tripRepository) } }
    }
}
