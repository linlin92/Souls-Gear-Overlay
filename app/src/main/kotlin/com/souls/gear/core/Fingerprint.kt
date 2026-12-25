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

/** Gear type from an item title such as "Light Helmet of Revenge". */
object ItemNames {
    private val words = mapOf(
        ReplaceSlot.WPN to setOf("sword", "staff", "bow", "axe", "wand", "dagger", "spear", "mace", "blade", "katana", "hammer", "crossbow", "scepter", "weapon"),
        ReplaceSlot.HELM to setOf("helmet", "helm", "hat", "hood", "cap", "crown", "circlet"),
        ReplaceSlot.ARMOR to setOf("armor", "armour", "robe", "plate", "mail", "tunic", "vest", "cloak"),
        ReplaceSlot.BOOTS to setOf("boots", "boot", "greaves", "shoes", "sandals", "sabatons"),
    )

    /** Null unless exactly one gear type's keyword appears (an ambiguous title is left unclassified). */
    fun slotOf(title: String): ReplaceSlot? {
        val ws = title.lowercase().split(Regex("[^a-z]+")).filter { it.isNotEmpty() }.toSet()
        return words.filterValues { k -> k.any { it in ws } }.keys.singleOrNull()
    }

    /** First line that classifies as a gear title. */
    fun title(text: String): String =
        text.lines().map { it.trim() }.firstOrNull { it.isNotEmpty() && slotOf(it) != null } ?: ""
}
