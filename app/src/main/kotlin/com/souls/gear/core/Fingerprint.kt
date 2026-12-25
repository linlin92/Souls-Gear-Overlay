package com.souls.gear.core

/**
 * Normalized identity of a scanned gear card: slot + item name + enhancement level (when visible)
 * + normalized substat lines. Slot, name and level are only compared when both sides have them,
 * so a card read without a title still matches one read with it.
 */
data class Fingerprint(
    val slot: ReplaceSlot?,
    val name: String,
    val level: Int?,
    val stats: List<Substat>,
) {
    fun matches(o: Fingerprint): Boolean =
        stats.isNotEmpty() && stats == o.stats &&
            (slot == null || o.slot == null || slot == o.slot) &&
            (level == null || o.level == null || level == o.level) &&
            (name.isEmpty() || o.name.isEmpty() || name == o.name || name in o.name || o.name in name)

    companion object {
        fun of(slot: ReplaceSlot?, name: String?, level: Int?, substats: List<Substat>) = Fingerprint(
            slot,
            (name ?: "").lowercase().replace(Regex("[^a-z]+"), ""),
            level,
            substats.map { it.copy(value = Math.round(it.value * 10) / 10.0) }.sortedBy { it.type.ordinal },
        )

        fun of(item: GearItem) = of(item.equipType?.let(ReplaceSlot::of), null, item.refine, item.substats)
    }
}

/** A fingerprint remembered for one preset (per account). */
data class PresetPrint(val presetId: String, val print: Fingerprint)

object Fingerprints {
    /** Adds [fp] for [presetId], replacing any compatible older print of that preset; no-op if already stored. */
    fun add(list: List<PresetPrint>, presetId: String, fp: Fingerprint): List<PresetPrint> {
        if (fp.stats.isEmpty() || list.any { it.presetId == presetId && it.print == fp }) return list
        return list.filterNot { it.presetId == presetId && it.print.matches(fp) } + PresetPrint(presetId, fp)
    }

    /** Every preset whose stored prints match [fp] (all of them, never a guess), in first-seen order. */
    fun presetsFor(list: List<PresetPrint>, fp: Fingerprint): List<String> =
        list.filter { it.print.matches(fp) }.map { it.presetId }.distinct()
}

/** Gear class (the SOULS filter a hero belongs to). */
enum class GearClass { INT, AGI, STR }

/** Gear type and class from an item title such as "Light Helmet of Revenge". */
object ItemNames {
    private val words = mapOf(
        ReplaceSlot.WPN to setOf("sword", "staff", "bow", "axe", "wand", "dagger", "spear", "mace", "blade", "katana", "hammer", "crossbow", "scepter", "weapon"),
        ReplaceSlot.HELM to setOf("helmet", "helm", "hat", "hood", "cap", "crown", "circlet"),
        ReplaceSlot.ARMOR to setOf("armor", "armour", "robe", "plate", "mail", "tunic", "vest", "cloak"),
        ReplaceSlot.BOOTS to setOf("boots", "boot", "greaves", "shoes", "sandals", "sabatons"),
    )

    /** Set-name words: the strongest class signal ("... of Infinity"). */
    private val setWords = mapOf(
        GearClass.INT to setOf("infinity"), GearClass.AGI to setOf("revenge"), GearClass.STR to setOf("immortality"),
    )
    private val classWords = mapOf(
        GearClass.INT to setOf("staff", "magic", "robe", "hat"),
        GearClass.AGI to setOf("sword", "light"),
        GearClass.STR to setOf("axe", "heavy"),
    )

    private fun tokens(title: String): Set<String> =
        title.lowercase().replace("metal plate", "metalplate") // "plate" alone is armor; "Metal Plate Boots" are boots
            .split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()

    /** Exact, or one typo for words of 6+ letters (minor OCR noise). */
    private fun hit(ws: Set<String>, k: String) =
        k in ws || (k.length >= 6 && ws.any { it.length in k.length - 1..k.length + 1 && editDistance(it, k) <= 1 })

    private fun editDistance(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1).also { it[0] = i }
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }

    /** Null unless exactly one gear type's keyword appears (an ambiguous title is left unclassified). */
    fun slotOf(title: String): ReplaceSlot? {
        val ws = tokens(title)
        return words.filterValues { k -> k.any { hit(ws, it) } }.keys.singleOrNull()
    }

    /** Null unless exactly one class is indicated; a set name ("of Revenge") outranks other keywords. */
    fun classOf(title: String): GearClass? {
        val ws = tokens(title)
        fun pick(m: Map<GearClass, Set<String>>) = m.filterValues { k -> k.any { hit(ws, it) } }.keys.singleOrNull()
        val bySet = setWords.filterValues { k -> k.any { hit(ws, it) } }.keys
        if (bySet.size == 1) return bySet.single()
        if (bySet.size > 1) return null
        val strWords = classWords.getValue(GearClass.STR) + if ("metalplate" in ws) setOf("metalplate") else emptySet()
        return pick(classWords + (GearClass.STR to strWords))
    }

    /**
     * All title lines joined with spaces (wrapped titles like "Metal Plate Boots of" / "Immortality"). Lines with
     * digits or %, or fewer than 3 letters, are skipped as non-title text. Empty when nothing classifies.
     */
    fun title(text: String): String {
        val joined = text.lines().map { it.trim() }
            .filter { l -> l.count { it.isLetter() } >= 3 && l.none { it.isDigit() || it == '%' } }
            .joinToString(" ")
        return if (slotOf(joined) != null || classOf(joined) != null) joined else ""
    }
}
