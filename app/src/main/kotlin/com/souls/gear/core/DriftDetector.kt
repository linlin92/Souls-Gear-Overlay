package com.souls.gear.core

sealed interface DriftResult {
    /** Visible substats agree with the mapped cell. */
    data object Match : DriftResult

    /** OCR produced too little to judge; no warning, no overwrite. */
    data object Unreadable : DriftResult

    /** Visible substats disagree: the grid has probably shifted. */
    data class Shifted(val expected: String, val seen: String) : DriftResult
}

object DriftDetector {
    private const val TOLERANCE = 0.051

    fun check(expected: List<Substat>, seen: List<Substat>): DriftResult {
        val needed = minOf(2, expected.size)
        if (seen.size < maxOf(needed, 1)) return DriftResult.Unreadable
        val ok = seen.all { s -> expected.any { sameStat(it, s) } }
        return if (ok) DriftResult.Match else DriftResult.Shifted(describe(expected), describe(seen))
    }

    private fun sameStat(a: Substat, b: Substat) =
        a.type == b.type && a.percent == b.percent && kotlin.math.abs(a.value - b.value) <= TOLERANCE

    fun describe(list: List<Substat>): String = list.joinToString(", ") { it.display() }
}
