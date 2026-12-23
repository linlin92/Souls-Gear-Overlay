package com.souls.gear.core

/** A preset piece that a candidate reading matched, with its optional hero label. */
data class PresetPiece(val board: BoardKey, val item: GearItem, val hero: String)

object ReplaceMatcher {
    const val CELLS = 10 // 5x2 picker grid

    /** Slot used for geometry of picker cell [i] (0..9) on the 5-column grid. */
    fun slotOf(i: Int) = Slot(i / Slot.COLS, i % Slot.COLS)

    /**
     * Finds the preset piece a candidate [reading] corresponds to: same set of substat types first,
     * otherwise same compact tag. Null when no preset or nothing matches.
     */
    fun find(reading: List<Substat>, preset: Preset?, store: BoardStore): PresetPiece? {
        if (preset == null || reading.isEmpty()) return null
        val pieces = preset.boards.flatMap { (board, slots) ->
            slots.sortedWith(compareBy({ it.row }, { it.col })).mapNotNull { s ->
                store.gearOn(board)[s]?.takeIf { it.substats.isNotEmpty() }
                    ?.let { PresetPiece(board, it, preset.heroLabel(board, s)) }
            }
        }
        val types = reading.map { it.type }.toSet()
        val tag = TagFormatter.compactTag(reading)
        return pieces.firstOrNull { p -> p.item.substats.map { it.type }.toSet() == types }
            ?: pieces.firstOrNull { p -> TagFormatter.compactTag(p.item.substats) == tag }
    }

    /** One-line banner above the 5x2 grid. */
    fun summary(preset: Preset?, session: ReplaceSession, store: BoardStore): String {
        if (preset == null) return "No preset selected — showing substat tags"
        val hits = session.readings.toSortedMap().mapNotNull { (i, r) ->
            find(r, preset, store)?.let { "#${i + 1} (${TagFormatter.compactTag(r)})" }
        }
        return if (hits.isEmpty()) "${preset.name}: no matches yet" else "${preset.name} Matches: ${hits.joinToString(" · ")}"
    }
}

/**
 * Temporary, in-memory labels for the 5x2 picker. Immutable so it can sit in Compose state.
 * Identical consecutive readings are debounced; saved inventory maps are never touched.
 */
data class ReplaceSession(
    val active: Int = 0,
    val readings: Map<Int, List<Substat>> = emptyMap(),
    private val last: List<Substat>? = null,
) {
    /** Stamps [reading] on the active slot; returns `this` if empty or identical to the previous reading. */
    fun offer(reading: List<Substat>): ReplaceSession =
        if (reading.isEmpty() || reading == last) this
        else copy(readings = readings + (active to reading), last = reading)

    fun select(i: Int) = copy(active = ((i % ReplaceMatcher.CELLS) + ReplaceMatcher.CELLS) % ReplaceMatcher.CELLS)
    fun step(by: Int) = select(active + by)
    fun cleared() = ReplaceSession()
}
