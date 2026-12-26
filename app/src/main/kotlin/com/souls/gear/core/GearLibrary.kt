package com.souls.gear.core

/** One mapped piece with its board and the presets (of the same account) that include it. */
data class LibraryEntry(val board: BoardKey, val item: GearItem, val presetNames: List<String>)

object GearLibrary {
    /**
     * Active-account gear, optionally limited to one preset and/or one filter, grouped order:
     * filter (account order), page, then cell.
     */
    fun entries(account: AccountProfile, presetId: String? = null, filter: String? = null): List<LibraryEntry> {
        val preset = presetId?.let { id -> account.presets.firstOrNull { it.id == id } }
        if (presetId != null && preset == null) return emptyList()
        val store = account.store
        return store.boards.entries
            .filter { filter == null || it.key.filter == filter }
            .sortedWith(compareBy({ store.filters.indexOf(it.key.filter) }, { it.key.page }))
            .flatMap { (board, items) ->
                items.values
                    .filter { preset == null || it.slot in preset.slotsOn(board) }
                    .sortedBy { it.slot.row * Slot.COLS + it.slot.col }
                    .map { g -> LibraryEntry(board, g, account.presets.filter { g.slot in it.slotsOn(board) }.map { it.name }) }
            }
    }
}
