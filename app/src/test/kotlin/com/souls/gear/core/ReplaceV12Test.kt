package com.souls.gear.core

import com.souls.gear.data.PresetCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplaceV12Test {
    private fun s(t: StatType, v: Double) = Substat(t, v, true)
    private val a = listOf(s(StatType.ATK, 9.0), s(StatType.CRIT_DMG, 8.0))
    private val b = listOf(s(StatType.CRIT, 7.0), s(StatType.PEN, 3.0))

    // (a) slot from item name
    @Test fun slotFromItemName() {
        assertEquals(ReplaceSlot.HELM, ItemNames.slotOf("Light Helmet of Revenge"))
        assertEquals(ReplaceSlot.WPN, ItemNames.slotOf("Flame Sword"))
        assertEquals(ReplaceSlot.WPN, ItemNames.slotOf("Elder Staff"))
        assertEquals(ReplaceSlot.WPN, ItemNames.slotOf("Hunter Bow"))
        assertEquals(ReplaceSlot.WPN, ItemNames.slotOf("War Axe"))
        assertEquals(ReplaceSlot.ARMOR, ItemNames.slotOf("Heavy Armor"))
        assertEquals(ReplaceSlot.ARMOR, ItemNames.slotOf("Silk Robe"))
        assertEquals(ReplaceSlot.BOOTS, ItemNames.slotOf("Swift Boots"))
        assertEquals(ReplaceSlot.BOOTS, ItemNames.slotOf("Iron Greaves"))
        assertNull(ItemNames.slotOf("Mysterious Relic"))
        assertNull(ItemNames.slotOf("Staff of the Armor Breaker")) // ambiguous -> unchanged tab
        assertEquals("Light Helmet of Revenge", ItemNames.title("+12\nLight Helmet of Revenge\nStr Helmet?"))
    }

    // (b) deck notice
    private fun notice(boss: String) = "The current equipment setup is only applied to $boss and does not affect equipment usage in other content."

    @Test fun presetNameFromNotice() {
        assertEquals("Mimic White", DeckSetup.presetName(notice("Guild Mimic White")))
        assertEquals("Mimic Black", DeckSetup.presetName(notice("Guild Mimic Black")))
        assertEquals("Cave: Infernus Adun", DeckSetup.presetName(notice("Cave of Abyss Infernus Adun")))
        assertEquals("Primal: Adun", DeckSetup.presetName(notice("Primal Golem, Adun")))
        assertEquals("AB: Barkveil", DeckSetup.presetName(notice("Ancient Beast's Lair Barkveil, the Winterborn")))
        assertEquals("AB: Zak", DeckSetup.presetName(notice("Ancient Beast’s Lair Zak")))
        assertEquals("Some New Boss", DeckSetup.presetName(notice("Some New Boss.")))
    }

    @Test fun noticeToleratesLineBreaksAndCase() {
        val t = "The current equipment setup is ONLY APPLIED TO Guild\nMimic Blue\nand does not\naffect equipment"
        assertEquals("Mimic Blue", DeckSetup.presetName(t))
        assertNull(DeckSetup.presetName("Deck Setup Information"))
    }

    // (c) fingerprints
    @Test fun fingerprintNormalizesOrderRoundingAndName() {
        val x = Fingerprint.of(ReplaceSlot.HELM, "Light Helmet of Revenge", 12, listOf(s(StatType.CRIT_DMG, 8.04), s(StatType.ATK, 9.0)))
        val y = Fingerprint.of(ReplaceSlot.HELM, " light  helmet of revenge ", 12, a)
        assertEquals(x, y)
        assertEquals(listOf(StatType.ATK, StatType.CRIT_DMG), x.stats.map { it.type })
    }

    @Test fun missingSlotNameLevelDoNotConflict() {
        val full = Fingerprint.of(ReplaceSlot.HELM, "Light Helmet", 5, a)
        assertTrue(full.matches(Fingerprint.of(null, "", null, a)))
        assertTrue(!full.matches(Fingerprint.of(ReplaceSlot.BOOTS, "", null, a)))
        assertTrue(!full.matches(Fingerprint.of(null, "", null, b)))
    }

    @Test fun identicalPrintsOfSeveralPresetsAllMatch() {
        val fp = Fingerprint.of(ReplaceSlot.WPN, "Sword", null, a)
        var lib = Fingerprints.add(emptyList(), "mimic", fp)
        lib = Fingerprints.add(lib, "ab", fp)
        lib = Fingerprints.add(lib, "other", Fingerprint.of(null, "", null, b))
        assertEquals(listOf("mimic", "ab"), Fingerprints.presetsFor(lib, Fingerprint.of(null, "", null, a)))
        assertEquals(lib, Fingerprints.add(lib, "mimic", fp)) // idempotent
    }

    @Test fun printsSurviveJsonAndDropWithDeletedPreset() {
        val p = PresetPrint("m", Fingerprint.of(ReplaceSlot.ARMOR, "Robe", null, a))
        assertEquals(p, PresetCodec.decodePrint(PresetCodec.encodePrint(p)))
        val acc = AccountProfile("x", "X", presets = listOf(Preset("m", "M")), prints = listOf(p, PresetPrint("gone", p.print)))
        assertEquals(listOf(p), acc.normalized().prints)
    }

    // Pass 1: equipped card
    @Test fun equippedChangeClearsLabelsAndSwitchesTab() {
        var r = ReplaceSlots().observeEquipped(a, ReplaceSlot.HELM)
        assertEquals(ReplaceSlot.HELM, r.activeSlot)
        r = r.poll(b)
        assertTrue(r.hasReadings(ReplaceSlot.HELM))
        r = r.observeEquipped(a, ReplaceSlot.HELM) // same card: keep
        assertTrue(r.hasReadings(ReplaceSlot.HELM))
        r = r.observeEquipped(b, ReplaceSlot.BOOTS) // one noisy poll: keep
        assertTrue(r.hasReadings(ReplaceSlot.HELM)); assertEquals(ReplaceSlot.HELM, r.activeSlot)
        r = r.observeEquipped(b, ReplaceSlot.BOOTS) // confirmed: other hero/swap
        assertTrue(!r.hasReadings(ReplaceSlot.HELM)); assertEquals(ReplaceSlot.BOOTS, r.activeSlot)
        assertEquals(b, r.equipped)
    }

    @Test fun unclassifiedTitleKeepsTab() {
        val r = ReplaceSlots(activeSlot = ReplaceSlot.ARMOR).observeEquipped(a, null)
        assertEquals(ReplaceSlot.ARMOR, r.activeSlot)
    }

    @Test fun popupClosedClearsLabels() {
        var r = ReplaceSlots().observeEquipped(a, ReplaceSlot.WPN).poll(b)
        r = r.observeEquipped(emptyList(), null)
        assertTrue(r.hasReadings(ReplaceSlot.WPN))
        r = r.observeEquipped(emptyList(), null)
        assertTrue(!r.hasReadings(ReplaceSlot.WPN)); assertNull(r.equipped)
    }

    @Test fun equippedRectMirrorsCandidateBox() {
        val e = ReplaceMatcher.equippedRect(NRect(0.51f, 0.48f, 0.90f, 0.56f))
        assertEquals(0.10f, e.left, 1e-5f); assertEquals(0.49f, e.right, 1e-5f)
        assertNotNull(ReplaceMatcher.titleStrip(e))
    }
}
