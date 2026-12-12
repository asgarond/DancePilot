package de.dancepilot

import de.dancepilot.metadata.Id3Reader
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Id3ReaderTest {
    private fun frame23(id: String, text: String, encoding: Int = 0): ByteArray {
        val body = byteArrayOf(encoding.toByte()) + text.toByteArray(Charsets.ISO_8859_1)
        val out = ByteArrayOutputStream()
        out.write(id.toByteArray(Charsets.ISO_8859_1))
        out.write(byteArrayOf((body.size ushr 24).toByte(), (body.size ushr 16).toByte(), (body.size ushr 8).toByte(), body.size.toByte()))
        out.write(byteArrayOf(0, 0))
        out.write(body)
        return out.toByteArray()
    }

    private fun tag23(vararg frames: ByteArray, padding: Int = 0): ByteArray {
        val body = frames.fold(ByteArray(0)) { acc, f -> acc + f } + ByteArray(padding)
        val size = body.size
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
            ((size shr 21) and 0x7F).toByte(), ((size shr 14) and 0x7F).toByte(),
            ((size shr 7) and 0x7F).toByte(), (size and 0x7F).toByte(),
        )
        return header + body
    }

    @Test
    fun readsTitleArtistAlbumGenreAndBpm() {
        val tag = tag23(
            frame23("TIT2", "Bailando Bachata"),
            frame23("TPE1", "Chayanne"),
            frame23("TALB", "Tanzmusik"),
            frame23("TCON", "Bachata"),
            frame23("TBPM", "128"),
            padding = 20,
        )
        val tags = Id3Reader.read(ByteArrayInputStream(tag + ByteArray(100)))
        assertTrue(tags.hasId3v2)
        assertEquals("Bailando Bachata", tags.title)
        assertEquals("Chayanne", tags.artist)
        assertEquals("Tanzmusik", tags.album)
        assertEquals("Bachata", tags.genre)
        assertEquals(128.0, tags.bpm!!, 0.0)
    }

    @Test
    fun skipsUnknownFramesAndReadsTheOnesAfterThem() {
        val tag = tag23(frame23("APIC", "x".repeat(5000)), frame23("TCON", "Tango"))
        assertEquals("Tango", Id3Reader.read(ByteArrayInputStream(tag)).genre)
    }

    @Test
    fun numericGenreCodeIsNotTreatedAsText() {
        val tags = Id3Reader.read(ByteArrayInputStream(tag23(frame23("TCON", "(17)"))))
        assertNull(tags.genre)
    }

    @Test
    fun fileWithoutId3v2HasNoTags() {
        val tags = Id3Reader.read(ByteArrayInputStream(ByteArray(200) { 0x55 }))
        assertFalse(tags.hasId3v2)
        assertNull(tags.genre)
    }

    @Test
    fun truncatedTagDoesNotCrash() {
        val tag = tag23(frame23("TIT2", "Hello"), frame23("TCON", "Jive"))
        val tags = Id3Reader.read(ByteArrayInputStream(tag.copyOf(tag.size - 6)))
        assertEquals("Hello", tags.title)
        assertNull(tags.genre)
    }
}
