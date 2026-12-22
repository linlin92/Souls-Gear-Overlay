package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetMatcherTest {
    private fun item(r: Int, c: Int) = GearItem(Slot(r, c), substats = emptyList(), tag = "ATK", verifiedAt = 0)
    private val pool = listOf(item(0, 0), item(0, 1), item(1, 2)).associateBy { it.slot }

    @Test fun countsOnlyMappedSlots() {
        val p = Preset("1", "Blue Mimic", setOf(Slot(0, 0), Slot(1, 2), Slot(3, 3)))
        assertEquals(listOf(Slot(0, 0), Slot(1, 2)), PresetMatcher.matches(p, pool).map { it.slot })
        assertEquals("Preset: Blue Mimic · 2 matches", PresetMatcher.label(p, pool))
    }

    @Test fun singularAndNone() {
        assertEquals("Preset: A · 1 match", PresetMatcher.label(Preset("1", "A", setOf(Slot(0, 1))), pool))
        assertEquals("No preset", PresetMatcher.label(null, pool))
    }

    @Test fun isMatch() {
        val p = Preset("1", "A", setOf(Slot(0, 1), Slot(3, 3)))
        assertTrue(PresetMatcher.isMatch(p, Slot(0, 1), pool))
        assertFalse(PresetMatcher.isMatch(p, Slot(3, 3), pool))
        assertFalse(PresetMatcher.isMatch(p, Slot(0, 0), pool))
        assertFalse(PresetMatcher.isMatch(null, Slot(0, 1), pool))
    }
}
