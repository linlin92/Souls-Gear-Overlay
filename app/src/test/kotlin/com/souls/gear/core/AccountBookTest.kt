package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountBookTest {
    private fun item(tag: String) = GearItem(Slot(0, 0), substats = emptyList(), tag = tag, verifiedAt = 0)
    private val top = BoardKey("INT", 0)

    private fun twoAccounts(): AccountBook {
        val a = AccountBook.fresh()
            .updateActive { it.copy(store = it.store.put(top, item("A")), presets = listOf(Preset("pa", "PA").toggled(top, Slot(0, 0))), selectedPresetId = "pa") }
        return a.add("b", "Account B")
    }

    @Test fun freshHasOneMainAccount() {
        val b = AccountBook.fresh()
        assertEquals(listOf("Main"), b.accounts.map { it.name })
        assertEquals(AccountBook.DEFAULT_ID, b.activeId)
    }

    @Test fun accountsKeepSeparatePresetsAndBoards() {
        val b = twoAccounts() // B is active and empty
        assertTrue(b.active.presets.isEmpty())
        assertTrue(b.active.store.gearOn(top).isEmpty())
        val b2 = b.updateActive { it.copy(store = it.store.put(top, item("B"))) }.select(AccountBook.DEFAULT_ID)
        assertEquals("A", b2.active.store.gearOn(top)[Slot(0, 0)]?.tag)
        assertEquals(1, b2.active.presets.size)
        assertEquals("B", b2.accounts.first { it.id == "b" }.store.gearOn(top)[Slot(0, 0)]?.tag)
        assertTrue(b2.accounts.first { it.id == "b" }.presets.isEmpty())
    }

    @Test fun switchingClearsStaleSelectedPreset() {
        val b = twoAccounts().updateActive { it.copy(selectedPresetId = "pa") } // "pa" is not in B
        assertNull(b.active.selectedPresetId)
        val stale = AccountBook(listOf(AccountProfile("x", "X", selectedPresetId = "gone"), AccountProfile("y", "Y")), "y")
        assertNull(stale.select("x").active.selectedPresetId)
    }

    @Test fun deleteActiveFallsBackAndLastIsKept() {
        val b = twoAccounts().delete("b")
        assertEquals(AccountBook.DEFAULT_ID, b.activeId)
        assertEquals(1, b.accounts.size)
        assertEquals(b, b.delete(AccountBook.DEFAULT_ID))
    }

    @Test fun deleteInactiveKeepsActive() {
        val b = twoAccounts().delete(AccountBook.DEFAULT_ID)
        assertEquals("b", b.activeId)
    }

    @Test fun renameAndBlankNames() {
        val b = twoAccounts().rename("b", "  Alt ")
        assertEquals("Alt", b.active.name)
        assertEquals("Alt", b.rename("b", "  ").active.name)
        assertEquals("Account 3", twoAccounts().add("c", " ").active.name)
    }

    @Test fun legacyFlatDataMigratesIntoMain() {
        // Old files had flat gear (null board key) and no accounts: they decode into one "Main" account.
        val store = BoardStore.fromEntries(listOf(null to item("L")), activeFilter = "AGI")
        val main = AccountProfile(AccountBook.DEFAULT_ID, "Main", store = store)
        val b = AccountBook(listOf(main), main.id)
        assertEquals("L", b.active.store.gearOn(BoardKey.LEGACY)[Slot(0, 0)]?.tag)
        assertEquals("AGI", b.active.store.activeFilter)
        assertEquals("Main", b.active.name)
    }
}
