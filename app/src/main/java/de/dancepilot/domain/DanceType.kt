package de.dancepilot.domain

/**
 * The eleven dances with their fixed three-letter codes (specification 2). Display names and tag aliases are kept
 * apart from the codes, so a code stays valid when a label changes.
 *
 * Aliases are compared after [normalize]: lower case, "-" and "_" turned into spaces, spaces collapsed.
 */
enum class DanceType(val code: String, val label: String, aliases: List<String>) {
    BCT("BCT", "Bachata", listOf("bachata")),
    CHA("CHA", "Cha-Cha-Cha", listOf("cha cha", "cha cha cha", "chacha", "chachacha")),
    JVE("JVE", "Jive", listOf("jive")),
    MBO("MBO", "Mambo", listOf("mambo")),
    QST("QST", "Quickstep", listOf("quickstep", "quick step")),
    RBA("RBA", "Rumba", listOf("rumba")),
    SBA("SBA", "Samba", listOf("samba")),
    SLF("SLF", "Slowfox", listOf("slowfox", "slow fox", "slow foxtrot", "slow foxtrott")),
    SWZ("SWZ", "Langsamer Walzer", listOf("slow waltz", "english waltz", "langsamer walzer")),
    TGO("TGO", "Tango", listOf("tango")),

    // The user's decision (2026-11-22): a plain "Walzer" in the genre tag means Viennese Waltz.
    VWZ("VWZ", "Wiener Walzer", listOf("viennese waltz", "wiener walzer", "walzer")),
    ;

    private val normalizedAliases: Set<String> = aliases.map { normalizeDanceText(it) }.toSet()

    companion object {
        fun normalize(text: String): String = normalizeDanceText(text)

        fun fromCode(code: String?): DanceType? = entries.firstOrNull { it.code == code }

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
