package com.souls.gear.core

/**
 * Picks out the orange/gold substat text of an item card (white primary stats are ignored).
 * Measured: bright substats ~rgb(242,212,157), dim ~rgb(138,119,95), white primary stats ~rgb(213,200,181),
 * dark brown card background ~rgb(41,29,22).
 */
object OrangeFilter {
    /**
     * Warm orange: R >= 100 rejects the dark background; r > g > b with real chroma rejects gray. Saturation
     * (r-b)/r must be >= 0.24: measured substats are 0.30-0.38, white primary stats 0.13-0.16, and
     * anti-aliased white edges blended into the dark background stay under ~0.23. There is no upper cap, so
     * no saturated orange/gold text is dropped.
     */
    fun isOrange(r: Int, g: Int, b: Int): Boolean {
        if (r < 100 || r <= g || g <= b || r - g < 10 || r - b < 24) return false
        return (r - b).toFloat() / r >= 0.24f
    }

    fun isOrange(argb: Int) = isOrange((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /**
     * Black text on white where [pixels] are orange, white elsewhere: ready for OCR. When [width] is given,
     * orange pixels with no orange neighbour (isolated specks) are dropped; text strokes are untouched.
     */
    fun mask(pixels: IntArray, width: Int = 0): IntArray {
        val on = BooleanArray(pixels.size) { isOrange(pixels[it]) }
        val keep = if (width <= 0) on else BooleanArray(pixels.size) { i ->
            on[i] && hasNeighbour(on, i, width)
        }
        return IntArray(pixels.size) { if (keep[it]) BLACK else WHITE }
    }

    private fun hasNeighbour(on: BooleanArray, i: Int, w: Int): Boolean {
        val x = i % w
        for (dy in -1..1) for (dx in -1..1) {
            if (dx == 0 && dy == 0) continue
            val nx = x + dx
            val j = i + dy * w + dx
            if (nx in 0 until w && j in on.indices && on[j]) return true
        }
        return false
    }

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
}
