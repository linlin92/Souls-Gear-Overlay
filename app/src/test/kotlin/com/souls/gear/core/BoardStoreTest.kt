package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardStoreTest {
    private fun item(tag: String, r: Int = 0, c: Int = 0) =
        GearItem(Slot(r, c), substats = emptyList(), tag = tag, verifiedAt = 0)

    private val intTop = BoardKey("INT", 0)
    private val intBot = BoardKey("INT", 1)
    private val agiTop = BoardKey("AGI", 0)

    @Test fun boardsStayIsolated() {
        val s = BoardStore().put(intTop, item("A")).put(intBot, item("B")).put(agiTop, item("C"))
        assertEquals("A", s.gearOn(intTop)[Slot(0, 0)]?.tag)
        assertEquals("B", s.gearOn(intBot)[Slot(0, 0)]?.tag)
        assertEquals("C", s.gearOn(agiTop)[Slot(0, 0)]?.tag)
        // Overwriting INT/Top leaves the others alone.
        val s2 = s.put(intTop, item("A2"))
        assertEquals("B", s2.gearOn(intBot)[Slot(0, 0)]?.tag)
        assertEquals("C", s2.gearOn(agiTop)[Slot(0, 0)]?.tag)
        assertEquals(3, s2.totalMapped)
    }

    @Test fun clearOneBoardKeepsOthers() {
        val s = BoardStore().put(intTop, item("A")).put(agiTop, item("C")).clear(intTop)
        assertTrue(s.gearOn(intTop).isEmpty())
        assertEquals("C", s.gearOn(agiTop)[Slot(0, 0)]?.tag)
    }

    @Test fun customTagIsPerBoard() {
        val s = BoardStore().put(intTop, item("A")).put(agiTop, item("A")).setCustomTag(intTop, Slot(0, 0), " Blue ")
        assertEquals("Blue", s.gearOn(intTop)[Slot(0, 0)]?.label)
        assertEquals("A", s.gearOn(agiTop)[Slot(0, 0)]?.label)
        assertNull(s.setCustomTag(intTop, Slot(0, 0), "").gearOn(intTop)[Slot(0, 0)]?.customTag)
    }

    @Test fun activeBoardAndPaging() {
        var s = BoardStore().put(intTop, item("A")).put(intBot, item("B"))
        assertEquals("A", s.activeGear[Slot(0, 0)]?.tag)
        s = s.nextPage()
        assertEquals("B", s.activeGear[Slot(0, 0)]?.tag)
        s = s.nextPage() // past the last page adds one
        assertEquals(2, s.activePage)
        assertEquals(3, s.pageCount)
        assertEquals(1, s.prevPage().activePage)
        assertEquals(0, s.prevPage().prevPage().prevPage().activePage)
        s = s.select("AGI", 0)
        assertTrue(s.activeGear.isEmpty())
    }

    @Test fun filtersAddAndDelete() {
        var s = BoardStore().addFilter(" def ")
        assertEquals(listOf("INT", "AGI", "STR", "DEF"), s.filters)
        assertEquals("DEF", s.activeFilter)
        s = s.put(s.activeKey, item("D")).deleteFilter("DEF")
        assertEquals("INT", s.activeFilter)
        assertEquals(0, s.totalMapped)
        assertEquals(s, s.addFilter("INT"))
    }

    @Test fun legacyFlatEntriesMigrateToIntTop() {
        val s = BoardStore.fromEntries(listOf(null to item("A", 0, 0), null to item("B", 1, 1)))
        assertEquals(setOf(intTop), s.boards.keys)
        assertEquals(2, s.gearOn(intTop).size)
        assertEquals(intTop, s.activeKey)
        assertEquals(BoardStore.DEFAULT_FILTERS, s.filters)
    }

    @Test fun savedBoardsRestoreWithCustomFilterAndPages() {
        val custom = BoardKey("DEF", 2)
        val s = BoardStore.fromEntries(listOf(custom to item("A")), filters = listOf("INT"), activeFilter = "DEF", activePage = 2)
        assertEquals(listOf("INT", "DEF"), s.filters)
        assertEquals(custom, s.activeKey)
        assertEquals(3, s.pageCount)
    }

    @Test fun presetsAreScopedPerBoard() {
        val p = Preset("1", "P").toggled(intTop, Slot(0, 0))
        assertEquals(setOf(Slot(0, 0)), p.slotsOn(intTop))
        assertTrue(p.slotsOn(agiTop).isEmpty())
        assertTrue(p.toggled(intTop, Slot(0, 0)).slotsOn(intTop).isEmpty())
        assertTrue(p.cleared().slotsOn(intTop).isEmpty())
    }

    @Test fun pageLabelsAreUnified() {
        assertEquals("Page 1", BoardKey.pageLabel(0))
        assertEquals("Page 2", BoardKey.pageLabel(1))
        assertEquals("Page 10", BoardKey.pageLabel(9))
        assertEquals("INT Page 1", BoardKey("INT", 0).label)
    }

    @Test fun pagerCapsAtTenPages() {
        var s = BoardStore()
        repeat(20) { s = s.nextPage() }
        assertEquals(BoardStore.MAX_PAGES, s.pageCount)
        assertEquals(9, s.activePage)
        assertEquals(BoardStore.MAX_PAGES, s.addPage().pageCount)
    }

    @Test fun oldTopBotPagesLoadUnchanged() {
        val s = BoardStore.fromEntries(listOf(BoardKey("INT", 0) to item("A"), BoardKey("INT", 1) to item("B")))
        assertEquals("A", s.gearOn(BoardKey("INT", 0))[Slot(0, 0)]?.tag)
        assertEquals("B", s.gearOn(BoardKey("INT", 1))[Slot(0, 0)]?.tag)
        assertEquals("Page 1", BoardKey.pageLabel(0))
        assertEquals("Page 2", BoardKey.pageLabel(1))
        assertEquals(2, s.totalMapped)
    }
}
