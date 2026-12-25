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

    /** Top-left equipped card's substat column: the candidate box mirrored across the screen centre. */
    fun equippedRect(candidate: NRect) = NRect(1f - candidate.right, candidate.top, 1f - candidate.left, candidate.bottom)

    /** Strip just above a card's substat box, where the item title sits. */
    fun titleStrip(box: NRect) = NRect(box.left, (box.top - 0.14f).coerceAtLeast(0f), box.right, box.top)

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

enum class ReplaceSlot(val label: String) {
    WPN("Wpn"), HELM("Helm"), ARMOR("Armor"), BOOTS("Boots");

    companion object {
        fun of(t: EquipType) = when (t) {
            EquipType.WEAPON -> WPN; EquipType.HAT -> HELM; EquipType.ROBE -> ARMOR; EquipType.BOOTS -> BOOTS
        }
    }
}

/**
 * One independent [ReplaceSession] per gear type, plus the auto-hide state. Hiding never drops readings.
 */
data class ReplaceSlots(
    val activeSlot: ReplaceSlot = ReplaceSlot.WPN,
    val sessions: Map<ReplaceSlot, ReplaceSession> = emptyMap(),
    val emptyPolls: Int = 0,
    val tagsHidden: Boolean = false,
    /** Top-left equipped card's reading; null while the popup isn't open. */
    val equipped: List<Substat>? = null,
    private val equippedNext: List<Substat>? = null,
    private val equippedMissing: Int = 0,
) {
    val session: ReplaceSession get() = sessions[activeSlot] ?: ReplaceSession()

    fun hasReadings(slot: ReplaceSlot) = sessions[slot]?.readings?.isNotEmpty() == true

    fun withSession(s: ReplaceSession) = copy(sessions = sessions + (activeSlot to s))

    /** Switching tabs shows that gear type's own readings and unhides. */
    fun selectSlot(slot: ReplaceSlot) = copy(activeSlot = slot, emptyPolls = 0, tagsHidden = false)

    /** Clears only the active gear type (cell back to #1). */
    fun clearActive() = withSession(ReplaceSession())

    /** Unhide (manual Read, Auto turned off). */
    fun reveal() = copy(emptyPolls = 0, tagsHidden = false)

    /** Feeds one OCR poll: a valid reading stamps + unhides; [HIDE_AFTER] empty polls in a row hide the tags. */
    fun poll(reading: List<Substat>): ReplaceSlots =
        if (reading.isEmpty()) {
            val n = emptyPolls + 1
            copy(emptyPolls = n, tagsHidden = tagsHidden || n >= HIDE_AFTER)
        } else withSession(session.offer(reading)).reveal()

    /**
     * Feeds the top-left equipped card. A *different* reading (confirmed on two polls, to ride out OCR
     * noise) means another hero/piece/swap: every temporary 5x2 label is dropped and the tab follows
     * [slot] when it was classified. [HIDE_AFTER] empty polls in a row mean the popup closed: labels are dropped.
     */
    fun observeEquipped(reading: List<Substat>, slot: ReplaceSlot?): ReplaceSlots {
        if (reading.isEmpty()) {
            val n = equippedMissing + 1
            return if (n >= HIDE_AFTER) copy(sessions = emptyMap(), equipped = null, equippedNext = null, equippedMissing = n, emptyPolls = 0, tagsHidden = false)
            else copy(equippedMissing = n)
        }
        val seen = copy(equippedMissing = 0)
        return when {
            reading == equipped -> seen.copy(equippedNext = null)
            equipped != null && reading != equippedNext -> seen.copy(equippedNext = reading)
            else -> seen.copy(
                equipped = reading, equippedNext = null,
                sessions = emptyMap(), emptyPolls = 0, tagsHidden = false,
                activeSlot = slot ?: activeSlot,
            )
        }
    }

    companion object { const val HIDE_AFTER = 2 }
}
