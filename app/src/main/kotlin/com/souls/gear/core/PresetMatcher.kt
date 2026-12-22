package com.souls.gear.core

object PresetMatcher {
    fun matches(preset: Preset?, pool: Map<Slot, GearItem>): List<GearItem> =
        if (preset == null) emptyList() else preset.slots.mapNotNull { pool[it] }.sortedWith(compareBy({ it.slot.row }, { it.slot.col }))

    fun isMatch(preset: Preset?, slot: Slot, pool: Map<Slot, GearItem>): Boolean =
        preset != null && slot in preset.slots && slot in pool

    fun label(preset: Preset?, pool: Map<Slot, GearItem>): String {
        if (preset == null) return "No preset"
        val n = matches(preset, pool).size
        return "Preset: ${preset.name} · $n ${if (n == 1) "match" else "matches"}"
    }
}
