package com.souls.gear.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.souls.gear.core.BoardKey
import com.souls.gear.core.BoardStore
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

    var store by mutableStateOf(BoardStore()); private set
    var presets by mutableStateOf<List<Preset>>(emptyList()); private set
    var selectedPresetId by mutableStateOf<String?>(null); private set
    var allTags by mutableStateOf(true); private set
    var calibration by mutableStateOf(Calibration.DEFAULT); private set

    /** Mapped gear of the active (filter, page) board. */
    val gear: Map<Slot, GearItem> get() = store.activeGear
    val activeBoard: BoardKey get() = store.activeKey

    val selectedPreset: Preset? get() = presets.firstOrNull { it.id == selectedPresetId }

    @Synchronized
    fun init(context: Context) {
        if (file != null) return
        file = File(context.applicationContext.filesDir, "state.json")
        runCatching { file?.takeIf { it.exists() }?.readText()?.let(::decode) }
    }

    // --- mutations (each persists) ---
    fun putGear(board: BoardKey, item: GearItem) = update { store = store.put(board, item) }
    fun setCustomTag(board: BoardKey, slot: Slot, tag: String?) = update { store = store.setCustomTag(board, slot, tag) }

    fun clearBoard(board: BoardKey) = update {
        store = store.clear(board)
        presets = presets.map { p -> p.cleared { it != board } }
    }

    fun clearGear() = update { store = store.clearAll(); presets = presets.map { it.cleared() } }
    fun select(filter: String, page: Int) = update { store = store.select(filter, page) }
    fun nextPage() = update { store = store.nextPage() }
    fun addPage() = update { store = store.addPage() }
    fun addFilter(name: String) = update { store = store.addFilter(name) }
    fun deleteFilter(name: String) = update {
        store = store.deleteFilter(name)
        presets = presets.map { p -> p.cleared { it.filter != name } }
    }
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

    fun toggleInPreset(id: String, board: BoardKey, slot: Slot) = update {
        presets = presets.map { if (it.id != id) it else it.toggled(board, slot) }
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
        put("activeFilter", store.activeFilter)
        put("activePage", store.activePage)
        put("pageCount", store.pageCount)
        put("filters", JSONArray(store.filters))
        put("presets", JSONArray(presets.map { p ->
            JSONObject().put("id", p.id).put("name", p.name).put("boards", JSONArray(
                p.boards.filterValues { it.isNotEmpty() }.map { (b, slots) ->
                    JSONObject().put("filter", b.filter).put("page", b.page).put("slots", JSONArray(slots.map { it.key }))
                },
            ))
        }))
        put("gear", JSONArray(store.boards.flatMap { (b, items) -> items.values.map { b to it } }.map { (b, g) ->
            JSONObject()
                .put("filter", b.filter)
                .put("page", b.page)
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
            // Old format: a flat "slots" list belongs to the legacy board (INT / Top).
            val boards = p.optJSONArray("boards").objects().associate { b ->
                BoardKey(b.getString("filter"), b.getInt("page")) to
                    b.getJSONArray("slots").strings().mapNotNull(Slot::fromKey).toSet()
            }.ifEmpty {
                p.optJSONArray("slots")?.strings()?.mapNotNull(Slot::fromKey)?.toSet()
                    ?.takeIf { it.isNotEmpty() }?.let { mapOf(BoardKey.LEGACY to it) } ?: emptyMap()
            }
            Preset(p.getString("id"), p.getString("name"), boards)
        }
        val entries = o.optJSONArray("gear").objects().mapNotNull { g ->
            val slot = Slot.fromKey(g.getString("slot")) ?: return@mapNotNull null
            val item = GearItem(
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
            val key = if (g.has("filter")) BoardKey(g.getString("filter"), g.optInt("page")) else null
            key to item
        }
        store = BoardStore.fromEntries(
            entries,
            filters = o.optJSONArray("filters")?.strings(),
            activeFilter = o.optString("activeFilter", "").ifEmpty { null },
            activePage = o.optInt("activePage", 0),
            pageCount = o.optInt("pageCount", BoardStore.MIN_PAGES),
        )
    }

    private fun rect(r: NRect) = JSONObject()
        .put("l", r.left.toDouble()).put("t", r.top.toDouble()).put("r", r.right.toDouble()).put("b", r.bottom.toDouble())

    private fun rect(o: JSONObject) =
        NRect(o.getDouble("l").toFloat(), o.getDouble("t").toFloat(), o.getDouble("r").toFloat(), o.getDouble("b").toFloat())

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
