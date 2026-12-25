package com.souls.gear.core

/**
 * Picks out the orange/gold substat text of an item card (white primary stats are ignored).
 * Measured: substats ~rgb(225,200,160), primary stats ~rgb(205,193,177).
 */
object OrangeFilter {
    fun isOrange(r: Int, g: Int, b: Int) = r >= 150 && r - b >= 45 && r - g >= 18

    fun isOrange(argb: Int) = isOrange((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /** Black text on white where [pixels] are orange, white elsewhere: ready for OCR. */
    fun mask(pixels: IntArray): IntArray =
        IntArray(pixels.size) { if (isOrange(pixels[it])) BLACK else WHITE }

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
}
