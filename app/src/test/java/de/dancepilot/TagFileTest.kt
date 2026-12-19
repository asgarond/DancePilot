package de.dancepilot

import de.dancepilot.metadata.Id3Reader
import de.dancepilot.metadata.TagFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** Uses short silent files in every supported format (made with ffmpeg). */
class TagFileTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun sample(extension: String): File {
        val file = folder.newFile("sample.$extension")
        javaClass.getResourceAsStream("/silence.$extension")!!.use { input -> file.outputStream().use(input::copyTo) }
        return file
    }

    @Test
    fun writtenTagsAreReadBackInEveryFormat() {
        for (extension in listOf("mp3", "ogg", "flac", "wav", "m4a")) {
            val file = sample(extension)
            TagFile.write(file, "Báilame", "Amaya Hnos", "Tanzmusik", "Slow Waltz")
            val tags = TagFile.read(file)
            assertEquals(extension, "Báilame", tags.title)
            assertEquals(extension, "Amaya Hnos", tags.artist)
            assertEquals(extension, "Tanzmusik", tags.album)
            assertEquals(extension, "Slow Waltz", tags.genre)
        }
    }

    @Test
    fun theLibraryScanCanReadAWrittenMp3() {
        val file = sample("mp3")
        TagFile.write(file, "Perfect", "Ed Sheeran", "Tanzmusik", "Walzer")
        val tags = file.inputStream().use(Id3Reader::read)
        assertEquals("Perfect", tags.title)
        assertEquals("Walzer", tags.genre)
    }

    @Test
    fun filingWritesTheGenreAndOnlyFillsGaps() {
        for (extension in listOf("mp3", "ogg", "flac", "wav", "m4a")) {
            val file = sample(extension)
            TagFile.write(file, "Perfect", "", "Album", "Pop")
            TagFile.writeDance(file, "Rumba", "Other", "Ed Sheeran")
            val tags = TagFile.read(file)
            assertEquals(extension, listOf("Perfect", "Ed Sheeran", "Album", "Rumba"), listOf(tags.title, tags.artist, tags.album, tags.genre))
        }
    }

    @Test
    fun anEmptyArtistLeavesNoArtistTag() {
        val file = sample("mp3")
        TagFile.write(file, "The one", "", "Tanzmusik", "Slow Waltz")
        assertNull(TagFile.read(file).artist)
    }
}
