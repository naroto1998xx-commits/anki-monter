package com.anki.stepbystep

import com.anki.stepbystep.apkg.MiniProto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class MiniProtoTest {

    private fun varint(value: Long, out: ByteArrayOutputStream) {
        var v = value
        while (true) {
            if (v and 0x7FL.inv() == 0L) {
                out.write(v.toInt())
                return
            }
            out.write(((v and 0x7F) or 0x80).toInt())
            v = v ushr 7
        }
    }

    private fun lengthDelimited(field: Int, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        varint((field.toLong() shl 3) or 2L, out)
        varint(payload.size.toLong(), out)
        out.write(payload)
        return out.toByteArray()
    }

    private fun varintField(field: Int, value: Long): ByteArray {
        val out = ByteArrayOutputStream()
        varint((field.toLong() shl 3) or 0L, out)
        varint(value, out)
        return out.toByteArray()
    }

    @Test
    fun `reads a string field by number`() {
        val blob = lengthDelimited(1, "{{Front}}".toByteArray()) +
            lengthDelimited(2, "{{FrontSide}}<hr>{{Back}}".toByteArray())
        assertEquals("{{Front}}", MiniProto.string(blob, 1))
        assertEquals("{{FrontSide}}<hr>{{Back}}", MiniProto.string(blob, 2))
    }

    @Test
    fun `missing fields come back null`() {
        assertNull(MiniProto.string(lengthDelimited(1, "x".toByteArray()), 7))
    }

    @Test
    fun `reads a varint field such as the note type kind`() {
        val blob = varintField(1, 1L) + lengthDelimited(3, ".card {}".toByteArray())
        val kind = MiniProto.fields(blob).first { it.number == 1 }
        assertEquals(MiniProto.WIRE_VARINT, kind.wireType)
        assertEquals(1L, kind.varint)
        assertEquals(".card {}", MiniProto.string(blob, 3))
    }

    @Test
    fun `large varints survive the multi byte encoding`() {
        val blob = varintField(4, 1_700_000_000_000L)
        assertEquals(1_700_000_000_000L, MiniProto.fields(blob).first().varint)
    }

    @Test
    fun `repeated entries keep their order, as the media manifest needs`() {
        val blob = lengthDelimited(1, lengthDelimited(1, "cat.jpg".toByteArray())) +
            lengthDelimited(1, lengthDelimited(1, "dog.mp3".toByteArray()))
        val names = MiniProto.repeated(blob, 1).map { MiniProto.string(it, 1) }
        assertEquals(listOf("cat.jpg", "dog.mp3"), names)
    }

    @Test
    fun `unknown fields are skipped rather than aborting the parse`() {
        val blob = varintField(9, 42L) + lengthDelimited(1, "here".toByteArray())
        assertEquals("here", MiniProto.string(blob, 1))
    }

    @Test
    fun `a truncated blob yields what could be read instead of throwing`() {
        val full = lengthDelimited(1, "abcdefgh".toByteArray())
        val truncated = full.copyOfRange(0, full.size - 3)
        assertTrue(MiniProto.fields(truncated).isEmpty())
    }

    @Test
    fun `random bytes do not crash the reader`() {
        MiniProto.fields(byteArrayOf(-1, -1, -1, 7, 0, 33))
    }
}
