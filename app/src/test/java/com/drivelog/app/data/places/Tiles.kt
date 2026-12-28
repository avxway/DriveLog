package com.drivelog.app.data.places

import java.io.ByteArrayOutputStream

/** Writes map tiles like the ones from the server, for tests. */
class TestPlace(val kind: String, val x: Int, val y: Int, val names: Map<String, String>) {
    constructor(kind: String, x: Int, y: Int, name: String) : this(kind, x, y, mapOf("name" to name))
}

fun tileOf(vararg places: TestPlace, layer: String = "place", extent: Int = 4_096): ByteArray = proto {
    // Another layer first, as in real tiles.
    bytes(3, proto { text(1, "water"); varint(5, 4_096) })
    bytes(3, proto {
        varint(15, 2)
        text(1, layer)
        val keys = places.flatMap { it.names.keys + "class" + "rank" }.distinct()
        val values = places.flatMap { it.names.values + it.kind }.distinct()
        for (place in places) {
            bytes(2, proto {
                varint(1, 42)
                bytes(2, proto {
                    for ((key, value) in place.names + ("class" to place.kind)) {
                        number(keys.indexOf(key).toLong())
                        number(values.indexOf(value).toLong())
                    }
                    // The rank is a number, which is the last value.
                    number(keys.indexOf("rank").toLong())
                    number(values.size.toLong())
                })
                varint(3, 1)
                bytes(4, proto { number(9); number(zigZag(place.x)); number(zigZag(place.y)) })
            })
        }
        keys.forEach { text(3, it) }
        values.forEach { bytes(4, proto { text(1, it) }) }
        bytes(4, proto { varint(4, 7) })
        varint(5, extent.toLong())
    })
}

private fun zigZag(value: Int): Long = ((value shl 1) xor (value shr 31)).toLong() and 0xFFFFFFFFL

private fun proto(write: ProtoWriter.() -> Unit): ByteArray = ProtoWriter().apply(write).out.toByteArray()

private class ProtoWriter {
    val out = ByteArrayOutputStream()

    fun number(value: Long) {
        var rest = value
        while (rest > 127) {
            out.write((rest and 127 or 128).toInt())
            rest = rest ushr 7
        }
        out.write(rest.toInt())
    }

    fun varint(field: Int, value: Long) {
        number(field * 8L)
        number(value)
    }

    fun bytes(field: Int, value: ByteArray) {
        number(field * 8L + 2)
        number(value.size.toLong())
        out.write(value)
    }

    fun text(field: Int, value: String) = bytes(field, value.encodeToByteArray())
}
