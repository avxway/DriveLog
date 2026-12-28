package com.drivelog.app.car

import com.drivelog.app.model.Car
import com.drivelog.app.tracking.TrackingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Starts a trip when the phone connects to the chosen car, and stops it when the connection ends. Pure Kotlin, so
 * these rules can be tested without a car.
 */
class CarTrips(
    private val car: Flow<Car?>,
    private val state: StateFlow<TrackingState>,
    private val actions: Actions,
    private val scope: CoroutineScope,
) {

    interface Actions {
        /** Returns false if Android does not allow that now. */
        fun start(): Boolean
        fun stop()

        /** Asks the user to start the trip with a tap. */
        fun showReminder(car: Car)
        fun hideReminder()
    }

    /** Handles the connections in the order in which they arrive. */
    private val mutex = Mutex()
    private var pendingStop: Job? = null

    suspend fun onConnected(address: String) = mutex.withLock {
        val car = chosenCar(address) ?: return@withLock
        pendingStop?.cancel()
        pendingStop = null
        // A trip that the user started or paused is left as it is.
        if (state.value == TrackingState.Idle && !actions.start()) actions.showReminder(car)
    }

    suspend fun onDisconnected(address: String) = mutex.withLock {
        chosenCar(address) ?: return@withLock
        actions.hideReminder()
        pendingStop?.cancel()
        val tripThen = currentTrip()
        pendingStop = scope.launch {
            // Connections drop for a moment now and then, and some cars restart theirs with the engine.
            delay(RECONNECT_MILLIS)
            val tripNow = currentTrip()
            // Not a trip that the user has started since.
            if (tripNow != null && (tripThen == null || tripNow == tripThen)) actions.stop()
        }
    }

    private fun currentTrip(): Long? = (state.value as? TrackingState.Active)?.tripId

    private suspend fun chosenCar(address: String) =
        car.first()?.takeIf { it.address.equals(address, ignoreCase = true) }

    companion object {
        const val RECONNECT_MILLIS = 60_000L
    }
}
