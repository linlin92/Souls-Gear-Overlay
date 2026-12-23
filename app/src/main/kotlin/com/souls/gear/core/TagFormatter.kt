package com.souls.gear.core

object TagFormatter {
    const val SEP = "-"

    /** Tie-break rank: ATK, then CD, then PEN, then the rest in enum order. */
    private fun rank(t: StatType): Int = when (t) {
        StatType.ATK -> 0
        StatType.CRIT_DMG -> 1
        StatType.PEN -> 2
        else -> 3 + t.ordinal
    }

    /** Auto tag: codes of the two highest-value distinct stats, higher first, e.g. `DO-PEN`. */
    fun compactTag(substats: List<Substat>): String =
        substats.distinctBy { it.type }
            .sortedWith(compareByDescending<Substat> { it.value }.thenBy { rank(it.type) })
            .take(2)
            .joinToString(SEP) { it.type.code }
}
