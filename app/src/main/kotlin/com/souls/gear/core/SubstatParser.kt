package com.souls.gear.core

/** Pure OCR text -> structured substats. */
object SubstatParser {
    private val line = Regex("""^\s*([A-Za-z][A-Za-z ._']*?)\s*[:+\-]?\s*(?:[xX\u00D7]\s*)?\+?\s*(\d+(?:[.,]\d+)?)\s*(%)?\s*$""")
    private val numberOnly = Regex("""^\s*\+?\s*(\d+(?:[.,]\d+)?)\s*(%)?\s*$""")
    private val refine = Regex("""^\s*\+\s*(\d{1,4})\s*$""")

    fun parse(text: String): List<Substat> {
        val all = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        // Only "Refinement Options" count; drop anything above that header (e.g. Equipment Stat).
        val header = all.indexOfLast { it.contains("refinement", ignoreCase = true) }
        val lines = if (header >= 0) all.drop(header + 1) else all
        val out = LinkedHashMap<StatType, Substat>()
        var i = 0
        while (i < lines.size) {
            var candidate = lines[i]
            // Name and value split across two OCR lines: "Crit DMG" / "24%".
            if (!line.matches(candidate) && StatType.fromName(candidate) != null &&
                i + 1 < lines.size && numberOnly.matches(lines[i + 1])
            ) {
                candidate = candidate + " " + lines[i + 1]
                i++
            }
            line.matchEntire(candidate)?.let { m ->
                val type = StatType.fromName(m.groupValues[1])
                val value = m.groupValues[2].replace(',', '.').toDoubleOrNull()
                if (type != null && value != null && type !in out) {
                    out[type] = Substat(type, value, m.groupValues[3].isNotEmpty())
                }
            }
            i++
        }
        return out.values.toList()
    }

    /** Equipment type from a popup subtitle such as "Agility Weapon" or "Strength Helmet". */
    fun parseEquipType(text: String): EquipType? {
        val words = text.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        return when {
            "weapon" in words -> EquipType.WEAPON
            "helmet" in words || "hat" in words -> EquipType.HAT
            "armor" in words || "armour" in words || "robe" in words -> EquipType.ROBE
            "boots" in words || "boot" in words -> EquipType.BOOTS
            else -> null
        }
    }

    /** First standalone "+200"-style line, if present. */
    fun parseRefine(text: String): Int? =
        text.lines().firstNotNullOfOrNull { refine.matchEntire(it)?.groupValues?.get(1)?.toIntOrNull() }
}
