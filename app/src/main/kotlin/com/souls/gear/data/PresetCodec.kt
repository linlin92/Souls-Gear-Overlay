package com.souls.gear.data

import com.souls.gear.core.BoardKey
import com.souls.gear.core.Calibration
import com.souls.gear.core.NRect
import com.souls.gear.core.Fingerprint
import com.souls.gear.core.Preset
import com.souls.gear.core.PresetPrint
import com.souls.gear.core.ReplaceSlot
import com.souls.gear.core.StatType
import com.souls.gear.core.Substat
import com.souls.gear.core.Slot
import org.json.JSONArray
import org.json.JSONObject

/** JSON (de)serialization for presets and calibration; older saves without newer keys still load. */
object PresetCodec {
    fun encode(p: Preset): JSONObject = JSONObject().put("id", p.id).put("name", p.name).put("boards", JSONArray(
        p.boards.filterValues { it.isNotEmpty() }.map { (b, slots) ->
            val heroes = JSONObject()
            p.heroes[b]?.forEach { (s, h) -> if (s in slots && h.isNotBlank()) heroes.put(s.key, h) }
            JSONObject().put("filter", b.filter).put("page", b.page)
                .put("slots", JSONArray(slots.map { it.key })).put("heroes", heroes)
        },
    ))

    fun decode(p: JSONObject): Preset {
        val boardObjs = p.optJSONArray("boards").objects()
        // Old format: a flat "slots" list belongs to the legacy board (INT / Top).
        val boards = boardObjs.associate { b ->
            BoardKey(b.getString("filter"), b.getInt("page")) to
                b.getJSONArray("slots").strings().mapNotNull(Slot::fromKey).toSet()
        }.ifEmpty {
            p.optJSONArray("slots")?.strings()?.mapNotNull(Slot::fromKey)?.toSet()
                ?.takeIf { it.isNotEmpty() }?.let { mapOf(BoardKey.LEGACY to it) } ?: emptyMap()
        }
        // "heroes" is optional (added in v1.1); missing -> no labels.
        val heroes = boardObjs.mapNotNull { b ->
            val h = b.optJSONObject("heroes") ?: return@mapNotNull null
            val m = h.keys().asSequence().mapNotNull { k -> Slot.fromKey(k)?.let { it to h.optString(k, "") } }
                .filter { it.second.isNotBlank() }.toMap()
            if (m.isEmpty()) null else BoardKey(b.getString("filter"), b.getInt("page")) to m
        }.toMap()
        return Preset(p.getString("id"), p.getString("name"), boards, heroes)
    }

    fun encodePrint(p: PresetPrint): JSONObject = JSONObject()
        .put("preset", p.presetId).put("slot", p.print.slot?.name ?: JSONObject.NULL)
        .put("name", p.print.name).put("level", p.print.level ?: JSONObject.NULL)
        .put("stats", JSONArray(p.print.stats.map { JSONObject().put("t", it.type.name).put("v", it.value).put("p", it.percent) }))

    fun decodePrint(o: JSONObject): PresetPrint? {
        val stats = o.optJSONArray("stats").objects().mapNotNull { s ->
            StatType.entries.firstOrNull { it.name == s.optString("t") }?.let { Substat(it, s.getDouble("v"), s.getBoolean("p")) }
        }
        if (stats.isEmpty()) return null
        val slot = if (o.isNull("slot")) null else ReplaceSlot.entries.firstOrNull { it.name == o.optString("slot") }
        val level = if (o.isNull("level")) null else o.optInt("level")
        return PresetPrint(o.getString("preset"), Fingerprint.of(slot, o.optString("name", ""), level, stats))
    }

    fun encodeCalibration(c: Calibration, into: JSONObject) {
        into.put("grid", rect(c.grid)).put("ocr", rect(c.ocr))
            .put("rgrid", rect(c.replaceGrid)).put("rocr", rect(c.replaceOcr)).put("reocr", rect(c.replaceEquippedOcr))
    }

    fun decodeCalibration(o: JSONObject): Calibration {
        val d = Calibration.DEFAULT
        return Calibration(
            o.optJSONObject("grid")?.let(::rect) ?: d.grid,
            o.optJSONObject("ocr")?.let(::rect) ?: d.ocr,
            o.optJSONObject("rgrid")?.let(::rect) ?: d.replaceGrid,
            o.optJSONObject("rocr")?.let(::rect) ?: d.replaceOcr,
            o.optJSONObject("reocr")?.let(::rect) ?: d.replaceEquippedOcr,
        )
    }

    private fun rect(r: NRect) = JSONObject()
        .put("l", r.left.toDouble()).put("t", r.top.toDouble()).put("r", r.right.toDouble()).put("b", r.bottom.toDouble())

    private fun rect(o: JSONObject) =
        NRect(o.getDouble("l").toFloat(), o.getDouble("t").toFloat(), o.getDouble("r").toFloat(), o.getDouble("b").toFloat())

    internal fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
    internal fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
