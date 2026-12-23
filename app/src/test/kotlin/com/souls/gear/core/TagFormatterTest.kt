package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Test

class TagFormatterTest {
    private fun s(t: StatType, v: Double = 1.0) = Substat(t, v, true)

    @Test fun topTwoByValue() = assertEquals(
        "CD-ATK",
        TagFormatter.compactTag(listOf(s(StatType.ATK, 5.0), s(StatType.CRIT, 2.0), s(StatType.CRIT_DMG, 8.3))),
    )
    @Test fun exampleDodgePen() = assertEquals(
        "DO-PEN",
        TagFormatter.compactTag(listOf(s(StatType.DODGE, 8.7), s(StatType.PEN, 1.4), s(StatType.MR, 0.1))),
    )
    @Test fun tiePriority() = assertEquals(
        "ATK-CD",
        TagFormatter.compactTag(listOf(s(StatType.PEN, 5.0), s(StatType.CRIT_DMG, 5.0), s(StatType.ATK, 5.0))),
    )
    @Test fun tieRestInEnumOrder() = assertEquals(
        "CR-DO",
        TagFormatter.compactTag(listOf(s(StatType.DODGE, 4.0), s(StatType.CRIT, 4.0))),
    )
    @Test fun oneStat() = assertEquals("HP", TagFormatter.compactTag(listOf(s(StatType.HP))))
    @Test fun none() = assertEquals("", TagFormatter.compactTag(emptyList()))
    @Test fun critResistanceParses() {
        assertEquals(listOf(Substat(StatType.CRES, 4.2, true)), SubstatParser.parse("Crit Resistance 4.2%"))
        assertEquals("CRes", StatType.CRES.code)
        assertEquals(StatType.CRIT, StatType.fromName("Crit Rate"))
        assertEquals(StatType.CRIT_DMG, StatType.fromName("Crit Damage"))
    }
}
