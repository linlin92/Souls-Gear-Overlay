package com.souls.gear.core

/** Position of a piece in the 5-column grid. */
data class Slot(val row: Int, val col: Int) {
    val key: String get() = "$row,$col"

    companion object {
        const val COLS = 5
        const val ROWS = 4

        fun fromKey(key: String): Slot? {
            val p = key.split(',')
            if (p.size != 2) return null
            val r = p[0].toIntOrNull() ?: return null
            val c = p[1].toIntOrNull() ?: return null
            return Slot(r, c)
        }

        fun all(): List<Slot> = (0 until ROWS).flatMap { r -> (0 until COLS).map { c -> Slot(r, c) } }
    }
}

enum class EquipType { WEAPON, HAT, ROBE, BOOTS }

/**
 * Stats the parser understands. [code] is the short auto-tag code (e.g. CD), [label] the readable
 * name. [aliases] are normalized (lowercase letters + single spaces) OCR names, matched exactly.
 */
enum class StatType(val code: String, val label: String, val aliases: List<String>) {
    ATK("ATK", "Attack", listOf("atk", "attack")),
    HP("HP", "HP", listOf("hp", "health")),
    DEF("DEF", "Defense", listOf("def", "defense", "defence")),
    CRIT("CR", "Crit Rate", listOf("crit", "crit rate", "critical rate", "crit chance", "critical hit rate")),
    CRIT_DMG("CD", "Crit Damage", listOf("crit dmg", "crit damage", "critical dmg", "critical damage")),
    SPD("SPD", "Speed", listOf("spd", "speed", "attack speed")),
    PEN("PEN", "Penetration", listOf("pen", "penetration")),
    PR("PR", "Physical Resistance", listOf("pr", "phys resist", "physical resist", "physical resistance")),
    MR("MR", "Magic Resistance", listOf("mr", "magic resist", "magic resistance")),
    DODGE("DO", "Dodge Rate", listOf("dodge", "dodge rate")),
    ACC("ACC", "Accuracy", listOf("acc", "accuracy")),
    CCR("CC", "CC Resistance", listOf("ccr", "cc resist", "cc resistance", "crowd control resist", "crowd control resistance")),
    CRES("CRes", "Crit Resistance", listOf("crit resist", "crit resistance", "critical resist", "critical resistance"));

    companion object {
        fun fromName(raw: String): StatType? {
            val n = normalize(raw)
            return entries.firstOrNull { n in it.aliases }
        }

        fun normalize(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z ]"), " ").replace(Regex("\\s+"), " ").trim()
    }
}

data class Substat(val type: StatType, val value: Double, val percent: Boolean) {
    private fun num(): String = (if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()) + if (percent) "%" else ""

    /** Readable form for banners/details, e.g. "Crit Damage 8.3%". */
    fun display(): String = "${type.label} ${num()}"
}

data class GearItem(
    val slot: Slot,
    val equipType: EquipType? = null,
    val refine: Int? = null,
    val substats: List<Substat>,
    val tag: String,
    val verifiedAt: Long,
    /** User-edited label; survives re-scans. */
    val customTag: String? = null,
) {
    /** What the overlay and app show. */
    val label: String get() = customTag?.takeIf { it.isNotBlank() } ?: tag
}

/** Preset membership is stored per board, so a preset can differ for each filter/page. */
data class Preset(
    val id: String,
    val name: String,
    val boards: Map<BoardKey, Set<Slot>> = emptyMap(),
    /** Optional hero/role label per piece (e.g. "Lilith"); absent = "". */
    val heroes: Map<BoardKey, Map<Slot, String>> = emptyMap(),
) {
    fun slotsOn(board: BoardKey): Set<Slot> = boards[board] ?: emptySet()
    fun heroLabel(board: BoardKey, slot: Slot): String = heroes[board]?.get(slot) ?: ""

    fun toggled(board: BoardKey, slot: Slot): Preset {
        val cur = slotsOn(board)
        val removing = slot in cur
        return copy(boards = boards + (board to if (removing) cur - slot else cur + slot))
            .let { if (removing) it.withHero(board, slot, "") else it }
    }

    fun withHero(board: BoardKey, slot: Slot, label: String): Preset {
        val m = (heroes[board] ?: emptyMap()).let { if (label.isBlank()) it - slot else it + (slot to label.trim()) }
        return copy(heroes = if (m.isEmpty()) heroes - board else heroes + (board to m))
    }

    fun cleared(keep: (BoardKey) -> Boolean = { false }): Preset =
        copy(boards = boards.filterKeys(keep), heroes = heroes.filterKeys(keep))
}

/** Fractions (0..1) of the screen, so calibration survives any resolution/aspect ratio. */
data class NRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * [grid]/[ocr] are for the inventory (5x4) screen; [replaceGrid]/[replaceOcr] for the
 * "Choose the equipment to replace" screen (5x2 picker + candidate substat column).
 */
data class Calibration(
    val grid: NRect,
    val ocr: NRect,
    val replaceGrid: NRect = NRect(0.08f, 0.58f, 0.92f, 0.74f),
    val replaceOcr: NRect = NRect(0.51f, 0.48f, 0.90f, 0.56f),
    /** Top-left equipped card's stat area (Replace mode). */
    val replaceEquippedOcr: NRect = NRect(0.08f, 0.395f, 0.46f, 0.555f),
) {
    companion object {
        val DEFAULT = Calibration(
            grid = NRect(0.04f, 0.20f, 0.96f, 0.77f),
            ocr = NRect(0.26f, 0.43f, 0.94f, 0.66f),
        )
    }
}
