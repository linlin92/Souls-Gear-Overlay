package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DriftDetectorTest {
    private val expected = listOf(
        Substat(StatType.ATK, 12.5, true),
        Substat(StatType.CRIT, 8.0, true),
        Substat(StatType.HP, 300.0, false),
    )

    @Test fun match() = assertEquals(DriftResult.Match, DriftDetector.check(expected, expected.reversed()))

    @Test fun partialOcrStillMatches() =
        assertEquals(DriftResult.Match, DriftDetector.check(expected, expected.take(2)))

    @Test fun shifted() {
        val seen = listOf(Substat(StatType.SPD, 5.0, true), Substat(StatType.PR, 3.0, true))
        val r = DriftDetector.check(expected, seen)
        assertTrue(r is DriftResult.Shifted)
        r as DriftResult.Shifted
        assertEquals("Attack 12.5%, Crit Rate 8%, HP 300", r.expected)
        assertEquals("Speed 5%, Physical Resistance 3%", r.seen)
    }

    @Test fun differentValueIsShift() {
        val seen = listOf(Substat(StatType.ATK, 13.5, true), Substat(StatType.CRIT, 8.0, true))
        assertTrue(DriftDetector.check(expected, seen) is DriftResult.Shifted)
    }

    @Test fun unreadable() {
        assertEquals(DriftResult.Unreadable, DriftDetector.check(expected, emptyList()))
        assertEquals(DriftResult.Unreadable, DriftDetector.check(expected, expected.take(1)))
    }
}
