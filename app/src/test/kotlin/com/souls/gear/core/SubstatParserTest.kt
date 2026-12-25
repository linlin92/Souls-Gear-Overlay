package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubstatParserTest {
    @Test fun parsesPercentAndFlat() {
        val r = SubstatParser.parse("ATK +12.5%\nHP 300\nDEF: 45")
        assertEquals(
            listOf(Substat(StatType.ATK, 12.5, true), Substat(StatType.HP, 300.0, false), Substat(StatType.DEF, 45.0, false)),
            r,
        )
    }

    @Test fun parsesCritAliases() {
        val r = SubstatParser.parse("Crit Rate +8%\nCrit Damage 24%")
        assertEquals(listOf(StatType.CRIT, StatType.CRIT_DMG), r.map { it.type })
    }

    @Test fun handlesCommaDecimal() {
        assertEquals(12.5, SubstatParser.parse("SPD 12,5%").single().value, 0.0)
    }

    @Test fun joinsNameAndValueOnSeparateLines() {
        val r = SubstatParser.parse("Crit DMG\n24%")
        assertEquals(Substat(StatType.CRIT_DMG, 24.0, true), r.single())
    }

    @Test fun ignoresUnknownAndDuplicates() {
        val r = SubstatParser.parse("Banana 5\nATK 10\nATK 20\nrandom text")
        assertEquals(listOf(Substat(StatType.ATK, 10.0, false)), r)
    }

    @Test fun parsesRealSoulsLines() {
        val cases = listOf(
            "HP x 3.7%" to Substat(StatType.HP, 3.7, true),
            "Attack \u00D7 9.2%" to Substat(StatType.ATK, 9.2, true),
            "Defense x 37.8%" to Substat(StatType.DEF, 37.8, true),
            "Physical Resistance 8.5%" to Substat(StatType.PR, 8.5, true),
            "Magic Resistance 25.4%" to Substat(StatType.MR, 25.4, true),
            "CC Resistance 3.8%" to Substat(StatType.CCR, 3.8, true),
            "Dodge Rate 6.4%" to Substat(StatType.DODGE, 6.4, true),
            "Crit Rate 9.8%" to Substat(StatType.CRIT, 9.8, true),
            "Dodge Rate 5.6%" to Substat(StatType.DODGE, 5.6, true),
            "Crit Rate 8.1%" to Substat(StatType.CRIT, 8.1, true),
            "Accuracy 9.4%" to Substat(StatType.ACC, 9.4, true),
            "Penetration 18.1%" to Substat(StatType.PEN, 18.1, true),
            "Speed 27" to Substat(StatType.SPD, 27.0, false),
        )
        cases.forEach { (line, expected) -> assertEquals(line, listOf(expected), SubstatParser.parse(line)) }
    }

    @Test fun ignoresEquipmentStatAboveRefinementOptions() {
        val r = SubstatParser.parse("Equipment Stat\nATK 500\nHP 900\nRefinement Options\nCrit Rate 8.1%\nSpeed 27")
        assertEquals(listOf(StatType.CRIT, StatType.SPD), r.map { it.type })
    }

    @Test fun emptyInput() {
        assertEquals(emptyList<Substat>(), SubstatParser.parse(""))
    }

    @Test fun refine() {
        assertEquals(200, SubstatParser.parseRefine("Staff\n+200\nATK 5"))
        assertNull(SubstatParser.parseRefine("ATK +5%"))
    }

    @Test fun equipType() {
        assertEquals(EquipType.WEAPON, SubstatParser.parseEquipType("Agility Weapon"))
        assertEquals(EquipType.HAT, SubstatParser.parseEquipType("Strength Helmet"))
        assertEquals(EquipType.HAT, SubstatParser.parseEquipType("Strength Hat"))
        assertEquals(EquipType.ROBE, SubstatParser.parseEquipType("Strength Armor"))
        assertEquals(EquipType.ROBE, SubstatParser.parseEquipType("Intelligence Robe"))
        assertEquals(EquipType.BOOTS, SubstatParser.parseEquipType("Intelligence Boots"))
        assertNull(SubstatParser.parseEquipType("Mythic +200"))
    }
}
