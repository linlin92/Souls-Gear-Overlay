package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplaceModeTest {
    private fun sub(t: StatType, v: Double) = Substat(t, v, true)
    private val board = BoardKey("INT", 0)
    private val atkCd = listOf(sub(StatType.ATK, 9.0), sub(StatType.CRIT_DMG, 8.0), sub(StatType.PEN, 3.0))
    private val crCd = listOf(sub(StatType.CRIT, 9.0), sub(StatType.CRIT_DMG, 8.0), sub(StatType.MR, 1.0))
    private fun gear(r: Int, c: Int, s: List<Substat>) =
        GearItem(Slot(r, c), substats = s, tag = TagFormatter.compactTag(s), verifiedAt = 0)

    private val store = BoardStore().put(board, gear(0, 0, atkCd)).put(board, gear(0, 1, crCd))
    private val preset = Preset("p", "Blue Mimic", mapOf(board to setOf(Slot(0, 0))), mapOf(board to mapOf(Slot(0, 0) to "Lilith")))

    @Test fun defaultsAreTheRequestedRects() {
        val d = Calibration.DEFAULT
        assertEquals(NRect(0.08f, 0.58f, 0.92f, 0.74f), d.replaceGrid)
        assertEquals(NRect(0.51f, 0.48f, 0.90f, 0.56f), d.replaceOcr)
        // Existing inventory defaults are untouched and a 2-arg Calibration gets replace defaults.
        assertEquals(d.replaceGrid, Calibration(d.grid, d.ocr).replaceGrid)
    }

    @Test fun replaceGridHasTwoRows() {
        val g = Calibration.DEFAULT.replaceGrid
        val last = GridGeometry.cellRect(g, ReplaceMatcher.slotOf(9), rows = 2)
        assertEquals(g.bottom, last.bottom, 1e-5f)
        assertEquals(Slot(1, 4), GridGeometry.cellAt(g, g.right - 0.001f, g.bottom - 0.001f, rows = 2))
        assertEquals(Slot(0, 0), GridGeometry.cellAt(g, g.left + 0.001f, g.top + 0.001f, rows = 2))
    }

    @Test fun matchesPresetPieceBySubstatSetAndReturnsHero() {
        val m = ReplaceMatcher.find(atkCd.reversed(), preset, store)
        assertNotNull(m)
        assertEquals("Lilith", m!!.hero)
        assertNull(ReplaceMatcher.find(crCd, preset, store)) // mapped, but not in this preset
        assertNull(ReplaceMatcher.find(atkCd, null, store))
        assertNull(ReplaceMatcher.find(emptyList(), preset, store))
    }

    @Test fun fallsBackToCompactTag() {
        val other = listOf(sub(StatType.ATK, 9.5), sub(StatType.CRIT_DMG, 8.2), sub(StatType.MR, 0.5))
        assertEquals("ATK-CD", TagFormatter.compactTag(other))
        assertNotNull(ReplaceMatcher.find(other, preset, store))
    }

    @Test fun debouncesIdenticalConsecutiveReadings() {
        val s0 = ReplaceSession()
        val s1 = s0.offer(atkCd)
        assertEquals(atkCd, s1.readings[0])
        assertSame(s1, s1.offer(atkCd)) // identical -> no change
        assertSame(s0, s0.offer(emptyList()))
        val s2 = s1.select(1).offer(crCd)
        assertEquals(setOf(0, 1), s2.readings.keys)
        // Same reading as the previous one doesn't re-stamp the next slot (stale candidate).
        assertTrue(s2.select(2).offer(crCd).readings[2] == null)
    }

    @Test fun slotsWrapAndClearKeepsNothing() {
        assertEquals(9, ReplaceSession().step(-1).active)
        assertEquals(0, ReplaceSession(active = 9).step(1).active)
        assertTrue(ReplaceSession().offer(atkCd).cleared().readings.isEmpty())
        // After Clear the same reading can be stamped again.
        assertEquals(atkCd, ReplaceSession().offer(atkCd).cleared().offer(atkCd).readings[0])
    }

    @Test fun summaryBanner() {
        val s = ReplaceSession().offer(atkCd).select(4).offer(crCd)
        assertEquals("No preset selected, showing substat tags", ReplaceMatcher.summary(null, s, store))
        assertEquals("Blue Mimic Matches: #1 (ATK-CD)", ReplaceMatcher.summary(preset, s, store))
        assertEquals("Blue Mimic: no matches yet", ReplaceMatcher.summary(preset, ReplaceSession(), store))
    }

    @Test fun perSlotIsolationAndClearOnlyActive() {
        var s = ReplaceSlots().withSession(ReplaceSession().offer(atkCd))
        s = s.selectSlot(ReplaceSlot.HELM)
        assertTrue(s.session.readings.isEmpty()) // no bleed from Wpn
        s = s.withSession(s.session.select(3).offer(crCd))
        assertTrue(s.hasReadings(ReplaceSlot.WPN) && s.hasReadings(ReplaceSlot.HELM))
        s = s.clearActive()
        assertTrue(!s.hasReadings(ReplaceSlot.HELM))
        assertEquals(ReplaceSession.EQUIPPED, s.session.active) // no equipped read yet: Equipped step
        assertEquals(atkCd, s.selectSlot(ReplaceSlot.WPN).session.readings[0]) // Wpn untouched
    }

    @Test fun autoHidesAfterTwoEmptyPollsAndUnhides() {
        var s = ReplaceSlots(equipped = crCd).poll(atkCd)
        s = s.poll(emptyList())
        assertTrue(!s.tagsHidden)
        s = s.poll(emptyList())
        assertTrue(s.tagsHidden)
        assertEquals(atkCd, s.session.readings[0]) // readings kept
        assertTrue(!s.poll(crCd).tagsHidden) // valid reading unhides
        assertTrue(!s.selectSlot(ReplaceSlot.BOOTS).tagsHidden) // tab switch unhides
        assertTrue(!s.reveal().tagsHidden) // Read / Auto off
        // A non-empty poll resets the empty streak.
        assertTrue(!ReplaceSlots().poll(emptyList()).poll(atkCd).poll(emptyList()).tagsHidden)
    }

    @Test fun noPresetShowsNeutralTags() {
        val s = ReplaceSession().offer(atkCd)
        assertNull(ReplaceMatcher.find(atkCd, null, store))
        assertEquals("No preset selected, showing substat tags", ReplaceMatcher.summary(null, s, store))
    }

    @Test fun heroLabelLifecycle() {
        val p = Preset("p", "A", mapOf(board to setOf(Slot(0, 0))))
        assertEquals("", p.heroLabel(board, Slot(0, 0)))
        val h = p.withHero(board, Slot(0, 0), " Lulu ")
        assertEquals("Lulu", h.heroLabel(board, Slot(0, 0)))
        assertEquals("", h.withHero(board, Slot(0, 0), " ").heroLabel(board, Slot(0, 0)))
        assertTrue(h.toggled(board, Slot(0, 0)).heroes.isEmpty()) // removing the piece drops its label
    }
}
