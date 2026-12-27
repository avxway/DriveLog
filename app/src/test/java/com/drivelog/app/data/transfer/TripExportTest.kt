package com.drivelog.app.data.transfer

import com.drivelog.app.data.db.Trip
import com.drivelog.app.data.db.TripPoint
import com.drivelog.app.model.point
import java.io.StringWriter
import java.time.ZoneOffset
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element

class TripExportTest {

    private val trip = Trip(
        title = "Tom & \"Ann\" <drive>\u0007",
        tag = "Road Trip",
        notes = "Line 1\nLine 2",
        startTimeMillis = 1_700_000_000_000,
        endTimeMillis = 1_700_000_060_000,
    )

    @Test
    fun gpxIsValidXmlWithAllPoints() {
        val gpx = gpx(listOf(point(0, 12.5f), point(1, 13f)))

        assertEquals("Tom & \"Ann\" <drive>", gpx.text("name"))
        assertEquals("Line 1\nLine 2", gpx.text("desc"))
        assertEquals("Road Trip", gpx.text("type"))
        val points = gpx.getElementsByTagName("trkpt")
        assertEquals(2, points.length)
        val first = points.item(0) as Element
        assertEquals("45.0", first.getAttribute("lat"))
        assertEquals("7.0", first.getAttribute("lon"))
        assertEquals("200.0", gpx.text("ele"))
        assertEquals("2023-11-14T22:13:20Z", first.getElementsByTagName("time").item(0).textContent)
        assertEquals("12.5", gpx.text("gpxtpx:speed"))
    }

    @Test
    fun numbersHaveNoExponentAndNoLocalFormat() {
        val saved = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            val gpx = gpx(listOf(point(0, 0.0001f).copy(latitude = 0.00001, longitude = -0.00002)))
            val point = gpx.getElementsByTagName("trkpt").item(0) as Element
            assertEquals("0.000010", point.getAttribute("lat"))
            assertEquals("-0.000020", point.getAttribute("lon"))
            assertEquals("0.00010", gpx.text("gpxtpx:speed"))
        } finally {
            Locale.setDefault(saved)
        }
    }

    @Test
    fun fileNamesHaveNoForbiddenCharacters() {
        fun name(title: String) =
            exportFileName(trip.copy(title = title), ExportFormat.GPX, ZoneOffset.UTC)

        assertEquals("2023-11-14 Morning Drive.gpx", name("Morning Drive"))
        assertEquals("2023-11-14 A B C.gpx", name("A/B:C?"))
        assertEquals("2023-11-14.gpx", name("///"))
    }

    private fun gpx(points: List<TripPoint>): Document {
        val out = StringWriter()
        exportTrip(trip, points, ExportFormat.GPX, out)
        return DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(out.toString().byteInputStream())
    }

    private fun Document.text(tag: String) = getElementsByTagName(tag).item(0).textContent
}
