package com.drivelog.app.car

import com.drivelog.app.model.Car
import com.drivelog.app.tracking.TrackingState
import com.drivelog.app.tracking.TrackingStatus
import com.drivelog.app.tracking.TripTotals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CarTripsTest {

    private val chosen = MutableStateFlow<Car?>(Car(CAR, "My car"))
    private val state = MutableStateFlow<TrackingState>(TrackingState.Idle)
    private val log = mutableListOf<String>()
    private var mayStart = true

    private val actions = object : CarTrips.Actions {
        override fun start(): Boolean {
            if (!mayStart) return false
            log += "start"
            state.value = trip(1)
            return true
        }

        override fun stop() {
            log += "stop"
            state.value = TrackingState.Idle
        }

        override fun showReminder(car: Car) {
            log += "remind ${car.name}"
        }

        override fun hideReminder() {
            log += "hide"
        }
    }

    private fun TestScope.carTrips() = CarTrips(chosen, state, actions, this)

    private fun trip(id: Long, status: TrackingStatus = TrackingStatus.RECORDING) =
        TrackingState.Active(id, status, TripTotals(), timerBase = 0, currentSpeedMps = null, isGpsEnabled = true)

    @Test
    fun startsAtOnceAndStopsAMinuteAfterTheCarIsGone() = runTest {
        val carTrips = carTrips()
        carTrips.onConnected(CAR.lowercase())
        assertEquals(listOf("start"), log)

        carTrips.onDisconnected(CAR)
        advanceTimeBy(59_000)
        assertEquals(listOf("start", "hide"), log)
        advanceTimeBy(2_000)
        assertEquals(listOf("start", "hide", "stop"), log)
    }

    @Test
    fun aShortDropDoesNotEndTheTrip() = runTest {
        val carTrips = carTrips()
        carTrips.onConnected(CAR)
        repeat(3) {
            carTrips.onDisconnected(CAR)
            advanceTimeBy(40_000)
            carTrips.onConnected(CAR)
        }
        advanceUntilIdle()
        assertEquals(listOf("start"), log.filter { it != "hide" })
    }

    @Test
    fun remindsIfItMayNotStart() = runTest {
        mayStart = false
        val carTrips = carTrips()
        carTrips.onConnected(CAR)
        carTrips.onDisconnected(CAR)
        advanceUntilIdle()
        assertEquals(listOf("remind My car", "hide"), log)
    }

    @Test
    fun otherDevicesAndNoCarDoNothing() = runTest {
        val carTrips = carTrips()
        carTrips.onConnected("11:22:33:44:55:66")
        state.value = trip(1)
        carTrips.onDisconnected("11:22:33:44:55:66")
        chosen.value = null
        carTrips.onConnected(CAR)
        carTrips.onDisconnected(CAR)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), log)
    }

    @Test
    fun aTripStartedByHandIsKeptAndStoppedWithTheCar() = runTest {
        state.value = trip(5, TrackingStatus.PAUSED)
        val carTrips = carTrips()
        carTrips.onConnected(CAR)
        assertEquals("still paused", trip(5, TrackingStatus.PAUSED), state.value)

        carTrips.onDisconnected(CAR)
        advanceUntilIdle()
        assertEquals(listOf("hide", "stop"), log)
    }

    @Test
    fun aNewTripAfterTheCarIsGoneIsNotStopped() = runTest {
        val carTrips = carTrips()
        carTrips.onConnected(CAR)
        carTrips.onDisconnected(CAR)
        advanceTimeBy(10_000)
        state.value = trip(2)
        advanceUntilIdle()
        assertEquals(listOf("start", "hide"), log)
    }

    private companion object {
        const val CAR = "AA:BB:CC:DD:EE:FF"
    }
}
