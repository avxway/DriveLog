package com.drivelog.app.data.places

import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesTest {

    private val requests = mutableListOf<String>()

    /** Serves the same tile everywhere at each zoom level. */
    private fun finder(tiles: Map<Int, ByteArray>) = PlaceFinder { url ->
        requests += url
        if (url == PlaceFinder.DESCRIPTION_URL) {
            """{"attribution":"x","tiles":["https:\/\/tiles.test/v1/{z}/{x}/{y}.pbf"],"maxzoom":14}""".encodeToByteArray()
        } else {
            tiles[url.removePrefix("https://tiles.test/v1/").substringBefore('/').toInt()]
        }
    }

    private suspend fun PlaceFinder.nameInTheMiddle(language: String = "en"): String? {
        // The middle of a tile of zoom 12 near the equator, where a tile is about 9.8 km wide.
        val degrees = 360.0 / 4_096
        return nameAt(latitude = degrees / 2, longitude = degrees / 2, language)
    }

    @Test
    fun tilePositionsMatchTheUsualNumbering() {
        // Christ the Redeemer, compared with the numbers of openstreetmap.org.
        val position = TilePosition.of(-22.951916, -43.210487, 14)
        assertEquals(6_225, position.x)
        assertEquals(9_265, position.y)
        assertTrue(position.inX in 0.0..1.0 && position.inY in 0.0..1.0)
        assertEquals(2_252.0, position.tileMeters, 5.0)

        // The ends of the world still have a tile.
        assertEquals(0, TilePosition.of(90.0, -180.0, 2).run { x + y })
        assertEquals(6, TilePosition.of(-90.0, 180.0, 2).run { x + y })
    }

    @Test
    fun readsPlacesFromATile() {
        val names = mapOf("name" to "मुंबई", "name:en" to "Mumbai", "name:latin" to "Mumbaī")

        val places = readPlaces(tileOf(TestPlace("city", 1_024, -64, names), TestPlace("suburb", 0, 4_096, "Fort")))

        assertEquals(
            listOf(MapPlace("city", names, 0.25, -64 / 4_096.0), MapPlace("suburb", mapOf("name" to "Fort"), 0.0, 1.0)),
            places,
        )
        assertEquals(emptyList<MapPlace>(), readPlaces(tileOf(TestPlace("city", 1, 1, "A"), layer = "poi")))
        assertEquals(emptyList<MapPlace>(), readPlaces(ByteArray(0)))
    }

    @Test
    fun damagedTilesAreRefusedAndNeverCrash() = runTest {
        val tile = tileOf(TestPlace("city", 1_024, 64, "Rio"))
        assertThrows(IllegalArgumentException::class.java) { readPlaces(tile.copyOf(tile.size - 5)) }
        for (i in tile.indices) {
            val damaged = tile.copyOf().also { it[i] = 0xFF.toByte() }
            try {
                readPlaces(damaged)
            } catch (_: IllegalArgumentException) {
                // Fine. Anything else fails the test.
            }
        }
        assertThrows(IOException::class.java) {
            runBlocking { finder(mapOf(12 to tile.copyOf(tile.size - 5))).nameInTheMiddle() }
        }
    }

    @Test
    fun theClosestPlaceForItsSizeWinsAndACityOnlyWithoutOthers() = runTest {
        val city = TestPlace("city", 2_048, 2_048, "City")
        val hamlet = TestPlace("hamlet", 2_548, 2_048, "Hamlet") // 1.2 km away
        val suburb = TestPlace("suburb", 2_048, 1_600, "Suburb") // 1.1 km away
        val farSuburb = TestPlace("suburb", 2_048, 0, "Far suburb") // 4.9 km away
        val island = TestPlace("island", 2_048, 2_048, "Island")

        assertEquals("Suburb", finder(mapOf(12 to tileOf(city, hamlet, suburb, farSuburb, island))).nameInTheMiddle())
        assertEquals("City", finder(mapOf(12 to tileOf(city, farSuburb, island))).nameInTheMiddle())
        assertNull(finder(mapOf(12 to tileOf(island, farSuburb))).nameInTheMiddle())
    }

    @Test
    fun looksFartherIfNothingIsNear() = runTest {
        // At zoom 10, the position is an eighth of the tile from its corner at the bottom left.
        val tiles = mapOf(12 to tileOf(), 10 to tileOf(TestPlace("village", 512, 3_584, "Village")))
        assertEquals("Village", finder(tiles).nameInTheMiddle())
    }

    @Test
    fun prefersTheLanguageOfThePhone() = runTest {
        val names = mapOf("name" to "मुंबई", "name:en" to "Mumbai", "name:latin" to "Mumbaī", "name:de" to "Bombay")
        val finder = finder(mapOf(12 to tileOf(TestPlace("city", 2_048, 2_048, names))))

        assertEquals("Bombay", finder.nameInTheMiddle("de"))
        assertEquals("Mumbaī", finder.nameInTheMiddle("fr"))
    }

    @Test
    fun asksForEachTileOnce() = runTest {
        val finder = finder(mapOf(12 to tileOf(TestPlace("suburb", 2_048, 2_048, "Suburb"))))
        repeat(3) { finder.nameInTheMiddle() }

        assertEquals(listOf(PlaceFinder.DESCRIPTION_URL, "https://tiles.test/v1/12/2048/2047.pbf"), requests)
    }

    @Test
    fun strangeAnswersAreErrorsToTryAgain() {
        for (answer in listOf(null, "", "<html>Log in to this Wi-Fi</html>", """{"tiles":[]}""", """{"tiles":["ftp://x"]}""")) {
            val finder = PlaceFinder { answer?.encodeToByteArray() }
            assertThrows(answer, IOException::class.java) { runBlocking { finder.nameInTheMiddle() } }
        }
    }
}
