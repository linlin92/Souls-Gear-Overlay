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

    /**
     * Equipped icon, derived from the calibrated [eqOcr] and [grid] so it holds on any aspect ratio: centred on the
     * stat box, square in pixels ([aspect] = screenW / screenH), ending [grid].height * 0.45 above the stat box.
     */
    fun equippedIcon(eqOcr: NRect, grid: NRect, aspect: Float): NRect {
        val w = eqOcr.width * 0.4f
        val h = w * aspect
        val cx = (eqOcr.left + eqOcr.right) / 2f
        val bottom = (eqOcr.top - grid.height * 0.45f).coerceAtLeast(h)
        return NRect(cx - w / 2f, bottom - h, cx + w / 2f, bottom)
    }

    /** Generous band right above a card's substat [box] (scaled by the calibrated [grid] height) holding the item title. */
    fun titleStrip(box: NRect, grid: NRect) = NRect(box.left, (box.top - grid.height * 0.65f).coerceAtLeast(0f), box.right, box.top)

    /** One-line banner above the 5x2 grid. */
    fun summary(preset: Preset?, session: ReplaceSession, store: BoardStore, pageOffset: Int = 0): String {
        if (preset == null) return "No preset selected, showing substat tags"
        val hits = session.readings.toSortedMap().mapNotNull { (i, r) ->
            find(r, preset, store)?.let { "#${pageOffset + i + 1} (${TagFormatter.compactTag(r)})" }
        }
        return if (hits.isEmpty()) "${preset.name}: no matches yet" else "${preset.name} Matches: ${hits.joinToString(", ")}"
    }
}

/**
 * Temporary, in-memory labels for the 5x2 picker. Immutable so it can sit in Compose state.
 * Identical consecutive readings are debounced; saved inventory maps are never touched.
 */
data class ReplaceSession(
    /** 0..9 within the page, or [EQUIPPED] while the top-left equipped card is the current step. */
    val active: Int = 0,
    val readings: Map<Int, List<Substat>> = emptyMap(),
    private val last: List<Substat>? = null,
) {
    /** Stamps [reading] on the active slot; returns `this` if empty or identical to the previous reading. */
    fun offer(reading: List<Substat>): ReplaceSession =
        if (active < 0 || reading.isEmpty() || reading == last) this
        else copy(readings = readings + (active to reading), last = reading)

    fun select(i: Int) = copy(active = ((i % ReplaceMatcher.CELLS) + ReplaceMatcher.CELLS) % ReplaceMatcher.CELLS)
    fun step(by: Int) = if (active < 0) select(if (by > 0) 0 else ReplaceMatcher.CELLS - 1) else select(active + by)
    fun cleared() = ReplaceSession()

    companion object { const val EQUIPPED = -1 }
}

/** Key of one temporary Replace label set. */
data class SessionKey(val cls: GearClass, val slot: ReplaceSlot, val page: Int)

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
    /** One session per (gear type, page); a page holds [ReplaceMatcher.CELLS] slots. */
    val sessions: Map<SessionKey, ReplaceSession> = emptyMap(),
    /** INT / AGI / STR: readings are bucketed by (class, gear type, page). */
    val gearClass: GearClass = GearClass.INT,
    /** 0-based picker page: Page 1 = slots 1-10, Page 2 = 11-20, ... */
    val page: Int = 0,
    val emptyPolls: Int = 0,
    val tagsHidden: Boolean = false,
    /** Top-left equipped card's reading; null while the popup isn't open. */
    val equipped: List<Substat>? = null,
    private val equippedNext: List<Substat>? = null,
    private val equippedMissing: Int = 0,
) {
    /** Fresh sessions start on the Equipped step until the equipped card has been read, then on slot #1. */
    private fun fresh() = ReplaceSession(active = if (equipped != null) 0 else ReplaceSession.EQUIPPED)

    val session: ReplaceSession get() = sessions[key] ?: fresh()

    /** Label of the current step: "Equipped" or "Slot #N" (numbered across pages). */
    val stepLabel: String get() = session.active.let { if (it < 0) "Equipped" else "Slot #${page * ReplaceMatcher.CELLS + it + 1}" }

    private val key get() = SessionKey(gearClass, activeSlot, page)

    fun hasReadings(slot: ReplaceSlot) = sessions.any { (k, v) -> k.cls == gearClass && k.slot == slot && v.readings.isNotEmpty() }

    fun withSession(s: ReplaceSession) = copy(sessions = sessions + (key to s))

    /** Manual class pick; wins until the next confident auto-detection. */
    fun selectClass(c: GearClass) = copy(gearClass = c, emptyPolls = 0, tagsHidden = false)

    /** Slot stepper; stepping back from slot #1 on page 1 goes to the Equipped step. */
    fun stepSlot(by: Int): ReplaceSlots {
        val s = session
        return if (by < 0 && s.active == 0 && page == 0) withSession(s.copy(active = ReplaceSession.EQUIPPED)) else withSession(s.step(by))
    }

    /** Pager: shows only that page's 10 slots; other pages are untouched. */
    fun stepPage(by: Int) = copy(page = ((page + by) % PAGES + PAGES) % PAGES, emptyPolls = 0, tagsHidden = false)

    /** Switching tabs shows that gear type's own readings and unhides. */
    fun selectSlot(slot: ReplaceSlot) = copy(activeSlot = slot, emptyPolls = 0, tagsHidden = false)

    /** Clears only the active gear type (cell back to #1). */
    fun clearActive() = withSession(fresh())

    /** Unhide (manual Read, Auto turned off). */
    fun reveal() = copy(emptyPolls = 0, tagsHidden = false)

    /** Feeds one OCR poll: a valid reading stamps + unhides; [HIDE_AFTER] empty polls in a row hide the tags. */
    fun poll(reading: List<Substat>): ReplaceSlots =
        if (reading.isEmpty()) {
            val n = emptyPolls + 1
            copy(emptyPolls = n, tagsHidden = tagsHidden || n >= HIDE_AFTER)
        } else {
            // A candidate reading moves off the Equipped step, so tagging works even if the equipped card was never read.
            val cur = session.let { if (it.active < 0) it.select(0) else it }
            withSession(cur.offer(reading)).reveal()
        }

    /**
     * Feeds the top-left equipped card. A *different* reading (confirmed on two polls, to ride out OCR
     * noise) means another hero/piece/swap: every temporary 5x2 label is dropped and the tab follows
     * [slot] when it was classified. [HIDE_AFTER] polls in a row with both cards empty ([candidateActive] false) mean the popup closed: labels are dropped.
     */
    fun observeEquipped(reading: List<Substat>, slot: ReplaceSlot?, cls: GearClass? = null, candidateActive: Boolean = false): ReplaceSlots {
        if (reading.isEmpty()) {
            // Popup is still open while the candidate card reads: never wipe or fall back to the Equipped step.
            if (candidateActive) return copy(equippedMissing = 0)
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
                activeSlot = slot ?: activeSlot, gearClass = cls ?: gearClass,
            )
        }
    }

    companion object { const val HIDE_AFTER = 2; const val PAGES = 10 }
}
