package com.souls.gear.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GridGeometryTest {
    private val b = NRect(0f, 0f, 1f, 1f)

    @Test fun cellRect() {
        val r = GridGeometry.cellRect(b, Slot(1, 2))
        assertEquals(0.4f, r.left, 1e-5f)
        assertEquals(0.25f, r.top, 1e-5f)
        assertEquals(0.6f, r.right, 1e-5f)
    }

    @Test fun cellAt() {
        assertEquals(Slot(3, 4), GridGeometry.cellAt(b, 0.99f, 0.99f))
        assertEquals(Slot(0, 0), GridGeometry.cellAt(b, 0.01f, 0.01f))
        assertNull(GridGeometry.cellAt(NRect(0.1f, 0.1f, 0.9f, 0.9f), 0.05f, 0.5f))
    }

    @Test fun nextWraps() {
        assertEquals(Slot(1, 0), GridGeometry.next(Slot(0, 4)))
        assertEquals(Slot(0, 0), GridGeometry.next(Slot(3, 4)))
        assertEquals(Slot(3, 4), GridGeometry.next(Slot(0, 0), -1))
    }
}
