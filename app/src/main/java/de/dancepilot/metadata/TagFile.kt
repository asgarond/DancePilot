package de.dancepilot.metadata

import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.Tag
import org.jaudiotagger.tag.TagOptionSingleton
import org.jaudiotagger.audio.wav.WavOptions
import org.jaudiotagger.audio.wav.WavSaveOptions
import java.io.File
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Reads and writes the tags of a local file in any of the supported formats (MP3, OGG, FLAC, WAV, M4A), using the
 * jaudiotagger library. It works on real files only, so a document from the music folder is copied to the cache first.
 */
object TagFile {
    // The library logs every frame it reads; keep a reference so the level is not lost.
    private val libraryLog: Logger = Logger.getLogger("org.jaudiotagger").apply { level = Level.OFF }

    init {
        TagOptionSingleton.getInstance().apply {
            isAndroid = true
            // WAV has two kinds of tags; use the ID3 one, which holds all fields, and keep the old kind in step.
            wavOptions = WavOptions.READ_ID3_ONLY_AND_SYNC
            wavSaveOptions = WavSaveOptions.SAVE_BOTH_AND_SYNC
        }
    }

    /** The file name's extension decides the format. Throws if the file cannot be read. */
    fun read(file: File): Id3Tags {
        libraryLog.level = Level.OFF
        val tag = AudioFileIO.read(file).tag ?: return Id3Tags()
        return Id3Tags(
            title = tag.value(FieldKey.TITLE),
            artist = tag.value(FieldKey.ARTIST),
            album = tag.value(FieldKey.ALBUM),
            genre = tag.value(FieldKey.GENRE),
            bpm = tag.value(FieldKey.BPM)?.replace(',', '.')?.toDoubleOrNull(),
        )
    }

    /** Writes the four fields into the file; an empty value removes the field. Other tags stay as they are. */
    fun write(file: File, title: String, artist: String, album: String, genre: String) {
        libraryLog.level = Level.OFF
        val audio = AudioFileIO.read(file)
        val tag = audio.tagOrCreateAndSetDefault
        listOf(
            FieldKey.TITLE to title,
            FieldKey.ARTIST to artist,
            FieldKey.ALBUM to album,
            FieldKey.GENRE to genre,
        ).forEach { (key, value) ->
            if (value.isBlank()) tag.deleteField(key) else tag.setField(key, value)
        }
        audio.commit()
    }

    /** Writes only the genre; every other tag stays as it is. */
    fun writeGenre(file: File, genre: String) {
        libraryLog.level = Level.OFF
        val audio = AudioFileIO.read(file)
        audio.tagOrCreateAndSetDefault.setField(FieldKey.GENRE, genre)
        audio.commit()
    }

    private fun Tag.value(key: FieldKey): String? =
        runCatching { getFirst(key) }.getOrNull()?.trim()?.ifEmpty { null }
}
