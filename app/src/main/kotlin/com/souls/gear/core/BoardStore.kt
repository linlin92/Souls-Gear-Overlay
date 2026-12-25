package com.souls.gear.core

/** One mapped screen of gear: a class filter (INT/AGI/...) and a scroll page (0 = Page 1, 1 = Page 2, ...). */
data class BoardKey(val filter: String, val page: Int) {
    val label: String get() = "$filter ${pageLabel(page)}"

    companion object {
        val LEGACY = BoardKey("INT", 0)
        fun pageLabel(page: Int): String = "Page ${page + 1}"
    }
}

/** Immutable, Android-free store of all boards plus which one is active. */
data class BoardStore(
    val boards: Map<BoardKey, Map<Slot, GearItem>> = emptyMap(),
    val filters: List<String> = DEFAULT_FILTERS,
    val activeFilter: String = DEFAULT_FILTERS.first(),
    val activePage: Int = 0,
    val pageCount: Int = MIN_PAGES,
) {
    val activeKey: BoardKey get() = BoardKey(activeFilter, activePage)
    val activeGear: Map<Slot, GearItem> get() = gearOn(activeKey)

    fun gearOn(key: BoardKey): Map<Slot, GearItem> = boards[key] ?: emptyMap()
    val totalMapped: Int get() = boards.values.sumOf { it.size }

    fun put(key: BoardKey, item: GearItem) = copy(boards = boards + (key to (gearOn(key) + (item.slot to item))))

    fun setCustomTag(key: BoardKey, slot: Slot, tag: String?): BoardStore {
        val item = gearOn(key)[slot] ?: return this
        return put(key, item.copy(customTag = tag?.trim()?.takeIf { it.isNotEmpty() }))
    }

    fun clear(key: BoardKey) = copy(boards = boards - key)
    fun clearAll() = copy(boards = emptyMap())

    fun select(filter: String, page: Int): BoardStore =
        if (filter in filters) copy(activeFilter = filter, activePage = page.coerceIn(0, pageCount - 1)) else this

    /** Page 1 <-> Page 2, cycling through extra pages if any were added. */
    fun nextPage() = copy(activePage = (activePage + 1) % pageCount)

    fun addPage() = if (pageCount >= MAX_PAGES) this else copy(pageCount = pageCount + 1, activePage = pageCount)

    /** Pager: forward past the last page adds a new one (up to [MAX_PAGES]), otherwise wraps. */
    fun stepPage(by: Int): BoardStore {
        val n = activePage + by
        return when {
            n >= pageCount && pageCount < MAX_PAGES -> addPage()
            else -> copy(activePage = ((n % pageCount) + pageCount) % pageCount)
        }
    }

    fun addFilter(name: String): BoardStore {
        val n = name.trim().uppercase()
        return if (n.isEmpty() || n in filters) this else copy(filters = filters + n, activeFilter = n, activePage = 0)
    }

    /** Removes a filter and its boards; the last remaining filter can't be deleted. */
    fun deleteFilter(name: String): BoardStore {
        if (name !in filters || filters.size == 1) return this
        val left = filters - name
        return copy(
            boards = boards.filterKeys { it.filter != name },
            filters = left,
            activeFilter = if (activeFilter == name) left.first() else activeFilter,
            activePage = if (activeFilter == name) 0 else activePage,
        )
    }

    companion object {
        val DEFAULT_FILTERS = listOf("INT", "AGI", "STR")
        const val MIN_PAGES = 2
        const val MAX_PAGES = 10

        /** Entries with a null key come from the old flat format and land in [BoardKey.LEGACY]. */
        fun fromEntries(
            entries: List<Pair<BoardKey?, GearItem>>,
            filters: List<String>? = null,
            activeFilter: String? = null,
            activePage: Int = 0,
            pageCount: Int = MIN_PAGES,
        ): BoardStore {
            val boards = entries.groupBy({ it.first ?: BoardKey.LEGACY }, { it.second })
                .mapValues { (_, items) -> items.associateBy { it.slot } }
            val fl = ((filters?.takeIf { it.isNotEmpty() } ?: DEFAULT_FILTERS) + boards.keys.map { it.filter }).distinct()
            val pages = maxOf(MIN_PAGES, pageCount, (boards.keys.maxOfOrNull { it.page } ?: 0) + 1, activePage + 1)
            return BoardStore(
                boards, fl,
                activeFilter = activeFilter?.takeIf { it in fl } ?: fl.first(),
                activePage = activePage.coerceIn(0, pages - 1),
                pageCount = pages,
            )
        }
    }
}
