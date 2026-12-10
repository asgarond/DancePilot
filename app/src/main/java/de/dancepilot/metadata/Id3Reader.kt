package de.dancepilot.metadata

import java.io.InputStream

/** The tag fields the library needs. */
data class Id3Tags(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val bpm: Double? = null,
    val hasId3v2: Boolean = false,
)

/**
 * Small ID3v2.2, 2.3 and 2.4 reader for the start of an MP3 stream. It reads only the text frames the app uses
 * and skips everything else (pictures, unknown frames) without loading them. It never writes.
 */
object Id3Reader {
    private const val MAX_TAG_BYTES = 16L * 1024 * 1024
    private const val MAX_FRAME_BYTES = 64 * 1024

    fun read(input: InputStream): Id3Tags {
        val header = ByteArray(10)
        if (!readFully(input, header)) return Id3Tags()
        if (header[0] != 'I'.code.toByte() || header[1] != 'D'.code.toByte() || header[2] != '3'.code.toByte()) {
            return Id3Tags()
        }
        val major = header[3].toInt()
        if (major !in 2..4) return Id3Tags()
        val flags = u8(header[5])
        var remaining = minOf(synchsafe(header, 6).toLong(), MAX_TAG_BYTES)

        if (major >= 3 && flags and 0x40 != 0) {
            val ext = ByteArray(4)
            if (!readFully(input, ext)) return Id3Tags(hasId3v2 = true)
            val extBody = if (major == 4) synchsafe(ext, 0) - 4 else bigEndian32(ext, 0)
            if (extBody < 0 || extBody > remaining - 4) return Id3Tags(hasId3v2 = true)
            if (!skipFully(input, extBody.toLong())) return Id3Tags(hasId3v2 = true)
            remaining -= 4 + extBody
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var genre: String? = null
        var bpm: Double? = null

        val idLength = if (major == 2) 3 else 4
        val headerLength = if (major == 2) 6 else 10
        val frameHeader = ByteArray(headerLength)
        while (remaining >= headerLength) {
            if (!readFully(input, frameHeader)) break
            remaining -= headerLength
            if (frameHeader[0] == 0.toByte()) break // padding starts
            val id = String(frameHeader, 0, idLength, Charsets.ISO_8859_1)
            val size = when (major) {
                2 -> (u8(frameHeader[3]) shl 16) or (u8(frameHeader[4]) shl 8) or u8(frameHeader[5])
                3 -> bigEndian32(frameHeader, 4)
                else -> synchsafe(frameHeader, 4)
            }
            if (size < 0 || size > remaining) break
            val key = canonicalId(id)
            if (key != null && size in 1..MAX_FRAME_BYTES) {
                val body = ByteArray(size)
                if (!readFully(input, body)) break
                val text = decodeText(body)
                when (key) {
                    "TIT2" -> if (title == null) title = text
                    "TPE1" -> if (artist == null) artist = text
                    "TALB" -> if (album == null) album = text
                    "TCON" -> if (genre == null) genre = cleanGenre(text)
                    "TBPM" -> if (bpm == null) bpm = text?.trim()?.replace(',', '.')?.toDoubleOrNull()
                }
            } else if (!skipFully(input, size.toLong())) {
                break
            }
            remaining -= size
        }
        return Id3Tags(title, artist, album, genre, bpm, hasId3v2 = true)
    }

    /** Maps the version 2.2 frame ids to the 2.3 ones; returns null for frames we do not read. */
    private fun canonicalId(id: String): String? = when (id) {
        "TIT2", "TT2" -> "TIT2"
        "TPE1", "TP1" -> "TPE1"
        "TALB", "TAL" -> "TALB"
        "TCON", "TCO" -> "TCON"
        "TBPM", "TBP" -> "TBPM"
        else -> null
    }

    /** A genre may be written as "(17)Rock" or "(17)"; the numeric ID3v1 codes are not mapped, only the text. */
    private fun cleanGenre(text: String?): String? {
        if (text == null) return null
        val match = Regex("^\\((\\d+)\\)(.*)$").find(text.trim())
        val value = if (match != null) match.groupValues[2] else text
        return value.trim().ifEmpty { null }
    }

    private fun decodeText(body: ByteArray): String? {
        if (body.isEmpty()) return null
        val charset = when (body[0].toInt()) {
            0 -> Charsets.ISO_8859_1
            1 -> Charsets.UTF_16
            2 -> Charsets.UTF_16BE
            else -> Charsets.UTF_8
        }
        val text = String(body, 1, body.size - 1, charset).trimEnd('\u0000').trim()
        return text.replace('\u0000', ';').ifEmpty { null }
    }

    private fun u8(b: Byte): Int = b.toInt() and 0xFF

    private fun synchsafe(b: ByteArray, offset: Int): Int =
        (u8(b[offset]) shl 21) or (u8(b[offset + 1]) shl 14) or (u8(b[offset + 2]) shl 7) or u8(b[offset + 3])

    private fun bigEndian32(b: ByteArray, offset: Int): Int =
        (u8(b[offset]) shl 24) or (u8(b[offset + 1]) shl 16) or (u8(b[offset + 2]) shl 8) or u8(b[offset + 3])

    private fun readFully(input: InputStream, buffer: ByteArray): Boolean {
        var read = 0
        while (read < buffer.size) {
            val n = input.read(buffer, read, buffer.size - read)
            if (n < 0) return false
            read += n
        }
        return true
    }

    private fun skipFully(input: InputStream, count: Long): Boolean {
        var left = count
        while (left > 0) {
            val skipped = input.skip(left)
            if (skipped > 0) {
                left -= skipped
            } else {
                if (input.read() < 0) return false
                left--
            }
        }
        return true
    }
}
