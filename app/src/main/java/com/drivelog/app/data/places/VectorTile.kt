package com.drivelog.app.data.places

import kotlin.math.asinh
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.PI
import kotlin.math.tan

/** The square of the map that a position lies in, and where in it. */
data class TilePosition(val zoom: Int, val x: Int, val y: Int, val inX: Double, val inY: Double, val tileMeters: Double) {

    companion object {
        fun of(latitude: Double, longitude: Double, zoom: Int): TilePosition {
            val count = 1 shl zoom
            // The map ends here, so a tile exists for every position.
            val radians = latitude.coerceIn(-85.05, 85.05) * PI / 180
            val x = (longitude + 180) / 360 * count
            val y = (1 - asinh(tan(radians)) / PI) / 2 * count
            val column = floor(x).toInt().coerceIn(0, count - 1)
            val row = floor(y).toInt().coerceIn(0, count - 1)
            return TilePosition(zoom, column, row, x - column, y - row, 40_075_016.7 * cos(radians) / count)
        }
    }
}

/** A named point on the map. [names] has the keys of OpenMapTiles, such as "name" and "name:en". */
data class MapPlace(val kind: String, val names: Map<String, String>, val inX: Double, val inY: Double) {

    fun metersFrom(position: TilePosition): Double =
        hypot(inX - position.inX, inY - position.inY) * position.tileMeters
}

/**
 * Reads the places from a map tile in the Mapbox Vector Tile format, which is a Protocol Buffer. Only this much
 * of the format is needed, so there is no library for it. Throws [IllegalArgumentException] if it is damaged.
 */
fun readPlaces(tile: ByteArray): List<MapPlace> = try {
    val places = mutableListOf<MapPlace>()
    ProtoReader(tile).forEachField { field, value -> if (field == 3) places += readPlaceLayer(value.message()) }
    places
} catch (e: IndexOutOfBoundsException) {
    throw IllegalArgumentException("Damaged tile", e)
}

private fun readPlaceLayer(layer: ProtoReader): List<MapPlace> {
    var name: String? = null
    var extent = 4_096.0
    val keys = mutableListOf<String>()
    val values = mutableListOf<String?>()
    val features = mutableListOf<ProtoReader>()
    layer.forEachField { field, value ->
        when (field) {
            1 -> name = value.text()
            2 -> features += value.message()
            3 -> keys += value.text()
            4 -> values += value.message().firstText()
            5 -> extent = value.number.toDouble()
        }
    }
    if (name != "place") return emptyList()

    return features.mapNotNull { feature ->
        var tags = emptyList<Long>()
        var geometry = emptyList<Long>()
        feature.forEachField { field, value ->
            when (field) {
                2 -> tags = value.message().numbers()
                4 -> geometry = value.message().numbers()
            }
        }
        val texts = tags.chunked(2).filter { it.size == 2 }
            .mapNotNull { (key, value) -> values[value.toInt()]?.let { keys[key.toInt()] to it } }
            .toMap()
        val kind = texts["class"]
        // One command, then the position from the corner of the tile.
        if (kind == null || geometry.size < 3) return@mapNotNull null
        MapPlace(
            kind = kind,
            names = texts.filterKeys { it == "name" || it.startsWith("name:") },
            inX = geometry[1].zigZag() / extent,
            inY = geometry[2].zigZag() / extent,
        )
    }
}

private fun Long.zigZag(): Long = (this ushr 1) xor -(this and 1)

/** A field is either a number or some bytes, which can be a text or another message. */
private class ProtoValue(val number: Long, private val bytes: ProtoReader?) {
    fun message(): ProtoReader = requireNotNull(bytes) { "Expected bytes" }
    fun text(): String = message().text()
}

private class ProtoReader(private val bytes: ByteArray, private var position: Int = 0, private val end: Int = bytes.size) {

    inline fun forEachField(action: (field: Int, value: ProtoValue) -> Unit) {
        while (position < end) {
            val key = number()
            val value = when ((key and 7).toInt()) {
                0 -> ProtoValue(number(), null)
                1 -> skip(8)
                2 -> {
                    val length = number()
                    require(length in 0..(end - position)) { "Wrong length" }
                    val start = position
                    position += length.toInt()
                    ProtoValue(0, ProtoReader(bytes, start, position))
                }
                5 -> skip(4)
                else -> throw IllegalArgumentException("Unknown type")
            }
            action((key ushr 3).toInt(), value)
        }
    }

    private fun skip(count: Int): ProtoValue {
        position += count
        return ProtoValue(0, null)
    }

    fun number(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            require(position < end && shift < 64) { "Damaged number" }
            val byte = bytes[position++].toLong()
            result = result or ((byte and 0x7F) shl shift)
            if (byte and 0x80 == 0L) return result
            shift += 7
        }
    }

    fun numbers(): List<Long> = buildList { while (position < end) add(number()) }

    fun text() = String(bytes, position, end - position, Charsets.UTF_8)

    /** Null if the value is a number. */
    fun firstText(): String? {
        var text: String? = null
        forEachField { field, value -> if (field == 1) text = value.text() }
        return text
    }
}
