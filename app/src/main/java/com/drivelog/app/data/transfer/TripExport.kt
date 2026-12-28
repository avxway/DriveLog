package com.drivelog.app.data.transfer

import android.util.JsonWriter
import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.model.UNKNOWN_ALTITUDE
import java.io.Writer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ExportFormat(val extension: String, val mimeType: String) {
    GPX("gpx", "application/gpx+xml"),
    GEOJSON("geojson", "application/geo+json"),
}

/** Suggested file name, such as "2026-01-15 Morning Drive.gpx". */
fun exportFileName(trip: Trip, format: ExportFormat, zone: ZoneId = ZoneId.systemDefault()): String {
    val date = DateTimeFormatter.ISO_LOCAL_DATE.format(
        Instant.ofEpochMilli(trip.startTimeMillis).atZone(zone),
    )
    val title = trip.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]+"""), " ").trim().take(80).trim()
    return listOf(date, title).filter { it.isNotEmpty() }.joinToString(" ") + "." + format.extension
}

fun exportTrip(trip: Trip, points: List<TripPoint>, format: ExportFormat, out: Writer) =
    when (format) {
        ExportFormat.GPX -> writeGpx(trip, points, out)
        ExportFormat.GEOJSON -> writeGeoJson(trip, points, out)
    }

/** GPX 1.1. The format has no speed of its own, so that goes into Garmin's widely read extension. */
private fun writeGpx(trip: Trip, points: List<TripPoint>, out: Writer) {
    out.write(
        """<?xml version="1.0" encoding="UTF-8"?>
<gpx version="1.1" creator="DriveLog" xmlns="http://www.topografix.com/GPX/1/1" xmlns:gpxtpx="http://www.garmin.com/xmlschemas/TrackPointExtension/v2">
<metadata><time>${isoTime(trip.startTimeMillis)}</time></metadata>
<trk>
<name>${xmlEscape(trip.title)}</name>
""",
    )
    trip.notes?.let { out.write("<desc>${xmlEscape(it)}</desc>\n") }
    trip.tag?.let { out.write("<type>${xmlEscape(it)}</type>\n") }
    out.write("<trkseg>\n")
    for (point in points) {
        out.write(
            "<trkpt lat=\"${plain(point.latitude)}\" lon=\"${plain(point.longitude)}\">" +
                (if (point.hasAltitude) "<ele>${plain(point.altitudeMeters)}</ele>" else "") +
                "<time>${isoTime(point.timestampMillis)}</time>" +
                "<extensions><gpxtpx:TrackPointExtension>" +
                "<gpxtpx:speed>${point.speedMps.toBigDecimal().toPlainString()}</gpxtpx:speed>" +
                "</gpxtpx:TrackPointExtension></extensions></trkpt>\n",
        )
    }
    out.write("</trkseg>\n</trk>\n</gpx>\n")
}

private fun writeGeoJson(trip: Trip, points: List<TripPoint>, out: Writer) {
    val json = JsonWriter(out)
    json.beginObject()
    json.name("type").value("Feature")
    json.name("properties").beginObject()
    json.name("title").value(trip.title)
    json.name("tag").value(trip.tag)
    json.name("notes").value(trip.notes)
    json.name("startTime").value(isoTime(trip.startTimeMillis))
    json.name("endTime").value(trip.endTimeMillis?.let(::isoTime))
    json.name("distanceMeters").value(trip.totalDistanceMeters)
    json.name("movingSeconds").value(trip.movingDurationMillis / 1_000)
    json.name("coordTimes").beginArray()
    points.forEach { json.value(isoTime(it.timestampMillis)) }
    json.endArray()
    json.name("speedsMps").beginArray()
    points.forEach { json.value(it.speedMps as Number) }
    json.endArray()
    json.endObject()

    json.name("geometry")
    // A line needs at least two positions.
    if (points.size >= 2) {
        json.beginObject()
        json.name("type").value("LineString")
        json.name("coordinates").beginArray()
        points.forEach { json.position(it) }
        json.endArray()
        json.endObject()
    } else if (points.size == 1) {
        json.beginObject()
        json.name("type").value("Point")
        json.name("coordinates").position(points.single())
        json.endObject()
    } else {
        json.nullValue()
    }
    json.endObject()
    json.flush()
}

private fun JsonWriter.position(point: TripPoint) {
    beginArray()
    value(point.longitude)
    value(point.latitude)
    if (point.hasAltitude) value(point.altitudeMeters)
    endArray()
}

private val TripPoint.hasAltitude get() = altitudeMeters != UNKNOWN_ALTITUDE

private fun isoTime(millis: Long): String = Instant.ofEpochMilli(millis).toString()

/** XML decimals must not use an exponent, which toString() does for values such as 0.00005. */
private fun plain(value: Double): String = value.toBigDecimal().toPlainString()

private fun xmlEscape(text: String): String = buildString {
    for (char in text) {
        when {
            char == '&' -> append("&amp;")
            char == '<' -> append("&lt;")
            char == '>' -> append("&gt;")
            // Other control characters are not allowed in XML, even escaped.
            char < ' ' && char != '\n' && char != '\t' -> Unit
            char == '\uFFFE' || char == '\uFFFF' -> Unit
            else -> append(char)
        }
    }
}
