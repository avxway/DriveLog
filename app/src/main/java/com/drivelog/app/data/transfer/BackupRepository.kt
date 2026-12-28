package com.drivelog.app.data.transfer

import android.util.JsonReader
import android.util.JsonToken
import android.util.JsonWriter
import android.util.MalformedJsonException
import androidx.room.withTransaction
import com.drivelog.app.data.db.AppDatabase
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripPoint
import java.io.EOFException
import java.io.Reader
import java.io.Writer

/** The file is not a DriveLog backup, is damaged, or comes from a newer version of the app. */
class InvalidBackupException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class RestoreResult(val restored: Int, val alreadyPresent: Int)

private data class TripWithPoints(val trip: Trip, val points: List<TripPoint>)

/**
 * Writes all finished trips to one JSON file and reads them back. Trips are streamed one at a time,
 * so large histories do not have to fit in memory.
 *
 * Each point is an array: time, latitude, longitude, speed, altitude, accuracy, bearing.
 */
class BackupRepository(private val database: AppDatabase) {

    private val tripDao = database.tripDao()
    private val tripPointDao = database.tripPointDao()

    /** Returns the number of trips written. */
    suspend fun writeBackup(out: Writer): Int {
        val trips = tripDao.getCompleted()
        val json = JsonWriter(out)
        json.beginObject()
        json.name("format").value(FORMAT)
        json.name("version").value(VERSION)
        json.name("trips").beginArray()
        for (trip in trips) json.writeTrip(trip, tripPointDao.getForTrip(trip.id))
        json.endArray()
        json.endObject()
        json.flush()
        return trips.size
    }

    /**
     * Adds the trips from a backup to the ones on the phone. Trips that are already there are
     * skipped and nothing is ever deleted. If the file is damaged, nothing is added.
     *
     * The file is read twice: first to check it, then to add its trips one by one. Holding the
     * database for the whole file would block a recording in progress.
     */
    suspend fun restoreBackup(open: () -> Reader): RestoreResult = try {
        open().use { readBackup(JsonReader(it)) {} }
        var restored = 0
        var alreadyPresent = 0
        open().use { input ->
            readBackup(JsonReader(input)) { trip -> if (add(trip)) restored++ else alreadyPresent++ }
        }
        RestoreResult(restored, alreadyPresent)
    } catch (e: MalformedJsonException) {
        throw InvalidBackupException("Not valid JSON", e)
    } catch (e: EOFException) {
        throw InvalidBackupException("The file ends too early", e)
    } catch (e: IllegalStateException) {
        // JsonReader found a different type of value than expected.
        throw InvalidBackupException("Unexpected content", e)
    } catch (e: NumberFormatException) {
        throw InvalidBackupException("Unexpected number", e)
    }

    /** Returns false if the trip is already on the phone. */
    private suspend fun add(new: TripWithPoints): Boolean = database.withTransaction {
        val (trip, points) = new
        val isNew = !tripDao.exists(trip.startTimeMillis, checkNotNull(trip.endTimeMillis))
        if (isNew) {
            val id = tripDao.insert(trip)
            tripDao.insertPoints(points.map { it.copy(tripId = id) })
        }
        isNew
    }

    private suspend fun readBackup(json: JsonReader, onTrip: suspend (TripWithPoints) -> Unit) {
        var hasTrips = false
        var format: String? = null
        var version = 0
        json.beginObject()
        while (json.hasNext()) {
            when (json.nextName()) {
                "format" -> format = json.nextString()
                "version" -> version = json.nextInt()
                "trips" -> {
                    if (format != FORMAT) throw InvalidBackupException("Not a DriveLog backup")
                    if (version !in 1..VERSION) throw InvalidBackupException("Unknown version $version")
                    json.beginArray()
                    while (json.hasNext()) onTrip(json.readTrip())
                    json.endArray()
                    hasTrips = true
                }
                else -> json.skipValue()
            }
        }
        json.endObject()
        if (!hasTrips) throw InvalidBackupException("Not a DriveLog backup")
    }

