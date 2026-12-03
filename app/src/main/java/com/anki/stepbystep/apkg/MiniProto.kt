package com.anki.stepbystep.apkg

/**
 * Just enough protobuf to read the handful of values that modern Anki collections keep in
 * opaque blobs (note-type template formats, and the media manifest of a v3 `.apkg`).
 *
 * We never need the real schema: we walk the wire format, pick a field by its number and
 * either take its bytes or descend into it. Unknown fields are skipped, which is exactly
 * what the wire format is designed for, so newer Anki versions stay readable.
 */
object MiniProto {

    const val WIRE_VARINT = 0
    const val WIRE_FIXED64 = 1
    const val WIRE_LENGTH = 2
    const val WIRE_FIXED32 = 5

    class Field(val number: Int, val wireType: Int, val varint: Long, val bytes: ByteArray?)

    /** Decodes the top-level fields of [buf]. Returns an empty list if the blob is malformed. */
    fun fields(buf: ByteArray): List<Field> {
        val out = ArrayList<Field>()
        var i = 0
        try {
            while (i < buf.size) {
                val key = readVarint(buf, i) ?: return out
                i = key.next
                val number = (key.value ushr 3).toInt()
                val wire = (key.value and 0x7L).toInt()
                if (number == 0) return out
                when (wire) {
                    WIRE_VARINT -> {
                        val v = readVarint(buf, i) ?: return out
                        i = v.next
                        out += Field(number, wire, v.value, null)
                    }
                    WIRE_FIXED64 -> {
                        if (i + 8 > buf.size) return out
                        out += Field(number, wire, 0L, buf.copyOfRange(i, i + 8))
                        i += 8
                    }
                    WIRE_LENGTH -> {
                        val len = readVarint(buf, i) ?: return out
                        i = len.next
                        val end = i + len.value.toInt()
                        if (len.value < 0 || end > buf.size || end < i) return out
                        out += Field(number, wire, len.value, buf.copyOfRange(i, end))
                        i = end
                    }
                    WIRE_FIXED32 -> {
                        if (i + 4 > buf.size) return out
                        out += Field(number, wire, 0L, buf.copyOfRange(i, i + 4))
                        i += 4
                    }
                    else -> return out
                }
            }
        } catch (_: Exception) {
            // A truncated or foreign blob just yields whatever we managed to read.
        }
        return out
    }

    /** First length-delimited field [number], decoded as UTF-8. */
    fun string(buf: ByteArray, number: Int): String? =
        fields(buf).firstOrNull { it.number == number && it.wireType == WIRE_LENGTH }
            ?.bytes?.toString(Charsets.UTF_8)

    /** Every length-delimited occurrence of field [number], in wire order. */
    fun repeated(buf: ByteArray, number: Int): List<ByteArray> =
        fields(buf).filter { it.number == number && it.wireType == WIRE_LENGTH }
            .mapNotNull { it.bytes }

    private class Varint(val value: Long, val next: Int)

    private fun readVarint(buf: ByteArray, start: Int): Varint? {
        var result = 0L
        var shift = 0
        var i = start
        while (i < buf.size && shift < 64) {
            val b = buf[i].toInt()
            result = result or ((b and 0x7F).toLong() shl shift)
            i++
            if (b and 0x80 == 0) return Varint(result, i)
            shift += 7
        }
        return null
    }
}
