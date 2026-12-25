package com.souls.gear.core

/** Everything that belongs to one SOULS account. Calibration is device-level and lives outside. */
data class AccountProfile(
    val id: String,
    val name: String,
    val presets: List<Preset> = emptyList(),
    val store: BoardStore = BoardStore(),
    val selectedPresetId: String? = null,
    /** Stat fingerprints remembered per preset, for cross-mode matching. */
    val prints: List<PresetPrint> = emptyList(),
) {
    /** Drops a selection / prints that no longer point at one of this account's presets. */
    fun normalized(): AccountProfile {
        val ids = presets.map { it.id }.toSet()
        val sel = selectedPresetId?.takeIf { it in ids }
        val keep = if (prints.all { it.presetId in ids }) prints else prints.filter { it.presetId in ids }
        return if (sel == selectedPresetId && keep === prints) this else copy(selectedPresetId = sel, prints = keep)
    }
}

/** Immutable, Android-free set of accounts (always at least one) plus which one is active. */
data class AccountBook(
    val accounts: List<AccountProfile>,
    val activeId: String,
) {
    init { require(accounts.isNotEmpty() && accounts.any { it.id == activeId }) }

    val active: AccountProfile get() = accounts.first { it.id == activeId }

    fun updateActive(transform: (AccountProfile) -> AccountProfile): AccountBook =
        copy(accounts = accounts.map { if (it.id == activeId) transform(it).normalized() else it })

    fun add(id: String, name: String): AccountBook {
        val n = name.trim().ifEmpty { "Account ${accounts.size + 1}" }
        return copy(accounts = accounts + AccountProfile(id, n), activeId = id)
    }

    fun rename(id: String, name: String): AccountBook {
        val n = name.trim()
        return if (n.isEmpty()) this else copy(accounts = accounts.map { if (it.id == id) it.copy(name = n) else it })
    }

    fun select(id: String): AccountBook =
        if (accounts.any { it.id == id }) copy(activeId = id, accounts = accounts.map { if (it.id == id) it.normalized() else it }) else this

    /** The last account can't be deleted; deleting the active one falls back to the first remaining. */
    fun delete(id: String): AccountBook {
        if (accounts.size == 1 || accounts.none { it.id == id }) return this
        val left = accounts.filterNot { it.id == id }
        return copy(accounts = left, activeId = if (activeId == id) left.first().id else activeId)
    }

    companion object {
        const val DEFAULT_ID = "main"
        fun fresh() = AccountBook(listOf(AccountProfile(DEFAULT_ID, "Main")), DEFAULT_ID)
    }
}
