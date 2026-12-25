package com.souls.gear.core

/**
 * Picks out the orange/gold substat text of an item card (white primary stats are ignored).
 * Measured: substats ~rgb(225,200,160) (faded: ~rgb(138,119,95)), primary stats ~rgb(205,193,177).
 */
object OrangeFilter {
    /**
     * Warm orange: dim enough text (R >= 100) still passes, but needs real chroma. Saturation (r-b)/r must
     * be 0.20..0.45: measured substats are ~0.29-0.31 (bright or faded), white primary stats ~0.14 (too
     * neutral), and brown/gold frame pixels 0.5+ (too saturated). Dark card background fails R >= 100.
     */
    fun isOrange(r: Int, g: Int, b: Int): Boolean {
        if (r < 100 || r <= g || g <= b || r - g < 10 || r - b < 24) return false
        val sat = (r - b).toFloat() / r
        return sat in 0.20f..0.45f
    }

    fun isOrange(argb: Int) = isOrange((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    /** Black text on white where [pixels] are orange, white elsewhere: ready for OCR. */
    fun mask(pixels: IntArray): IntArray =
        IntArray(pixels.size) { if (isOrange(pixels[it])) BLACK else WHITE }

    private const val BLACK = 0xFF000000.toInt()
    private const val WHITE = 0xFFFFFFFF.toInt()
}
