package com.souls.gear.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.souls.gear.core.AccountBook
import com.souls.gear.core.AccountProfile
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
import com.souls.gear.core.TagFormatter
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** Process-wide, file-backed (local JSON only) state shared by the activity and overlay service. */
object Repository {
    private var file: File? = null

    var book by mutableStateOf(AccountBook.fresh()); private set
    val accounts: List<AccountProfile> get() = book.accounts
    val activeAccount: AccountProfile get() = book.active
    val store: BoardStore get() = book.active.store
    val presets: List<Preset> get() = book.active.presets
    val selectedPresetId: String? get() = book.active.selectedPresetId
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

    // --- mutations (each persists; all act on the active account) ---
    private fun edit(f: (AccountProfile) -> AccountProfile) = update { book = book.updateActive(f) }
    private fun editStore(f: (BoardStore) -> BoardStore) = edit { it.copy(store = f(it.store)) }
    private fun editPresets(f: (List<Preset>) -> List<Preset>) = edit { it.copy(presets = f(it.presets)) }

    fun putGear(board: BoardKey, item: GearItem) = editStore { it.put(board, item) }
    fun setEquipType(board: BoardKey, slot: Slot, type: EquipType?) = editStore { st ->
        st.gearOn(board)[slot]?.let { st.put(board, it.copy(equipType = type)) } ?: st
    }
    fun setCustomTag(board: BoardKey, slot: Slot, tag: String?) = editStore { it.setCustomTag(board, slot, tag) }

    fun clearBoard(board: BoardKey) = edit { a ->
        a.copy(store = a.store.clear(board), presets = a.presets.map { p -> p.cleared { it != board } })
    }

    fun clearGear() = edit { a -> a.copy(store = a.store.clearAll(), presets = a.presets.map { it.cleared() }) }
    fun select(filter: String, page: Int) = editStore { it.select(filter, page) }
    fun prevPage() = editStore { it.prevPage() }
    fun nextPage() = editStore { it.nextPage() }
    fun addPage() = editStore { it.addPage() }
    fun addFilter(name: String) = editStore { it.addFilter(name) }
    fun deleteFilter(name: String) = edit { a ->
        a.copy(store = a.store.deleteFilter(name), presets = a.presets.map { p -> p.cleared { it.filter != name } })
    }
    fun saveCalibration(c: Calibration) = update { calibration = c }
    fun saveAllTags(v: Boolean) = update { allTags = v }
    fun selectPreset(id: String?) = edit { it.copy(selectedPresetId = id) }

    fun addPreset(name: String) = edit {
        val p = Preset(UUID.randomUUID().toString(), name.trim().ifEmpty { "Preset" })
        it.copy(presets = it.presets + p, selectedPresetId = p.id)
    }

    fun renamePreset(id: String, name: String) = editPresets { ps ->
        ps.map { if (it.id == id) it.copy(name = name.trim().ifEmpty { it.name }) else it }
    }

    fun deletePreset(id: String) = edit { a ->
        val left = a.presets.filterNot { it.id == id }
        a.copy(presets = left, selectedPresetId = if (a.selectedPresetId == id) left.firstOrNull()?.id else a.selectedPresetId)
    }

    fun toggleInPreset(id: String, board: BoardKey, slot: Slot) = editPresets { ps ->
        ps.map { if (it.id != id) it else it.toggled(board, slot) }
    }

    // --- accounts ---
    fun addAccount(name: String) = update { book = book.add(UUID.randomUUID().toString(), name) }
    fun renameAccount(id: String, name: String) = update { book = book.rename(id, name) }
    fun deleteAccount(id: String) = update { book = book.delete(id) }
    fun selectAccount(id: String) = update { book = book.select(id) }

    @Synchronized
    private fun update(block: () -> Unit) {
        block()
        runCatching { file?.writeText(encode().toString()) }
    }

    // --- JSON ---
    private fun encode() = JSONObject().apply {
        put("allTags", allTags)
        put("grid", rect(calibration.grid))
        put("ocr", rect(calibration.ocr))
        put("activeAccountId", book.activeId)
        put("accounts", JSONArray(book.accounts.map(::encodeAccount)))
    }

    private fun encodeAccount(a: AccountProfile) = JSONObject().apply {
        put("id", a.id)
        put("name", a.name)
        put("selectedPresetId", a.selectedPresetId ?: JSONObject.NULL)
        encodeBoards(a.presets, a.store)
    }

    private fun JSONObject.encodeBoards(presets: List<Preset>, store: BoardStore) {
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
        calibration = Calibration(
            o.optJSONObject("grid")?.let(::rect) ?: Calibration.DEFAULT.grid,
            o.optJSONObject("ocr")?.let(::rect) ?: Calibration.DEFAULT.ocr,
        )
        val list = o.optJSONArray("accounts").objects().map { decodeAccount(it, it.getString("id"), it.optString("name", "Main")) }
        book = if (list.isEmpty()) {
            // Legacy file without accounts: everything belongs to the default "Main" account.
            val main = decodeAccount(o, AccountBook.DEFAULT_ID, "Main")
            AccountBook(listOf(main), main.id)
        } else {
            val active = o.optString("activeAccountId", "")
            AccountBook(list, if (list.any { it.id == active }) active else list.first().id)
        }
    }

    private fun decodeAccount(o: JSONObject, id: String, name: String): AccountProfile {
        val presets = o.optJSONArray("presets").objects().map { p ->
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
            val substats = g.getJSONArray("substats").objects().mapNotNull { s ->
                val t = StatType.entries.firstOrNull { it.name == s.getString("t") } ?: return@mapNotNull null
                Substat(t, s.getDouble("v"), s.getBoolean("p"))
            }
            val item = GearItem(
                slot = slot,
                equipType = g.optString("type", "").let { n -> EquipType.entries.firstOrNull { it.name == n } },
                refine = if (g.isNull("refine")) null else g.optInt("refine"),
                substats = substats,
                // Recompute the auto tag so older mappings pick up the current codes; customTag is untouched.
                tag = if (substats.isEmpty()) g.getString("tag") else TagFormatter.compactTag(substats),
                verifiedAt = g.optLong("verifiedAt"),
                customTag = if (g.isNull("customTag")) null else g.optString("customTag").takeIf { it.isNotEmpty() },
            )
            val key = if (g.has("filter")) BoardKey(g.getString("filter"), g.optInt("page")) else null
            key to item
        }
        val store = BoardStore.fromEntries(
            entries,
            filters = o.optJSONArray("filters")?.strings(),
            activeFilter = o.optString("activeFilter", "").ifEmpty { null },
            activePage = o.optInt("activePage", 0),
            pageCount = o.optInt("pageCount", BoardStore.MIN_PAGES),
        )
        val sel = o.optString("selectedPresetId", "").ifEmpty { null }
        return AccountProfile(id, name, presets, store, sel).normalized()
    }

    private fun rect(r: NRect) = JSONObject()
        .put("l", r.left.toDouble()).put("t", r.top.toDouble()).put("r", r.right.toDouble()).put("b", r.bottom.toDouble())

    private fun rect(o: JSONObject) =
        NRect(o.getDouble("l").toFloat(), o.getDouble("t").toFloat(), o.getDouble("r").toFloat(), o.getDouble("b").toFloat())

    private fun JSONArray?.objects(): List<JSONObject> = this?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
    private fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }
}
