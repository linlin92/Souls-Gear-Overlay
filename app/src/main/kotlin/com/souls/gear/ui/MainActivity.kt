package com.souls.gear.ui

import android.Manifest
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.souls.gear.R
import com.souls.gear.core.BoardKey
import com.souls.gear.core.EquipType
import com.souls.gear.core.GearItem
import com.souls.gear.core.GearLibrary
import com.souls.gear.core.Preset
import com.souls.gear.core.Slot
import com.souls.gear.data.Repository
import com.souls.gear.overlay.OverlayService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repository.init(this)
        setContent {
            AppTheme {
                Surface { Home() }
            }
        }
    }
}

@Composable
private fun Home() {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(ctx)) }
    var confirmClear by remember { mutableStateOf(false) }

    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val overlaySettings = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        hasOverlay = Settings.canDrawOverlays(ctx)
    }
    val capture = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.let { if (r.resultCode == android.app.Activity.RESULT_OK) OverlayService.start(ctx, r.resultCode, it) }
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(16.dp).padding(top = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Souls Gear Overlay", style = MaterialTheme.typography.headlineSmall)
        Text("Read-only helper: no network, no taps injected, no accessibility service.", style = MaterialTheme.typography.bodySmall)

        AccountManager()

        Text("1. Permissions", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(
            onClick = {
                overlaySettings.launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
            },
            enabled = !hasOverlay,
        ) { Text(if (hasOverlay) "Overlay permission granted ✓" else "Grant overlay permission") }
        if (Build.VERSION.SDK_INT >= 33) {
            OutlinedButton(onClick = { notif.launch(Manifest.permission.POST_NOTIFICATIONS) }) { Text("Allow notification (shows Stop button)") }
        }

        Text("2. Start", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = hasOverlay, onClick = {
                val mpm = ctx.getSystemService(MediaProjectionManager::class.java)
                capture.launch(mpm.createScreenCaptureIntent())
            }) { Text("Start overlay") }
            OutlinedButton(onClick = { OverlayService.stop(ctx) }) { Text("Stop") }
        }
        Text("Then open SOULS. Use ⚙ in the pill bar to calibrate the grid and substat box.", style = MaterialTheme.typography.bodySmall)

        Text("3. Presets", style = MaterialTheme.typography.titleMedium)
        PresetEditor()

        GearLibraryView()

        GearPoolCard(onClearAll = { confirmClear = true })

        Column(
            modifier = Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text("How the grid order works", style = MaterialTheme.typography.titleSmall)
            Text(
                "Tags are saved by grid position (filter + Page 1/2/3... page + cell), not by the item itself. " +
                    "SOULS reorders the gear list when you equip or unequip a piece, enhance its level, " +
                    "add or change a Refinement, or change the in-game sort/filter. After any of those, " +
                    "the piece in a cell may no longer be the one you mapped. Scan that cell again: if the app " +
                    "shows Grid Shifted, tap Update Map to save the new stats for that cell, or remap the whole board with Map.",
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Text(
            "Made by Lin — an unofficial fan-made tool, not affiliated with SOULS or Habby. " +
                "Information shown is for reference purposes only; always refer to in-game details for the latest and most accurate information. " +
                "This app uses no internet connection, does not record or upload anything, and operates 100% locally on your device.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
        Text(
            "Font: Roboto (Apache License 2.0)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all mapped gear?") },
            text = { Text("This removes every recorded piece on every filter/page and empties all presets' assignments.") },
            confirmButton = { TextButton(onClick = { Repository.clearGear(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun HelperText(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun SubHeading(text: String) =
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun GearPoolCard(onClearAll: () -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp)),
    ) {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.heightIn(min = 48.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Gear pool", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                " · ${Repository.store.totalMapped} mapped",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(if (expanded) "▾" else "▸", style = MaterialTheme.typography.titleMedium)
        }
        if (expanded) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BoardManager(onClearAll)
                GearTagEditor()
            }
        }
    }
}

@Composable
private fun AccountManager() {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val active = Repository.activeAccount

    Text("Account", style = MaterialTheme.typography.titleMedium)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Repository.accounts.forEach { a ->
            FilterChip(selected = a.id == active.id, onClick = { Repository.selectAccount(a.id) }, label = { Text(a.name) })
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(newName, { newName = it }, label = { Text("New account (e.g. Account B)") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = { Repository.addAccount(newName); newName = "" }, enabled = newName.isNotBlank()) { Text("Add") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { renaming = true }) { Text("Rename") }
        OutlinedButton(onClick = { deleting = true }, enabled = Repository.accounts.size > 1) { Text("Delete") }
    }
    Text("Presets and mapped gear are separate per account; calibration is shared.", style = MaterialTheme.typography.bodySmall)

    if (renaming) {
        var name by remember(active.id) { mutableStateOf(active.name) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename account") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { Repository.renameAccount(active.id, name); renaming = false }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete account \"${active.name}\"?") },
            text = { Text("Removes its presets and all mapped gear. Calibration is kept.") },
            confirmButton = { TextButton(onClick = { Repository.deleteAccount(active.id); deleting = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun BoardManager(onClearAll: () -> Unit) {
    val store = Repository.store
    val board = store.activeKey
    var newFilter by remember { mutableStateOf("") }
    var confirmClearBoard by remember { mutableStateOf(false) }
    var confirmDeleteFilter by remember { mutableStateOf(false) }

    SubHeading("Board")
    HelperText("Filter")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        store.filters.forEach { f ->
            FilterChip(selected = f == board.filter, onClick = { Repository.select(f, board.page) }, label = { Text(f) })
        }
    }
    HelperText("Page")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (p in 0 until store.pageCount) {
            FilterChip(selected = p == board.page, onClick = { Repository.select(board.filter, p) }, label = { Text(BoardKey.pageLabel(p)) })
        }
        OutlinedButton(onClick = { Repository.addPage() }) { Text("+ Page") }
    }
    SubHeading("Add filter")
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(newFilter, { newFilter = it }, label = { Text("New filter (e.g. DEF)") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = { Repository.addFilter(newFilter); newFilter = "" }, enabled = newFilter.isNotBlank()) { Text("Add") }
    }
    SubHeading("Manage")
    val warn = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { confirmDeleteFilter = true }, enabled = store.filters.size > 1, colors = warn) { Text("Delete ${board.filter}") }
        OutlinedButton(onClick = { confirmClearBoard = true }, enabled = Repository.gear.isNotEmpty(), colors = warn) { Text("Clear ${board.label}") }
        OutlinedButton(onClick = onClearAll, enabled = store.totalMapped > 0, colors = warn) { Text("Clear all") }
    }
    if (confirmClearBoard) {
        AlertDialog(
            onDismissRequest = { confirmClearBoard = false },
            title = { Text("Clear ${board.label}?") },
            text = { Text("Removes the pieces mapped on this board only.") },
            confirmButton = { TextButton(onClick = { Repository.clearBoard(board); confirmClearBoard = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClearBoard = false }) { Text("Cancel") } },
        )
    }
    if (confirmDeleteFilter) {
        AlertDialog(
            onDismissRequest = { confirmDeleteFilter = false },
            title = { Text("Delete filter ${board.filter}?") },
            text = { Text("Removes the filter and every piece mapped under it.") },
            confirmButton = { TextButton(onClick = { Repository.deleteFilter(board.filter); confirmDeleteFilter = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDeleteFilter = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GearTagEditor() {
    val board = Repository.activeBoard
    var editing by remember { mutableStateOf<Slot?>(null) }
    if (Repository.gear.isEmpty()) return
    SubHeading("Mapped pieces")
    HelperText("${board.label.replaceFirst(" ", " · ")} · auto tag from Refinement Options")
    Repository.gear.values.sortedBy { it.slot.row * Slot.COLS + it.slot.col }.forEach { g ->
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            GearHeader(board, g)
            Text(g.label + if (g.customTag != null) " ✎" else "", Modifier.weight(1f))
            TextButton(onClick = { editing = g.slot }) { Text("Edit") }
        }
    }
    editing?.let { slot ->
        val item = Repository.gear[slot] ?: return@let
        EditPieceDialog(board, item, onDone = { editing = null })
    }
}

@Composable
private fun PresetEditor() {
    var newName by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Preset?>(null) }
    var deleting by remember { mutableStateOf<Preset?>(null) }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(newName, { newName = it }, label = { Text("New preset name") }, singleLine = true, modifier = Modifier.weight(1f))
        Button(onClick = { Repository.addPreset(newName); newName = "" }, enabled = newName.isNotBlank()) { Text("Add") }
    }
    if (Repository.presets.isEmpty()) Text("No presets yet.", style = MaterialTheme.typography.bodySmall)

    Repository.presets.forEach { p ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = p.id == Repository.selectedPresetId, onClick = { Repository.selectPreset(p.id) })
            Text(p.name, Modifier.weight(1f))
            TextButton(onClick = { renaming = p }) { Text("Rename") }
            TextButton(onClick = { deleting = p }) { Text("Delete") }
        }
    }

    Repository.selectedPreset?.let { p ->
        val board = Repository.activeBoard
        Text("Pieces in \"${p.name}\" on ${board.label} (tap to add/remove)", style = MaterialTheme.typography.labelLarge)
        if (Repository.gear.isEmpty()) Text("Map some gear first.", style = MaterialTheme.typography.bodySmall)
        for (row in 0 until Slot.ROWS) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in 0 until Slot.COLS) {
                    val slot = Slot(row, col)
                    val item = Repository.gear[slot]
                    FilterChip(
                        selected = slot in p.slotsOn(board),
                        onClick = { Repository.toggleInPreset(p.id, board, slot) },
                        enabled = item != null,
                        label = { Text(item?.label ?: "·", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
        val picked = p.slotsOn(board).filter { it in Repository.gear }.sortedWith(compareBy({ it.row }, { it.col }))
        if (picked.isNotEmpty()) {
            Text("Hero / role labels (shown in Replace mode)", style = MaterialTheme.typography.labelLarge)
            picked.forEach { slot ->
                OutlinedTextField(
                    value = p.heroLabel(board, slot),
                    onValueChange = { Repository.setHeroLabel(p.id, board, slot, it) },
                    label = { Text("#${slot.row * Slot.COLS + slot.col + 1} ${Repository.gear[slot]?.label ?: ""}") },
                    placeholder = { Text("e.g. Lilith") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    renaming?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Rename preset") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { Repository.renamePreset(p.id, name); renaming = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { p ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete \"${p.name}\"?") },
            confirmButton = { TextButton(onClick = { Repository.deletePreset(p.id); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GearLibraryView() {
    var presetId by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Pair<BoardKey, Slot>?>(null) }
    val account = Repository.activeAccount
    // Selections can go stale after account switch / deletes.
    val pid = presetId?.takeIf { id -> account.presets.any { it.id == id } }
    val flt = filter?.takeIf { it in account.store.filters }
    val entries = GearLibrary.entries(account, pid, flt)

    Text("Gear Library - ${account.name}", style = MaterialTheme.typography.titleMedium)
    Text("Preset", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = pid == null, onClick = { presetId = null }, label = { Text("All gear") })
        account.presets.forEach { p -> FilterChip(selected = p.id == pid, onClick = { presetId = p.id }, label = { Text(p.name) }) }
    }
    Text("Filter", style = MaterialTheme.typography.labelLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = flt == null, onClick = { filter = null }, label = { Text("All") })
        account.store.filters.forEach { f -> FilterChip(selected = f == flt, onClick = { filter = f }, label = { Text(f) }) }
    }
    if (entries.isEmpty()) {
        Text("No gear mapped here yet", style = MaterialTheme.typography.bodySmall)
    } else {
        // Bounded height so the list can be lazy inside the scrolling screen.
        androidx.compose.foundation.lazy.LazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            entries.groupBy { it.board }.forEach { (board, rows) ->
                item(key = "h-${board.filter}-${board.page}") {
                    Text(board.label.replaceFirst(" ", " · "), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                }
                items(rows, key = { "${board.filter}-${board.page}-${it.item.slot.key}" }) { e ->
                    val g = e.item
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GearHeader(board, g, showPage = true)
                        Column(Modifier.weight(1f)) {
                            Text(
                                g.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = androidx.compose.ui.graphics.Color(0xFFFFD54F),
                                modifier = Modifier.background(androidx.compose.ui.graphics.Color(0xF20B0E14), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Text(g.substats.joinToString(" · ") { it.display() }.ifEmpty { "No substats" }, style = MaterialTheme.typography.bodySmall)
                            if (e.presetNames.isNotEmpty()) Text("Presets: ${e.presetNames.joinToString(", ")}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { editing = board to g.slot }) { Text("Edit") }
                    }
                }
            }
        }
    }

    editing?.let { (board, slot) ->
        val item = account.store.gearOn(board)[slot] ?: return@let
        EditPieceDialog(board, item, onDone = { editing = null })
    }
}

@Composable
private fun EditPieceDialog(board: BoardKey, item: GearItem, onDone: () -> Unit) {
    var text by remember(board, item.slot) { mutableStateOf(item.customTag ?: "") }
    var type by remember(board, item.slot) { mutableStateOf(item.equipType) }
    AlertDialog(
        onDismissRequest = onDone,
        title = { Text("Edit ${board.label} #${cellNumber(item.slot)}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("e.g. ACC, PR, Normal, Blue, Mimic") }, supportingText = { Text("Leave empty to use auto tag ${item.tag}") })
                Text("Type", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EQUIP_CHIPS.forEach { (t, name) ->
                        FilterChip(selected = type == t, onClick = { type = if (type == t) null else t }, label = { Text(name) })
                    }
                    FilterChip(selected = type == null, onClick = { type = null }, label = { Text("None") })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Repository.setCustomTag(board, item.slot, text)
                if (type != item.equipType) Repository.setEquipType(board, item.slot, type)
                onDone()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Cancel") } },
    )
}

private val EQUIP_CHIPS = listOf(
    EquipType.WEAPON to "Weapon", EquipType.HAT to "Helmet", EquipType.ROBE to "Armor", EquipType.BOOTS to "Boots",
)

private fun cellNumber(slot: Slot) = slot.row * Slot.COLS + slot.col + 1

private fun classIcon(filter: String): Int? = when (filter.uppercase()) {
    "STR" -> R.drawable.ic_class_str
    "AGI" -> R.drawable.ic_class_agi
    "INT" -> R.drawable.ic_class_int
    else -> null
}

private fun gearIcon(filter: String, type: EquipType?): Int? {
    if (type == null) return null
    return when (filter.uppercase()) {
        "STR" -> when (type) {
            EquipType.WEAPON -> R.drawable.ic_gear_str_weapon; EquipType.HAT -> R.drawable.ic_gear_str_hat
            EquipType.ROBE -> R.drawable.ic_gear_str_robe; EquipType.BOOTS -> R.drawable.ic_gear_str_boots
        }
        "AGI" -> when (type) {
            EquipType.WEAPON -> R.drawable.ic_gear_agi_weapon; EquipType.HAT -> R.drawable.ic_gear_agi_hat
            EquipType.ROBE -> R.drawable.ic_gear_agi_robe; EquipType.BOOTS -> R.drawable.ic_gear_agi_boots
        }
        "INT" -> when (type) {
            EquipType.WEAPON -> R.drawable.ic_gear_int_weapon; EquipType.HAT -> R.drawable.ic_gear_int_hat
            EquipType.ROBE -> R.drawable.ic_gear_int_robe; EquipType.BOOTS -> R.drawable.ic_gear_int_boots
        }
        else -> null
    }
}

/** Mythic gold tile with the gear sprite, class icon and cell number. */
@Composable
private fun GearHeader(board: BoardKey, g: GearItem, showPage: Boolean = false) {
    val tileShape = RoundedCornerShape(10.dp)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(
            Modifier.size(42.dp)
                .background(Brush.verticalGradient(listOf(Color(0xFFF2C94C), Color(0xFFC68B17))), tileShape)
                .border(1.dp, Color(0xFFFFE899), tileShape)
                .padding(3.dp),
            contentAlignment = Alignment.Center,
        ) {
            (gearIcon(board.filter, g.equipType) ?: classIcon(board.filter))?.let {
                Image(painterResource(it), contentDescription = null, modifier = Modifier.fillMaxWidth())
            } ?: Text("?", color = Color(0x99000000), style = MaterialTheme.typography.titleMedium)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            classIcon(board.filter)?.let { Image(painterResource(it), contentDescription = board.filter, modifier = Modifier.size(18.dp)) }
                ?: Text(board.filter, style = MaterialTheme.typography.labelSmall)
            Text(
                (if (showPage) "${BoardKey.pageLabel(board.page)} " else "") + "#${cellNumber(g.slot)}",
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
