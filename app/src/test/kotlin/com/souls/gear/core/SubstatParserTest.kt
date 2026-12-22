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

    @Test fun emptyInput() {
        assertEquals(emptyList<Substat>(), SubstatParser.parse(""))
    }

    @Test fun refine() {
        assertEquals(200, SubstatParser.parseRefine("Staff\n+200\nATK 5"))
        assertNull(SubstatParser.parseRefine("ATK +5%"))
    }
}
