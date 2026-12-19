package de.dancepilot.domain

/** The two columns of dance tiles. */
enum class DanceGroup(val label: String) {
    STANDARD("Standard"),
    LATIN("Latein"),
}

/**
 * The twelve dances with their fixed three-letter codes (specification 2, plus Paso Doble). Display names (English) and tag
 * aliases are kept apart from the codes, so a code stays valid when a label changes. The order here is the order of
 * the tiles. Paso Doble is listed under Standard at the user's wish.
 *
 * Aliases are compared after [normalize]: lower case, "-" and "_" turned into spaces, spaces collapsed.
 */
enum class DanceType(val code: String, val label: String, val group: DanceGroup, aliases: List<String>) {
    SWZ("SWZ", "Slow Waltz", DanceGroup.STANDARD, listOf("slow waltz", "english waltz", "langsamer walzer")),
    TGO("TGO", "Tango", DanceGroup.STANDARD, listOf("tango")),

    // The user's decision (2026-11-22): a plain "Walzer" in the genre tag means Viennese Waltz.
    VWZ("VWZ", "Viennese Waltz", DanceGroup.STANDARD, listOf("viennese waltz", "wiener walzer", "walzer")),
    SLF("SLF", "Slow Foxtrot", DanceGroup.STANDARD, listOf("slowfox", "slow fox", "slow foxtrot", "slow foxtrott")),
    QST("QST", "Quickstep", DanceGroup.STANDARD, listOf("quickstep", "quick step")),
    PAD("PAD", "Paso Doble", DanceGroup.STANDARD, listOf("paso doble", "pasodoble", "paso")),

    SBA("SBA", "Samba", DanceGroup.LATIN, listOf("samba")),
    CHA("CHA", "Cha-Cha-Cha", DanceGroup.LATIN, listOf("cha cha", "cha cha cha", "chacha", "chachacha")),
    RBA("RBA", "Rumba", DanceGroup.LATIN, listOf("rumba")),
    JVE("JVE", "Jive", DanceGroup.LATIN, listOf("jive")),
    MBO("MBO", "Mambo", DanceGroup.LATIN, listOf("mambo")),
    BCT("BCT", "Bachata", DanceGroup.LATIN, listOf("bachata")),
    ;

    private val normalizedAliases: Set<String> = aliases.map { normalizeDanceText(it) }.toSet()

    companion object {
        fun normalize(text: String): String = normalizeDanceText(text)

        fun fromCode(code: String?): DanceType? = entries.firstOrNull { it.code == code }

        /** The dance a file or folder name spells out, as in the genre tag or by its tile code ("RBA"). */
        fun fromName(text: String): DanceType? = fromGenre(text) ?: fromCode(text.trim().uppercase())

        /**
         * Finds the dance named in a genre tag value, or null if the value names none. A tag may hold several
         * values (separated by NUL, ";" or "/"); the first one that names a dance wins.
         */
        fun fromGenre(raw: String?): DanceType? {
            if (raw.isNullOrBlank()) return null
            return raw.split('\u0000', ';', '/')
                .map { normalize(it) }
                .filter { it.isNotEmpty() }
                .firstNotNullOfOrNull { value -> entries.firstOrNull { value in it.normalizedAliases } }
        }
    }
}

/** Lower case, "-" and "_" turned into spaces, spaces collapsed. A plain function: an enum constructor cannot use its companion. */
private fun normalizeDanceText(text: String): String =
    text.lowercase().replace('-', ' ').replace('_', ' ').trim().replace(Regex("[ ]+"), " ")
