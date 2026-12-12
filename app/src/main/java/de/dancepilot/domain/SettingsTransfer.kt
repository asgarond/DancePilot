package de.dancepilot.domain

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * The user's own data of one device, to move it to another one (file or Bluetooth): saved tempo and favourite flag
 * per title, the five sequences and the five playlists.
 *
 * Titles are named by dance, title and artist, because the database ids differ from device to device. Playlists refer
 * to the titles by their position in [tracks].
 */
data class SettingsBundle(
    val tracks: List<TrackSetting>,
    val sequences: List<DanceSequence>,
    val playlists: List<BundlePlaylist>,
) {
    data class TrackSetting(
        val danceCode: String?,
        val title: String,
        val artist: String,
        val bpmSaved: Int?,
        val favorite: Boolean,
    ) {
        val key: String get() = trackKey(danceCode, title, artist)
    }

    data class BundlePlaylist(val name: String, val trackIndexes: List<Int>)

    /** Text form, see [decode]. */
    fun encode(): String = buildString {
        append(HEADER).append('\n')
        tracks.forEach { t ->
            line("T", t.danceCode.orEmpty(), t.title, t.artist, t.bpmSaved?.toString().orEmpty(), if (t.favorite) "1" else "0")
        }
        sequences.forEachIndexed { i, s -> line("S", i.toString(), s.name, s.encodeDances()) }
        playlists.forEachIndexed { i, p -> line("P", i.toString(), p.name, p.trackIndexes.joinToString(",")) }
    }

    /** Compressed bytes, for sending. */
    fun toBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(encode().toByteArray(Charsets.UTF_8)) }
        return out.toByteArray()
    }

    private fun StringBuilder.line(vararg fields: String) {
        append(fields.joinToString("\t") { escape(it) }).append('\n')
    }

    companion object {
        private const val HEADER = "DANCEPILOT-SETTINGS 1"

        /** Reads the text form; throws [IllegalArgumentException] for anything that is not a DancePilot settings file. */
        fun decode(text: String): SettingsBundle {
            val lines = text.split('\n').filter { it.isNotEmpty() }
            require(lines.firstOrNull() == HEADER) { "not a DancePilot settings file" }
            val tracks = mutableListOf<TrackSetting>()
            val sequences = MutableList(DanceSequence.REGISTERS) { DanceSequence() }
            val playlists = MutableList(Playlist.REGISTERS) { BundlePlaylist("", emptyList()) }
            for (line in lines.drop(1)) {
                val f = line.split('\t').map { unescape(it) }
                when (f[0]) {
                    "T" -> if (f.size >= 6) {
                        tracks += TrackSetting(f[1].ifEmpty { null }, f[2], f[3], f[4].toIntOrNull(), f[5] == "1")
                    }
                    "S" -> f.getOrNull(1)?.toIntOrNull()?.takeIf { it in sequences.indices && f.size >= 4 }?.let {
                        sequences[it] = DanceSequence.decode(f[2], f[3])
                    }
                    "P" -> f.getOrNull(1)?.toIntOrNull()?.takeIf { it in playlists.indices && f.size >= 4 }?.let {
                        playlists[it] = BundlePlaylist(f[2], f[3].split(',').mapNotNull { n -> n.toIntOrNull() })
                    }
                }
            }
            return SettingsBundle(tracks, sequences, playlists)
        }

        fun fromBytes(bytes: ByteArray): SettingsBundle =
            decode(GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }.toString(Charsets.UTF_8))

        private fun escape(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n")

        private fun unescape(s: String): String {
            if ('\\' !in s) return s
            val out = StringBuilder(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (s[i + 1]) {
                        't' -> out.append('\t')
                        'n' -> out.append('\n')
                        else -> out.append(s[i + 1])
                    }
                    i += 2
                } else {
                    out.append(c)
                    i++
                }
            }
            return out.toString()
        }
    }
}

/** How a title is recognised on another device: dance, title and artist, ignoring case and extra spaces. */
fun trackKey(danceCode: String?, title: String, artist: String?): String {
    fun norm(s: String?) = s.orEmpty().trim().replace(Regex("[ ]+"), " ").lowercase(Locale.ROOT)
    return norm(danceCode) + "|" + norm(title) + "|" + norm(artist)
}

/** The three answers to a transfer. */
enum class ImportMode {
    /** Tempos and favourite flags of the sent titles, and every sent sequence and playlist, replace the own ones. */
    ALL,

    /** Only what is not set here yet: tempos of titles without an own tempo, new favourites, empty registers. */
    ONLY_UNADJUSTED,
}

/** A local title as the import sees it. */
data class LocalTrack(val id: Long, val key: String, val bpmSaved: Int?, val favorite: Boolean)

/** What an import changes; worked out first, written afterwards. */
data class ImportPlan(
    val tempos: Map<Long, Int>,
    val favorites: Map<Long, Boolean>,
    val sequences: Map<Int, DanceSequence>,
    val playlists: Map<Int, Playlist>,
    /** Sent titles that have no counterpart on this device. */
    val notFound: Int,
)

/** Works out the changes of importing [bundle] in [mode] into the local data. */
fun planImport(
    bundle: SettingsBundle,
    local: List<LocalTrack>,
    localSequences: List<DanceSequence>,
    localPlaylists: List<Playlist>,
    mode: ImportMode,
): ImportPlan {
    val byKey = local.groupBy { it.key }
    val tempos = mutableMapOf<Long, Int>()
    val favorites = mutableMapOf<Long, Boolean>()
    var notFound = 0
    // Local ids for each sent title, in the order of the bundle, for the playlists.
    val matches = bundle.tracks.map { sent ->
        val found = byKey[sent.key].orEmpty()
        if (found.isEmpty()) notFound++
        for (t in found) {
            val bpm = sent.bpmSaved
            if (bpm != null && bpm != t.bpmSaved && (mode == ImportMode.ALL || t.bpmSaved == null)) tempos[t.id] = bpm
            when (mode) {
                ImportMode.ALL -> if (sent.favorite != t.favorite) favorites[t.id] = sent.favorite
                ImportMode.ONLY_UNADJUSTED -> if (sent.favorite && !t.favorite) favorites[t.id] = true
            }
        }
        found.map { it.id }
    }

    val sequences = mutableMapOf<Int, DanceSequence>()
    bundle.sequences.forEachIndexed { i, s ->
        if (s.isEmpty || i >= DanceSequence.REGISTERS) return@forEachIndexed
        val own = localSequences.getOrNull(i)
        if ((mode == ImportMode.ALL || own == null || own.isEmpty) && own != s) sequences[i] = s
    }

    val playlists = mutableMapOf<Int, Playlist>()
    bundle.playlists.forEachIndexed { i, p ->
        if (i >= Playlist.REGISTERS) return@forEachIndexed
        val ids = p.trackIndexes.mapNotNull { matches.getOrNull(it)?.firstOrNull() }
        if (ids.isEmpty()) return@forEachIndexed
        val own = localPlaylists.getOrNull(i)
        val result = Playlist(p.name, ids)
        if ((mode == ImportMode.ALL || own == null || own.isEmpty) && own != result) playlists[i] = result
    }
    return ImportPlan(tempos, favorites, sequences, playlists, notFound)
}
