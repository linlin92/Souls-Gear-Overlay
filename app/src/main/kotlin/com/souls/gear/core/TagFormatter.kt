package com.souls.gear.core

object TagFormatter {
    const val SEP = "·"

    /** Compact 2-stat micro-tag from the first two distinct stats, e.g. `CRIT·DMG`. */
    fun compactTag(substats: List<Substat>): String =
        substats.map { it.type.tag }.distinct().take(2).joinToString(SEP)
}
