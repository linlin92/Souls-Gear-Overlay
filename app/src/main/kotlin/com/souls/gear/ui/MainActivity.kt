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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.souls.gear.core.Preset
import com.souls.gear.core.Slot
import com.souls.gear.data.Repository
import com.souls.gear.overlay.OverlayService

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Repository.init(this)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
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

        Text("4. Gear pool: ${Repository.gear.size} mapped", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { confirmClear = true }, enabled = Repository.gear.isNotEmpty()) { Text("Clear mapped gear") }
        GearTagEditor()

        Text(
            "Made by Lin — an unofficial fan-made tool, not affiliated with SOULS or Habby. " +
                "Information shown is for reference purposes only; always refer to in-game details for the latest and most accurate information. " +
                "This app uses no internet connection, does not record or upload anything, and operates 100% locally on your device.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                .padding(12.dp),
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear all mapped gear?") },
            text = { Text("This removes every recorded piece and empties all presets' assignments.") },
            confirmButton = { TextButton(onClick = { Repository.clearGear(); confirmClear = false }) { Text("Clear") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun GearTagEditor() {
    var editing by remember { mutableStateOf<Slot?>(null) }
    if (Repository.gear.isEmpty()) return
    Text("Edit piece labels (auto tag: Refinement Options only)", style = MaterialTheme.typography.labelLarge)
    Repository.gear.values.sortedBy { it.slot.row * Slot.COLS + it.slot.col }.forEach { g ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("(${g.slot.row + 1},${g.slot.col + 1}) ${g.label}" + if (g.customTag != null) " ✎" else "", Modifier.weight(1f))
            TextButton(onClick = { editing = g.slot }) { Text("Edit") }
        }
    }
    editing?.let { slot ->
        val item = Repository.gear[slot] ?: return@let
        var text by remember(slot) { mutableStateOf(item.customTag ?: "") }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Label for (${slot.row + 1},${slot.col + 1})") },
            text = { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("e.g. ACC, PR, Normal, Blue, Mimic") }, supportingText = { Text("Leave empty to use auto tag ${item.tag}") }) },
            confirmButton = { TextButton(onClick = { Repository.setCustomTag(slot, text); editing = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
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
        Text("Pieces in \"${p.name}\" (tap to add/remove)", style = MaterialTheme.typography.labelLarge)
        if (Repository.gear.isEmpty()) Text("Map some gear first.", style = MaterialTheme.typography.bodySmall)
        for (row in 0 until Slot.ROWS) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (col in 0 until Slot.COLS) {
                    val slot = Slot(row, col)
                    val item = Repository.gear[slot]
                    FilterChip(
                        selected = slot in p.slots,
                        onClick = { Repository.toggleInPreset(p.id, slot) },
                        enabled = item != null,
                        label = { Text(item?.label ?: "·", style = MaterialTheme.typography.labelSmall, maxLines = 1) },
                        modifier = Modifier.weight(1f),
                    )
                }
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
