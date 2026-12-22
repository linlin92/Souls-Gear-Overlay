package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TagFormatterTest {
    private fun s(t: StatType) = Substat(t, 1.0, false)

    @Test fun twoStats() = assertEquals("CRIT·DMG", TagFormatter.compactTag(listOf(s(StatType.CRIT), s(StatType.CRIT_DMG), s(StatType.HP))))
    @Test fun oneStat() = assertEquals("HP", TagFormatter.compactTag(listOf(s(StatType.HP))))
    @Test fun none() = assertEquals("", TagFormatter.compactTag(emptyList()))
    @Test fun distinctOnly() = assertEquals("ATK·SPD", TagFormatter.compactTag(listOf(s(StatType.ATK), s(StatType.ATK), s(StatType.SPD))))
}
