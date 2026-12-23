package com.souls.gear.core

object GridGeometry {
    fun cellRect(bounds: NRect, slot: Slot, rows: Int = Slot.ROWS): NRect {
        val w = bounds.width / Slot.COLS
        val h = bounds.height / rows
        val l = bounds.left + w * slot.col
        val t = bounds.top + h * slot.row
        return NRect(l, t, l + w, t + h)
    }

    /** [x], [y] are fractions of the screen. */
    fun cellAt(bounds: NRect, x: Float, y: Float, rows: Int = Slot.ROWS): Slot? {
        if (x < bounds.left || x >= bounds.right || y < bounds.top || y >= bounds.bottom) return null
        val c = ((x - bounds.left) / bounds.width * Slot.COLS).toInt().coerceIn(0, Slot.COLS - 1)
        val r = ((y - bounds.top) / bounds.height * rows).toInt().coerceIn(0, rows - 1)
        return Slot(r, c)
    }

    /** Next slot in reading order, wrapping around. */
    fun next(slot: Slot, step: Int = 1): Slot {
        val total = Slot.ROWS * Slot.COLS
        val i = ((slot.row * Slot.COLS + slot.col + step) % total + total) % total
        return Slot(i / Slot.COLS, i % Slot.COLS)
    }
}
