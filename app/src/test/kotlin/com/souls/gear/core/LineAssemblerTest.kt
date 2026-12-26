package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LineAssemblerTest {
    @Test fun mergesSameRowSortedByLeft() {
        val text = LineAssembler.assemble(
            listOf(
                OcrLine("12.5%", 300, 105, 125),
                OcrLine("CRIT", 10, 100, 120),
                OcrLine("HP 300", 10, 150, 170),
            ),
        )
        assertEquals("CRIT 12.5%\nHP 300", text)
    }

    @Test fun parserReadsAssembledText() {
        val text = LineAssembler.assemble(listOf(OcrLine("ATK", 0, 0, 20), OcrLine("+5%", 200, 2, 22)))
        assertEquals(StatType.ATK, SubstatParser.parse(text).single().type)
    }
}
