package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Test

class GearLibraryTest {
    private fun g(r: Int, c: Int) = GearItem(Slot(r, c), substats = emptyList(), tag = "T", verifiedAt = 0)
    private val intTop = BoardKey("INT", 0)
    private val agiTop = BoardKey("AGI", 0)
    private val store = BoardStore().put(agiTop, g(0, 0)).put(intTop, g(1, 3)).put(intTop, g(0, 1))
    private val preset = Preset("p", "P", mapOf(intTop to setOf(Slot(1, 3))))
    private val acct = AccountProfile("a", "A", listOf(preset), store)

    @Test fun orderedByFilterThenCell() =
        assertEquals(listOf(intTop to Slot(0, 1), intTop to Slot(1, 3), agiTop to Slot(0, 0)), GearLibrary.entries(acct).map { it.board to it.item.slot })

    @Test fun presetFilterMatchesBoardAndSlot() {
        val e = GearLibrary.entries(acct, presetId = "p")
        assertEquals(listOf(Slot(1, 3)), e.map { it.item.slot })
        assertEquals(listOf("P"), e.single().presetNames)
    }

    @Test fun filterRow() = assertEquals(1, GearLibrary.entries(acct, filter = "AGI").size)
    @Test fun unknownPresetEmpty() = assertEquals(0, GearLibrary.entries(acct, presetId = "zzz").size)
}
