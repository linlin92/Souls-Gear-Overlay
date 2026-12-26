package com.souls.gear.core

data class OcrLine(val text: String, val left: Int, val top: Int, val bottom: Int)

/** Joins OCR fragments that sit on the same visual row ("ATK" + "12.5%") into one text line. */
object LineAssembler {
    fun assemble(lines: List<OcrLine>): String {
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (l in lines.sortedBy { (it.top + it.bottom) / 2 }) {
            val mid = (l.top + l.bottom) / 2
            val row = rows.lastOrNull()?.takeIf { r ->
                val first = r.first()
                mid in first.top..first.bottom
            }
            if (row != null) row.add(l) else rows.add(mutableListOf(l))
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.left }.joinToString(" ") { it.text } }
    }
}
