package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetMatcherTest {
    private fun item(r: Int, c: Int) = GearItem(Slot(r, c), substats = emptyList(), tag = "ATK", verifiedAt = 0)
    private val b = BoardKey.LEGACY
    private val pool = listOf(item(0, 0), item(0, 1), item(1, 2)).associateBy { it.slot }

    @Test fun countsOnlyMappedSlots() {
        val p = Preset("1", "Blue Mimic", mapOf(b to setOf(Slot(0, 0), Slot(1, 2), Slot(3, 3))))
        assertEquals(listOf(Slot(0, 0), Slot(1, 2)), PresetMatcher.matches(p, b, pool).map { it.slot })
        assertEquals("Preset: Blue Mimic · 2 matches", PresetMatcher.label(p, b, pool))
    }

    @Test fun singularAndNone() {
        assertEquals("Preset: A · 1 match", PresetMatcher.label(Preset("1", "A", mapOf(b to setOf(Slot(0, 1)))), b, pool))
        assertEquals("No preset", PresetMatcher.label(null, b, pool))
    }

    @Test fun isMatch() {
        val p = Preset("1", "A", mapOf(b to setOf(Slot(0, 1), Slot(3, 3))))
        assertTrue(PresetMatcher.isMatch(p, b, Slot(0, 1), pool))
        assertFalse(PresetMatcher.isMatch(p, b, Slot(3, 3), pool))
        assertFalse(PresetMatcher.isMatch(p, b, Slot(0, 0), pool))
        assertFalse(PresetMatcher.isMatch(null, b, Slot(0, 1), pool))
    }

    @Test fun matchesOnlyOnTheGivenBoard() {
        val agi = BoardKey("AGI", 0)
        val p = Preset("1", "A", mapOf(b to setOf(Slot(0, 0)), agi to setOf(Slot(0, 1))))
        assertEquals(listOf(Slot(0, 0)), PresetMatcher.matches(p, b, pool).map { it.slot }.filter { it == Slot(0, 0) })
        // AGI board only has (0,0) mapped, but the AGI preset selects (0,1): no match there.
        val agiPool = mapOf(Slot(0, 0) to item(0, 0))
        assertEquals(emptyList<GearItem>(), PresetMatcher.matches(p, agi, agiPool))
        assertFalse(PresetMatcher.isMatch(p, agi, Slot(0, 0), agiPool))
    }
}
