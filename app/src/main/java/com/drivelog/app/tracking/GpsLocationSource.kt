package com.drivelog.app.tracking

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import androidx.core.location.LocationListenerCompat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow

sealed interface GpsEvent {
    data class Fix(val fix: LocationFix) : GpsEvent
    data class EnabledChanged(val isEnabled: Boolean) : GpsEvent
}

/** The phone's own GPS receiver, without Google Play Services. */
class GpsLocationSource(context: Context) {

    private val locationManager = context.getSystemService(LocationManager::class.java)

    /** False if location is switched off, or if the device has no GPS. */
    val isEnabled: Boolean
        get() = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)

    /** Turns GPS on for as long as the flow is collected. Needs the precise location permission. */
    @SuppressLint("MissingPermission")
    fun events(): Flow<GpsEvent> = callbackFlow {
        val listener = object : LocationListenerCompat {
            override fun onLocationChanged(location: Location) {
                location.toFix()?.let { trySend(GpsEvent.Fix(it)) }
            }

            override fun onProviderEnabled(provider: String) {
                trySend(GpsEvent.EnabledChanged(true))
            }

            override fun onProviderDisabled(provider: String) {
                trySend(GpsEvent.EnabledChanged(false))
            }
        }
        trySend(GpsEvent.EnabledChanged(isEnabled))
        // Requesting a provider that the device does not have would throw.
        if (LocationManager.GPS_PROVIDER in locationManager.allProviders) {
            locationManager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                UPDATE_INTERVAL_MILLIS,
                0f,
                listener,
                Looper.getMainLooper(),
            )
        }
        awaitClose { locationManager.removeUpdates(listener) }
    }.buffer(Channel.UNLIMITED)

    /**
     * Null if the position or its accuracy is missing. Android returns 0 for missing values, which
     * would pass for a perfect fix. SQLite cannot store NaN, so it is treated as missing too.
     */
    private fun Location.toFix(): LocationFix? {
        if (!hasAccuracy() || !latitude.isFinite() || !longitude.isFinite()) return null
        return LocationFix(
            latitude = latitude,
            longitude = longitude,
            accuracyMeters = accuracy,
            speedMps = speed.takeIf { hasSpeed() && it.isFinite() },
            altitudeMeters = altitude.takeIf { hasAltitude() && it.isFinite() },
            bearingDegrees = bearing.takeIf { hasBearing() && it.isFinite() },
            elapsedRealtimeMillis = elapsedRealtimeNanos / 1_000_000,
            verticalAccuracyMeters = verticalAccuracyMeters.takeIf { hasVerticalAccuracy() && it.isFinite() },
        )
    }

    private companion object {
        const val UPDATE_INTERVAL_MILLIS = 1_000L
    }
}
