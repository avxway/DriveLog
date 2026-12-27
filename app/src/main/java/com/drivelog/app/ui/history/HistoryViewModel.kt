package com.drivelog.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.trip.TripRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class HistoryViewModel(tripRepository: TripRepository) : ViewModel() {

    /** Finished trips by the day they started, newest first. Null until loaded. */
    val tripsByDay: StateFlow<Map<LocalDate, List<Trip>>?> = tripRepository.completedTrips
        .map { trips ->
            val zone = ZoneId.systemDefault()
            trips.groupBy { Instant.ofEpochMilli(it.startTimeMillis).atZone(zone).toLocalDate() }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    companion object {
        fun factory(tripRepository: TripRepository): ViewModelProvider.Factory =
            viewModelFactory { initializer { HistoryViewModel(tripRepository) } }
    }
}
