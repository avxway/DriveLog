package com.drivelog.app.data.places

import java.io.IOException

/**
 * Finds the name of the suburb, village or town at a position, from the same OpenFreeMap tiles that the map is
 * drawn from. Its server sees which tile is asked for, which is a square of about 10 km, but never the position.
 *
 * @param download returns the content of a web address, or null if there is nothing. Throws [IOException].
 */
class PlaceFinder(private val download: suspend (url: String) -> ByteArray?) {

    private var tileUrl: String? = null

    /** Trips often start and end close together, and at the same places as other trips. */
    private val tiles = object : LinkedHashMap<String, List<MapPlace>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<MapPlace>>) = size > MAX_TILES
    }

    /**
     * Null if there is no place nearby. Throws [IOException] if that cannot be found out now.
     *
     * @param language of the name, for example "en". Not every place has a name in every language.
     */
    suspend fun nameAt(latitude: Double, longitude: Double, language: String): String? {
        for (zoom in ZOOMS) {
            val position = TilePosition.of(latitude, longitude, zoom)
            nearest(placesIn(position), position)?.let { place ->
                val names = place.names
                return names["name:$language"] ?: names["name:latin"] ?: names["name"]
            }
        }
        return null
    }

    private suspend fun placesIn(tile: TilePosition): List<MapPlace> {
        val key = "${tile.zoom}/${tile.x}/${tile.y}"
        tiles[key]?.let { return it }
        val url = findTileUrl()
            .replace("{z}", tile.zoom.toString())
            .replace("{x}", tile.x.toString())
            .replace("{y}", tile.y.toString())
        val places = try {
            download(url)?.let(::readPlaces).orEmpty()
        } catch (e: IllegalArgumentException) {
            throw IOException("Unreadable tile", e)
        }
        return places.also { tiles[key] = it }
    }

    /** The address contains the date of the map data, so it changes every week. */
    private suspend fun findTileUrl(): String = tileUrl ?: run {
        val description = download(DESCRIPTION_URL)?.decodeToString().orEmpty()
        val url = TILES_IN_JSON.find(description)?.groupValues?.get(1)?.replace("\\/", "/")
        if (url == null || !url.startsWith("https://")) throw IOException("No address of the tiles")
        url.also { tileUrl = it }
    }

    internal companion object {
        const val DESCRIPTION_URL = "https://tiles.openfreemap.org/planet"
        const val MAX_TILES = 12

        /** The first address in the list. Nothing else in the file matters here. */
        val TILES_IN_JSON = Regex(""""tiles"\s*:\s*\[\s*"([^"]+)"""")

        /** The first has suburbs. The second reaches farther, for the countryside. */
        val ZOOMS = listOf(12, 10)

        /** How far away the middle of a place may be. */
        private val REACH_METERS = mapOf(
            "neighbourhood" to 1_500.0,
            "quarter" to 2_000.0,
            "suburb" to 3_000.0,
            "borough" to 5_000.0,
            "hamlet" to 2_000.0,
            "village" to 4_000.0,
            "town" to 7_000.0,
            "city" to 20_000.0,
        )

        /** The closest place for its size. A city is the last choice, because it says the least. */
        fun nearest(places: List<MapPlace>, position: TilePosition): MapPlace? = places
            .filter { it.names.isNotEmpty() }
            .mapNotNull { place -> REACH_METERS[place.kind]?.let { place to place.metersFrom(position) / it } }
            .filter { (_, distance) -> distance <= 1 }
            .minWithOrNull(compareBy({ (place, _) -> place.kind == "city" }, { (_, distance) -> distance }))
            ?.first
    }
}
