package com.drivelog.app.tracking

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GpsSignalTest {

    private suspend fun TestScope.signals(vararg events: Pair<Long, GpsEvent>) = flow {
        for ((time, event) in events) {
            delay(time - currentTime)
            emit(event)
        }
    }.toSignal { currentTime }.toList()

    private fun fixAt(seconds: Number, accuracy: Float) =
        (seconds.toDouble() * 1_000).toLong() to GpsEvent.Fix(fix(seconds, accuracy = accuracy))

    @Test
    fun readyOnlyWithAnAccurateFixAndOnlyForAWhile() = runTest {
        assertEquals(
            listOf(GpsSignal.SEARCHING, GpsSignal.READY, GpsSignal.SEARCHING),
            signals(
                0L to GpsEvent.EnabledChanged(true),
                fixAt(1, accuracy = 60f),
                fixAt(2, accuracy = 8f),
                fixAt(3, accuracy = 8f),
                // Inaccurate ones do not keep it alive.
                fixAt(4, accuracy = 60f),
                fixAt(9, accuracy = 60f),
            ),
        )
    }

    @Test
    fun oldFixDoesNotCount() = runTest {
        val old = GpsEvent.Fix(fix(0, accuracy = 5f))
        assertEquals(
            listOf(GpsSignal.SEARCHING),
            signals(0L to GpsEvent.EnabledChanged(true), 30_000L to old),
        )
    }

    @Test
    fun switchingLocationOffShowsAtOnce() = runTest {
        assertEquals(
            listOf(GpsSignal.SEARCHING, GpsSignal.READY, GpsSignal.OFF, GpsSignal.SEARCHING),
            signals(
                0L to GpsEvent.EnabledChanged(true),
                fixAt(1, accuracy = 5f),
                2_000L to GpsEvent.EnabledChanged(false),
                3_000L to GpsEvent.EnabledChanged(true),
            ),
        )
    }
}
