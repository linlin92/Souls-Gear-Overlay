package com.souls.gear.core

/** Matching is always scoped to one board; [pool] is that board's mapped gear. */
object PresetMatcher {
    fun matches(preset: Preset?, board: BoardKey, pool: Map<Slot, GearItem>): List<GearItem> =
        if (preset == null) emptyList()
        else preset.slotsOn(board).mapNotNull { pool[it] }.sortedWith(compareBy({ it.slot.row }, { it.slot.col }))

    fun isMatch(preset: Preset?, board: BoardKey, slot: Slot, pool: Map<Slot, GearItem>): Boolean =
        preset != null && slot in preset.slotsOn(board) && slot in pool

    fun label(preset: Preset?, board: BoardKey, pool: Map<Slot, GearItem>): String {
        if (preset == null) return "No preset"
        val n = matches(preset, board, pool).size
        return "Preset: ${preset.name} · $n ${if (n == 1) "match" else "matches"}"
    }
}