    private fun JsonWriter.writeTrip(trip: Trip, points: List<TripPoint>) {
        beginObject()
        name("title").value(trip.title)
        name("tag").value(trip.tag)
        name("notes").value(trip.notes)
        name("startTimeMillis").value(trip.startTimeMillis)
        name("endTimeMillis").value(trip.endTimeMillis)
        name("totalDistanceMeters").value(trip.totalDistanceMeters)
        name("elapsedDurationMillis").value(trip.elapsedDurationMillis)
        name("movingDurationMillis").value(trip.movingDurationMillis)
        // As Number, a Float is written with its own few digits instead of those of a Double.
        name("avgSpeedMps").value(trip.avgSpeedMps as Number)
        name("maxSpeedMps").value(trip.maxSpeedMps as Number)
        name("elevationGainMeters").value(trip.elevationGainMeters)
        name("startPlace").value(trip.startPlace)
        name("endPlace").value(trip.endPlace)
        name("needsPlaces").value(trip.needsPlaces)
        name("fuelKmPerLiter").value(trip.fuelKmPerLiter)
        name("fuelPricePerLiter").value(trip.fuelPricePerLiter)
        name("points").beginArray()
        for (point in points) {
            beginArray()
            value(point.timestampMillis)
            value(point.latitude)
            value(point.longitude)
            value(point.speedMps as Number)
            value(point.altitudeMeters)
            value(point.accuracyMeters as Number)
            value(point.bearingDegrees as Number)
            endArray()
        }
        endArray()
        endObject()
    }

    private fun JsonReader.readTrip(): TripWithPoints {
        var title: String? = null
        var tag: String? = null
        var notes: String? = null
        var start: Long? = null
        var end: Long? = null
        var distance = 0.0
        var elapsed = 0L
        var moving = 0L
        var averageSpeed = 0f
        var maxSpeed = 0f
        var elevationGain = 0.0
        // These came with version 2.
        var startPlace: String? = null
        var endPlace: String? = null
        var needsPlaces = true
        var kmPerLiter: Double? = null
        var pricePerLiter: Double? = null
        val points = mutableListOf<TripPoint>()

        beginObject()
        while (hasNext()) {
            when (nextName()) {
                "title" -> title = nextStringOrNull()
                "tag" -> tag = nextStringOrNull()
                "notes" -> notes = nextStringOrNull()
                "startTimeMillis" -> start = nextLong()
                "endTimeMillis" -> end = nextLong()
                "totalDistanceMeters" -> distance = nextDouble()
                "elapsedDurationMillis" -> elapsed = nextLong()
                "movingDurationMillis" -> moving = nextLong()
                "avgSpeedMps" -> averageSpeed = nextDouble().toFloat()
                "maxSpeedMps" -> maxSpeed = nextDouble().toFloat()
                "elevationGainMeters" -> elevationGain = nextDouble()
                "startPlace" -> startPlace = nextStringOrNull()
                "endPlace" -> endPlace = nextStringOrNull()
                "needsPlaces" -> needsPlaces = nextBoolean()
                "fuelKmPerLiter" -> kmPerLiter = nextDoubleOrNull()
                "fuelPricePerLiter" -> pricePerLiter = nextDoubleOrNull()
                "points" -> {
                    beginArray()
                    while (hasNext()) points += readPoint()
                    endArray()
                }
                else -> skipValue()
            }
        }
        endObject()
        if (title == null || start == null || end == null) {
            throw InvalidBackupException("A trip is incomplete")
        }
        val trip = Trip(
            title = title,
            tag = tag,
            notes = notes,
            startTimeMillis = start,
            endTimeMillis = end,
            totalDistanceMeters = distance,
            elapsedDurationMillis = elapsed,
            movingDurationMillis = moving,
            avgSpeedMps = averageSpeed,
            maxSpeedMps = maxSpeed,
            elevationGainMeters = elevationGain,
            startPlace = startPlace,
            endPlace = endPlace,
            needsPlaces = needsPlaces,
            fuelKmPerLiter = kmPerLiter,
            fuelPricePerLiter = pricePerLiter,
        )
        return TripWithPoints(trip, points)
    }

    private fun JsonReader.readPoint(): TripPoint {
        beginArray()
        val point = TripPoint(
            tripId = 0,
            timestampMillis = nextLong(),
            latitude = nextDouble(),
            longitude = nextDouble(),
            speedMps = nextDouble().toFloat(),
            altitudeMeters = nextDouble(),
            accuracyMeters = nextDouble().toFloat(),
            bearingDegrees = nextDouble().toFloat(),
        )
        endArray()
        if (point.latitude !in -90.0..90.0 || point.longitude !in -180.0..180.0) {
            throw InvalidBackupException("A point is not on Earth")
        }
        return point
    }

    private fun JsonReader.nextStringOrNull(): String? =
        if (peek() == JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextString()
        }

    private fun JsonReader.nextDoubleOrNull(): Double? =
        if (peek() == JsonToken.NULL) {
            nextNull()
            null
        } else {
            nextDouble()
        }

    private companion object {
        const val FORMAT = "drivelog-backup"

        /** Version 2 added places and fuel. */
        const val VERSION = 2
    }
}
