package com.drivelog.app.ui.trip

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.transfer.ExportFormat
import com.drivelog.app.data.transfer.FileTransfer
import com.drivelog.app.data.trip.TripRepository
import com.drivelog.app.model.ChartSeries
import com.drivelog.app.model.RouteSegment
import com.drivelog.app.model.toChartSeries
import com.drivelog.app.model.toRouteSegments
import com.drivelog.app.model.trustedAltitudes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the recorded points of a trip look like on the map and in the charts. */
data class TripTrack(
    val segments: List<RouteSegment>,
    val speed: ChartSeries?,
    val altitude: ChartSeries?,
)

sealed interface TripState {
    data object Loading : TripState

    /** The trip does not exist, usually because it was just deleted. */
    data object Gone : TripState

    data class Loaded(val trip: Trip, val track: TripTrack) : TripState
}

class TripViewModel(
    private val tripId: Long,
    private val tripRepository: TripRepository,
    private val fileTransfer: FileTransfer,
) : ViewModel() {

    // The points of a finished trip never change, so they are read once.
    private val track: Flow<TripTrack> = flow {
        val points = tripRepository.getPoints(tripId)
        val altitudes = points.trustedAltitudes()
        emit(
            TripTrack(
                segments = points.toRouteSegments(),
                speed = points.toChartSeries { it.speedMps },
                altitude = altitudes?.let {
                    points.zip(it) { point, altitude -> point.copy(altitudeMeters = altitude) }
                        .toChartSeries { point -> point.altitudeMeters.toFloat() }
                },
            ),
        )
    }.flowOn(Dispatchers.Default)

    val state: StateFlow<TripState> =
        combine(tripRepository.observeTrip(tripId), track) { trip, track ->
            if (trip == null) TripState.Gone else TripState.Loaded(trip, track)
        }.stateIn(viewModelScope, SharingStarted.Lazily, TripState.Loading)

    private val exportResultChannel = Channel<Boolean>(Channel.UNLIMITED)

    /** Whether each export worked. */
    val exportResults: Flow<Boolean> = exportResultChannel.receiveAsFlow()

    fun updateDetails(title: String, tag: String, notes: String) {
        viewModelScope.launch {
            tripRepository.updateDetails(
                tripId = tripId,
                title = title.trim(),
                tag = tag.trim().ifEmpty { null },
                notes = notes.trim().ifEmpty { null },
            )
        }
    }

    fun updatePlaces(start: String, end: String) {
        viewModelScope.launch {
            tripRepository.updatePlaces(tripId, start.trim().ifEmpty { null }, end.trim().ifEmpty { null })
        }
    }

    fun delete() {
        viewModelScope.launch { tripRepository.deleteTrip(tripId) }
    }

    fun export(trip: Trip, format: ExportFormat, target: Uri) {
        viewModelScope.launch {
            exportResultChannel.send(fileTransfer.export(trip, format, target).isSuccess)
        }
    }

    companion object {
        fun factory(
            tripId: Long,
            tripRepository: TripRepository,
            fileTransfer: FileTransfer,
        ): ViewModelProvider.Factory =
            viewModelFactory { initializer { TripViewModel(tripId, tripRepository, fileTransfer) } }
    }
}
