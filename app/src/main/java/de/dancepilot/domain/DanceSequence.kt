package de.dancepilot.domain

/** A stored order of dances with an optional name. It holds dances, never concrete titles (specification 6). */
data class DanceSequence(val name: String = "", val dances: List<DanceType> = emptyList()) {
    val isEmpty: Boolean get() = dances.isEmpty()

    /** The dances as stored text, for example "SWZ,TGO,VWZ". */
    fun encodeDances(): String = dances.joinToString(",") { it.code }

    companion object {
        /** The number of sequence registers. */
        const val REGISTERS = 5

        fun decode(name: String?, dances: String?): DanceSequence = DanceSequence(
            name = name.orEmpty(),
            dances = dances.orEmpty().split(',').mapNotNull { DanceType.fromCode(it) },
        )
    }
}
