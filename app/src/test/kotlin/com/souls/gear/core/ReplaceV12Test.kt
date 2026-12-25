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
        assertEquals("Light Helmet of Revenge", ItemNames.title("+12\nLight Helmet of Revenge"))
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
        assertNotNull(ReplaceMatcher.titleStrip(e, NRect(0.08f, 0.58f, 0.92f, 0.74f)))
    }

    // v1.2.1: Equipped-first scan order
    @Test fun scanStartsAtEquippedThenSlotOne() {
        var r = ReplaceSlots()
        assertEquals("Equipped", r.stepLabel)
        assertEquals(b, r.poll(b).session.readings[0]) // candidate reading moves on to Slot #1 and stamps
        r = r.observeEquipped(a, ReplaceSlot.HELM) // equipped read = Equipped step done
        assertEquals("Slot #1", r.stepLabel)
        r = r.poll(b)
        assertEquals(b, r.session.readings[0])
        assertEquals("Slot #2", r.withSession(r.session.step(1)).stepLabel)
        assertEquals("Equipped", r.observeEquipped(emptyList(), null).observeEquipped(emptyList(), null).stepLabel) // popup closed
        assertEquals(0, ReplaceSession(active = ReplaceSession.EQUIPPED).step(1).active)
    }

    @Test fun replacePagesAreIndependentTenSlotPages() {
        var r = ReplaceSlots(equipped = a).poll(b)
        assertEquals("Slot #1", r.session.let { "Slot #${it.active + 1}" })
        r = r.stepPage(1)
        assertEquals(1, r.page)
        assertTrue(r.session.readings.isEmpty())
        assertEquals("Slot #11", r.stepLabel)
        r = r.poll(a).stepPage(-1)
        assertEquals(b, r.session.readings[0]); assertEquals(1, r.session.readings.size)
        assertEquals(9, r.stepPage(-1).page) // wraps within PAGES
        assertTrue(r.hasReadings(ReplaceSlot.WPN))
        assertEquals("#11 (ATK-CD)", ReplaceMatcher.summary(Preset("p", "P", mapOf(BoardKey("INT", 0) to setOf(Slot(0, 0)))), ReplaceSession(readings = mapOf(0 to a)), BoardStore().put(BoardKey("INT", 0), GearItem(Slot(0, 0), substats = a, tag = "x", verifiedAt = 0)), 10).substringAfter("Matches: "))
    }

    // v1.2.1: Page 1/2/3 pager (inventory)
    @Test fun pagerGrowsToMaxAndLegacyTopBotBecomePage1And2() {
        assertEquals("Page 1", BoardKey.pageLabel(0)); assertEquals("Page 2", BoardKey.pageLabel(1))
        val legacy = BoardStore.fromEntries(listOf(BoardKey("INT", 0) to GearItem(Slot(0, 0), substats = emptyList(), tag = "T", verifiedAt = 0), BoardKey("INT", 1) to GearItem(Slot(0, 0), substats = emptyList(), tag = "B", verifiedAt = 0)))
        assertEquals("T", legacy.gearOn(BoardKey("INT", 0))[Slot(0, 0)]?.tag)
        assertEquals("INT Page 2", BoardKey("INT", 1).label)
        var s = BoardStore().select("INT", 1)
        s = s.stepPage(1)
        assertEquals(2, s.activePage); assertEquals(3, s.pageCount) // grows past the last page
        repeat(20) { s = s.stepPage(1) }
        assertEquals(BoardStore.MAX_PAGES, s.pageCount)
        assertEquals(BoardStore.MAX_PAGES - 1, s.stepPage(-1).copy(activePage = 0).stepPage(-1).activePage)
        assertEquals(BoardStore.MAX_PAGES, s.addPage().pageCount)
    }

    // v1.2.1: orange-only substat pixels
    @Test fun orangeFilterKeepsSubstatsAndDropsWhitePrimaryStats() {
        assertTrue(OrangeFilter.isOrange(225, 200, 160))
        assertTrue(!OrangeFilter.isOrange(205, 193, 177))
        assertTrue(!OrangeFilter.isOrange(40, 30, 20))
        val m = OrangeFilter.mask(intArrayOf(0xFFE1C8A0.toInt(), 0xFFCDC1B1.toInt()))
        assertEquals(0xFF000000.toInt(), m[0]); assertEquals(0xFFFFFFFF.toInt(), m[1])
    }

    // v1.2.2
    @Test fun allTwelveMythicNamesDetectClassAndSlot() {
        val names = listOf(
            "Staff of Infinity" to (GearClass.INT to ReplaceSlot.WPN), "Magic Hat of Infinity" to (GearClass.INT to ReplaceSlot.HELM),
            "Robe of Infinity" to (GearClass.INT to ReplaceSlot.ARMOR), "Boots of Infinity" to (GearClass.INT to ReplaceSlot.BOOTS),
            "Sword of Revenge" to (GearClass.AGI to ReplaceSlot.WPN), "Light Helmet of Revenge" to (GearClass.AGI to ReplaceSlot.HELM),
            "Light Armor of Revenge" to (GearClass.AGI to ReplaceSlot.ARMOR), "Light Boots of Revenge" to (GearClass.AGI to ReplaceSlot.BOOTS),
            "Axe of Immortality" to (GearClass.STR to ReplaceSlot.WPN), "Helmet of Immortality" to (GearClass.STR to ReplaceSlot.HELM),
            "Armor of Immortality" to (GearClass.STR to ReplaceSlot.ARMOR), "Metal Plate Boots of Immortality" to (GearClass.STR to ReplaceSlot.BOOTS),
        )
        for ((n, want) in names) {
            assertEquals(n, want, ItemNames.classOf(n) to ItemNames.slotOf(n))
            assertEquals(n.uppercase(), want, ItemNames.classOf(n.uppercase()) to ItemNames.slotOf(n.uppercase()))
        }
        assertEquals(GearClass.AGI, ItemNames.classOf("Light Helmet of Revenqe")) // one-letter OCR typo
        assertEquals(GearClass.STR, ItemNames.classOf("Heavy Armor"))
        assertNull(ItemNames.classOf("Mysterious Relic"))
        assertNull(ItemNames.classOf("Plain Helmet")) // unknown tier: class left unchanged
    }

    @Test fun replaceBucketsAreSeparatedByClass() {
        var r = ReplaceSlots().observeEquipped(a, ReplaceSlot.HELM, GearClass.INT)
        r = r.poll(b)
        assertTrue(r.hasReadings(ReplaceSlot.HELM))
        r = r.selectClass(GearClass.AGI)
        assertTrue(!r.hasReadings(ReplaceSlot.HELM)) // same slot, other class: empty bucket
        r = r.poll(a)
        r = r.selectClass(GearClass.INT)
        assertEquals(b, r.session.readings[0]) // INT untouched
        assertEquals(GearClass.STR, ReplaceSlots().observeEquipped(a, null, GearClass.STR).gearClass)
        assertEquals(GearClass.INT, ReplaceSlots(gearClass = GearClass.INT).observeEquipped(a, null, null).gearClass)
    }

    @Test fun steppingBackFromSlotOneGoesToEquipped() {
        var r = ReplaceSlots().observeEquipped(a, ReplaceSlot.HELM, GearClass.INT)
        assertEquals("Slot #1", r.stepLabel)
        r = r.stepSlot(-1)
        assertEquals("Equipped", r.stepLabel)
        assertEquals("Slot #1", r.stepSlot(1).stepLabel)
        assertEquals("Slot #20", r.stepPage(1).stepSlot(-1).stepLabel) // page 2 wraps within the page, no Equipped
    }

    @Test fun dimOrangeSurvivesButWhiteGrayAndFramesDoNot() {
        assertTrue(OrangeFilter.isOrange(138, 119, 95))
        assertTrue(!OrangeFilter.isOrange(210, 210, 210))
        assertTrue(!OrangeFilter.isOrange(205, 193, 177)) // white primary stat
        assertTrue(!OrangeFilter.isOrange(30, 25, 20))    // dark card background
        assertTrue(OrangeFilter.isOrange(173, 133, 73))   // saturated gold is no longer capped out
    }

    // v1.2.3
    @Test fun measuredStaffOfInfinityColours() {
        assertTrue(OrangeFilter.isOrange(242, 212, 157))  // bright orange
        assertTrue(OrangeFilter.isOrange(195, 171, 130))
        assertTrue(OrangeFilter.isOrange(162, 140, 105))  // dim orange
        assertTrue(OrangeFilter.isOrange(138, 119, 95))
        assertTrue(!OrangeFilter.isOrange(213, 200, 181)) // white primary stat
        assertTrue(!OrangeFilter.isOrange(41, 29, 22))    // dark brown background
    }

    @Test fun isolatedSpecksAreDroppedButStrokesKept() {
        val o = 0xFFF2D49D.toInt(); val n = 0xFF291D16.toInt()
        // 3x3: centre speck alone; then a 2-pixel stroke on a second row set
        val speck = OrangeFilter.mask(intArrayOf(n, n, n, n, o, n, n, n, n), 3)
        assertEquals(0xFFFFFFFF.toInt(), speck[4])
        val stroke = OrangeFilter.mask(intArrayOf(n, n, n, n, o, o, n, n, n), 3)
        assertEquals(0xFF000000.toInt(), stroke[4]); assertEquals(0xFF000000.toInt(), stroke[5])
    }

    @Test fun emptyEquippedDoesNotWipeWhileCandidateActiveOrTileTapped() {
        var r = ReplaceSlots() // equipped never read
        r = r.poll(b) // candidate moves off Equipped and stamps Slot #1
        assertEquals(b, r.session.readings[0])
        repeat(5) { r = r.observeEquipped(emptyList(), null, candidateActive = true) }
        assertEquals(b, r.session.readings[0]); assertEquals("Slot #1", r.stepLabel)
        // tile tap on the Equipped step, candidate still reading
        var t = ReplaceSlots()
        t = t.withSession(t.session.select(3))
        repeat(5) { t = t.observeEquipped(emptyList(), null, candidateActive = true) }
        assertEquals("Slot #4", t.stepLabel)
        // both empty: popup closed
        var c = r
        repeat(2) { c = c.observeEquipped(emptyList(), null) }
        assertTrue(c.session.readings.isEmpty())
    }

    @Test fun equippedOcrBoxDefaultsAndPersists() {
        assertEquals(NRect(0.08f, 0.395f, 0.46f, 0.555f), Calibration.DEFAULT.replaceEquippedOcr)
        val c = Calibration.DEFAULT.copy(replaceEquippedOcr = NRect(0.1f, 0.4f, 0.4f, 0.5f))
        val o = org.json.JSONObject().also { PresetCodec.encodeCalibration(c, it) }
        assertEquals(c, PresetCodec.decodeCalibration(org.json.JSONObject(o.toString())))
        assertEquals(Calibration.DEFAULT.replaceEquippedOcr, PresetCodec.decodeCalibration(org.json.JSONObject("{}")).replaceEquippedOcr)
    }

    // v1.2.3: joined titles and device-independent geometry
    @Test fun twoLineTitlesAreJoined() {
        val t = ItemNames.title("Metal Plate Boots of\nImmortality")
        assertEquals("Metal Plate Boots of Immortality", t)
        assertEquals(GearClass.STR to ReplaceSlot.BOOTS, ItemNames.classOf(t) to ItemNames.slotOf(t))
        val t2 = ItemNames.title("Magic Hat\nof Infinity")
        assertEquals(GearClass.INT to ReplaceSlot.HELM, ItemNames.classOf(t2) to ItemNames.slotOf(t2))
        val t3 = ItemNames.title("Light Armor of\nRevenge")
        assertEquals(GearClass.AGI to ReplaceSlot.ARMOR, ItemNames.classOf(t3) to ItemNames.slotOf(t3))
        assertEquals("", ItemNames.title("+12\n9.1%"))
    }

    @Test fun relativeGeometryScalesAcrossAspectRatios() {
        val grid = NRect(0.08f, 0.58f, 0.92f, 0.74f)
        val eq = NRect(0.08f, 0.395f, 0.46f, 0.555f)
        for ((w, h) in listOf(1080 to 1920, 1080 to 2340, 1440 to 3120)) {
            val strip = ReplaceMatcher.titleStrip(eq, grid)
            assertEquals(eq.top, strip.bottom, 1e-6f)
            assertEquals(grid.height * 0.65f, strip.height, 1e-5f)
            val icon = ReplaceMatcher.equippedIcon(eq, grid, w.toFloat() / h)
            assertEquals((eq.left + eq.right) / 2f, (icon.left + icon.right) / 2f, 1e-5f)
            assertTrue(icon.bottom <= eq.top)
            assertEquals(1f, icon.width * w / (icon.height * h), 1e-4f) // square in pixels
        }
    }

    @Test fun classAndSlotDetectFromCandidateTitleAlone() {
        val name = ItemNames.title("Sword of Revenge")
        val r = ReplaceSlots().observeEquipped(emptyList(), ItemNames.slotOf(name), ItemNames.classOf(name), candidateActive = true)
        // Equipped unread: detection still reported by the caller from the candidate title; state isn't wiped.
        assertEquals(GearClass.AGI, ItemNames.classOf(name)); assertEquals(ReplaceSlot.WPN, ItemNames.slotOf(name))
        assertEquals(0, r.sessions.size)
    }

    @Test fun orangeLinesKeptWhiteRejected() {
        assertTrue(OrangeFilter.isOrange(242, 212, 157)); assertTrue(OrangeFilter.isOrange(151, 130, 100))
        assertTrue(OrangeFilter.isOrange(161, 139, 105)); assertTrue(!OrangeFilter.isOrange(213, 200, 181))
    }
}
