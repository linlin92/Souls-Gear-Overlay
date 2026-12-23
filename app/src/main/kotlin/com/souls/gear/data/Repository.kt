package com.souls.gear.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.souls.gear.core.Calibration
import com.souls.gear.core.EquipType
import com.souls.gear.core.GearItem
import com.souls.gear.core.NRect
import com.souls.gear.core.Preset
import com.souls.gear.core.Slot
import com.souls.gear.core.StatType
import com.souls.gear.core.Substat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Process-wide, file-backed (local JSON only) state shared by the activity and overlay service. */
object Repository {
    private var file: File? = null

    var gear by mutableStateOf<Map<Slot, GearItem>>(emptyMap()); private set
    var presets by mutableStateOf<List<Preset>>(emptyList()); private set
    var selectedPresetId by mutableStateOf<String?>(null); private set
    var allTags by mutableStateOf(true); private set
    var calibration by mutableStateOf(Calibration.DEFAULT); private set

    val selectedPreset: Preset? get() = presets.firstOrNull { it.id == selectedPresetId }

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        file = File(context.applicationContext.filesDir, "state.json")
        runCatching { file?.takeIf { it.exists() }?.readText()?.let(::decode) }
    }

    // --- mutations (each persists) ---
    fun putGear(item: GearItem) = update { gear = gear + (item.slot to item) }
    fun setCustomTag(slot: Slot, tag: String?) = update {
        gear[slot]?.let { gear = gear + (slot to it.copy(customTag = tag?.trim()?.takeIf { t -> t.isNotEmpty() })) }
    }

    fun clearGear() = update { gear = emptyMap(); presets = presets.map { it.copy(slots = emptySet()) } }
    fun saveCalibration(c: Calibration) = update { calibration = c }
    fun saveAllTags(v: Boolean) = update { allTags = v }
    fun selectPreset(id: String?) = update { selectedPresetId = id }

    fun addPreset(name: String) = update {
        val p = Preset(UUID.randomUUID().toString(), name.trim().ifEmpty { "Preset" })
        presets = presets + p
        selectedPresetId = p.id
    }

    fun renamePreset(id: String, name: String) = update {
        presets = presets.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
    }

    fun deletePreset(id: String) = update {
        presets = presets.filterNot { it.id == id }
        if (selectedPresetId == id) selectedPresetId = presets.firstOrNull()?.id
    }

    fun toggleInPreset(id: String, slot: Slot) = update {
        presets = presets.map {
            if (it.id != id) it else it.copy(slots = if (slot in it.slots) it.slots - slot else it.slots + slot)
        }
    }

    @Synchronized
    private fun update(block: () -> Unit) {
        block()
        runCatching { file?.writeText(encode().toString()) }
    }

    // --- JSON ---
    private fun encode() = JSONObject().apply {
        put("allTags", allTags)
        put("selectedPresetId", selectedPresetId ?: JSONObject.NULL)
        put("grid", rect(calibration.grid))
        put("ocr", rect(calibration.ocr))
        put("presets", JSONArray(presets.map { p ->
            JSONObject().put("id", p.id).put("name", p.name).put("slots", JSONArray(p.slots.map { it.key }))
        }))
        put("gear", JSONArray(gear.values.map { g ->
            JSONObject()
                .put("slot", g.slot.key)
                .put("type", g.equipType?.name ?: JSONObject.NULL)
                .put("refine", g.refine ?: JSONObject.NULL)
                .put("tag", g.tag)
                .put("customTag", g.customTag ?: JSONObject.NULL)
                .put("verifiedAt", g.verifiedAt)
                .put("substats", JSONArray(g.substats.map {
                    JSONObject().put("t", it.type.name).put("v", it.value).put("p", it.percent)
                }))
        }))
    }

    private fun decode(text: String) {
        val o = JSONObject(text)
        allTags = o.optBoolean("allTags", true)
        selectedPresetId = o.optString("selectedPresetId", "").ifEmpty { null }
        calibration = Calibration(
            o.optJSONObject("grid")?.let(::rect) ?: Calibration.DEFAULT.grid,
            o.optJSONObject("ocr")?.let(::rect) ?: Calibration.DEFAULT.ocr,
        )
        presets = o.optJSONArray("presets").objects().map { p ->
            Preset(
                p.getString("id"), p.getString("name"),
                p.getJSONArray("slots").strings().mapNotNull(Slot::fromKey).toSet(),
            )
        }
        gear = o.optJSONArray("gear").objects().mapNotNull { g ->
            val slot = Slot.fromKey(g.getString("slot")) ?: return@mapNotNull null
            GearItem(
                slot = slot,
                equipType = g.optString("type", "").let { n -> EquipType.entries.firstOrNull { it.name == n } },
                refine = if (g.isNull("refine")) null else g.optInt("refine"),
                substats = g.getJSONArray("substats").objects().mapNotNull { s ->
                    val t = StatType.entries.firstOrNull { it.name == s.getString("t") } ?: return@mapNotNull null
                    Substat(t, s.getDouble("v"), s.getBoolean("p"))
                },
                tag = g.getString("tag"),
                verifiedAt = g.optLong("verifiedAt"),
                customTag = if (g.isNull("customTag")) null else g.optString("customTag").takeIf { it.isNotEmpty() },
            )
        }.associateBy { it.slot }
    }

    private fun rect(r: NRect) = JSONObject()
        .put("l", r.left.toDouble()).put("t", r.top.toDouble()).put("r", r.right.toDouble()).put("b", r.bottom.toDouble())

    private fun rect(o: JSONObject) =
        NRect(o.getDouble("l").toFloat(), o.getDouble("t").toFloat(), o.getDouble("r").toFloat(), o.getDouble("b").toFloat())

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
