package com.souls.gear.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.souls.gear.core.BoardKey
import com.souls.gear.core.Fingerprint
import com.souls.gear.core.GridGeometry
import com.souls.gear.core.NRect
import com.souls.gear.core.PresetMatcher
import com.souls.gear.core.ReplaceMatcher
import com.souls.gear.core.ReplaceSlot
import com.souls.gear.core.TagFormatter
import com.souls.gear.core.Slot
import com.souls.gear.data.Repository
import kotlin.math.roundToInt

private val Emerald = Color(0xFF10E08A)
private val Amber = Color(0xFFFFB300)
private val PillBg = Color(0xE6161A22)
private val TagBg = Color(0xF20B0E14)
private val TagBorder = Color(0x99FFD54F)

@Composable
fun MarkerLayer(state: OverlayState, screenW: Int, screenH: Int) {
    if (!state.markersVisible || !state.gridOn || state.collapsed) return
    if (state.mode == PanelMode.REPLACE) { ReplaceLayer(state, screenW, screenH); return }
    val d = LocalDensity.current
    val board = Repository.activeBoard
    val gear = Repository.gear
    val preset = Repository.selectedPreset
    val calib = Repository.calibration
    Box(Modifier.fillMaxSize()) {
        for (slot in Slot.all()) {
            val r = GridGeometry.cellRect(calib.grid, slot)
            val item = gear[slot]
            val inPreset = PresetMatcher.isMatch(preset, board, slot, gear)
            val hits = item?.let { Repository.presetNamesFor(Fingerprint.of(it)) } ?: emptyList()
            val isSel = state.mapping && slot == state.selected
            val showUnmapped = item == null && state.mapping
            if (item == null && !showUnmapped) continue
            Box(
                Modifier
                    .offset { IntOffset((r.left * screenW).roundToInt(), (r.top * screenH).roundToInt()) }
                    .size(with(d) { (r.width * screenW).toDp() }, with(d) { (r.height * screenH).toDp() })
                    .padding(2.dp)
                    .then(
                        when {
                            inPreset -> Modifier
                                .shadow(10.dp, RoundedCornerShape(8.dp), ambientColor = Emerald, spotColor = Emerald)
                                .border(2.dp, Emerald, RoundedCornerShape(8.dp))
                            isSel -> Modifier.border(2.dp, Amber, RoundedCornerShape(8.dp))
                            item == null -> Modifier.drawBehind {
                                drawRoundRect(
                                    Color(0x99FFFFFF),
                                    style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))),
                                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(16f),
                                    size = Size(size.width, size.height),
                                    topLeft = Offset.Zero,
                                )
                            }
                            else -> Modifier
                        },
                    ),
            ) {
                if (item == null) {
                    Text("?", color = Color(0x99FFFFFF), fontSize = 18.sp, modifier = Modifier.align(Alignment.Center))
                } else if (inPreset || Repository.allTags || hits.isNotEmpty()) {
                    Text(
                        (if (inPreset) "★ " else "") + if (hits.isNotEmpty()) hits.joinToString(", ") else item.label,
                        color = if (inPreset) Color(0xFFFFD54F) else Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 2.dp)
                            .background(TagBg, RoundedCornerShape(6.dp))
                            .border(1.dp, if (inPreset) Emerald else TagBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                }
            }
        }
        if (Repository.gear.isEmpty()) {
            Text(
                "Tap Map, then tap each piece (or use ◀ ▶ + Capture) to record its substats",
                color = Color.White, fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 48.dp)
                    .background(PillBg, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

private val MatchGreen = Color(0xFF4ADE80)
private val MatchPill = Color(0xFF10763C)
private val HeroGold = Color(0xFFFFD54F)

/** Replace mode: temporary labels on the 5x2 picker, highlighting pieces of the active preset. */
@Composable
private fun ReplaceLayer(state: OverlayState, screenW: Int, screenH: Int) {
    val d = LocalDensity.current
    val calib = Repository.calibration
    val preset = Repository.selectedPreset
    val store = Repository.store
    val session = state.replace
    val g = calib.replaceGrid
    if (state.replaceTagsHidden) return
    Box(Modifier.fillMaxSize()) {
        // Summary banner, bottom-aligned just above the grid.
        Box(
            Modifier
                .offset { IntOffset((g.left * screenW).roundToInt(), (g.top * screenH).roundToInt() - 30.dp.roundToPx()) }
                .width(with(d) { (g.width * screenW).toDp() }).height(28.dp),
            contentAlignment = Alignment.BottomStart,
        ) {
            Text(
                ReplaceMatcher.summary(preset, session, store, state.replaceSlots.page * ReplaceMatcher.CELLS),
                color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.background(PillBg, RoundedCornerShape(8.dp)).padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
        // Tag of the piece currently equipped (top-left card), read automatically on open.
        state.replaceSlots.equipped?.let { eq ->
            val icon = ReplaceMatcher.equippedIcon(calib.replaceEquippedOcr, calib.replaceGrid, screenW.toFloat() / screenH)
            val hit = ReplaceMatcher.find(eq, preset, store) != null
            // Top-centre just inside the equipped icon, like the bottom-grid pills.
            Box(
                Modifier
                    .offset { IntOffset((icon.left * screenW).roundToInt(), (icon.top * screenH).roundToInt()) }
                    .size(with(d) { (icon.width * screenW).toDp() }, with(d) { (icon.height * screenH).toDp() }),
            ) {
                Text(
                    TagFormatter.compactTag(eq),
                    color = if (hit) Color.White else Color(0xFFB0B7C3),
                    fontSize = 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                    modifier = Modifier
                        .align(Alignment.TopCenter).padding(top = 2.dp)
                        .background(if (hit) MatchPill else Color(0xCC3A4150), RoundedCornerShape(6.dp))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                )
            }
        }
        for (i in 0 until ReplaceMatcher.CELLS) {
            val r = GridGeometry.cellRect(g, ReplaceMatcher.slotOf(i), rows = 2)
            val reading = session.readings[i]
            val piece = reading?.let { ReplaceMatcher.find(it, preset, store) }
            val dimmed = reading != null && preset != null && piece == null
            val shape = RoundedCornerShape(8.dp)
            Box(
                Modifier
                    .offset { IntOffset((r.left * screenW).roundToInt(), (r.top * screenH).roundToInt()) }
                    .size(with(d) { (r.width * screenW).toDp() }, with(d) { (r.height * screenH).toDp() })
                    .padding(2.dp)
                    .then(
                        when {
                            piece != null -> Modifier.border(2.dp, MatchGreen, shape)
                            i == session.active -> Modifier.border(2.dp, Amber, shape)
                            else -> Modifier
                        },
                    )
                    .then(if (dimmed) Modifier.background(Color(0x610E1117), shape) else Modifier),
            ) {
                if (reading != null) {
                    Text(
                        TagFormatter.compactTag(reading),
                        color = if (piece != null) Color.White else Color(0xFFB0B7C3),
                        fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        modifier = Modifier
                            .align(Alignment.TopCenter).padding(top = 2.dp)
                            .background(if (piece != null) MatchPill else Color(0xCC3A4150), RoundedCornerShape(6.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                }
                if (piece != null && piece.hero.isNotBlank()) {
                    Text(
                        piece.hero, color = HeroGold, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        modifier = Modifier
                            .align(Alignment.BottomStart).padding(2.dp)
                            .background(TagBg, RoundedCornerShape(6.dp))
                            .border(1.dp, TagBorder, RoundedCornerShape(6.dp))
                            .padding(horizontal = 3.dp, vertical = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Chip(
    text: String,
    color: Color = Color.White,
    bg: Color = Color(0x33FFFFFF),
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Text(
        text, color = color, fontSize = 12.sp, fontWeight = FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .background(bg, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}

/** Compact `‹ P1 ›` page stepper shared by Inv and Replace. */
@Composable
private fun Pager(page: Int, onPrev: () -> Unit, onNext: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Chip("‹", onClick = onPrev)
        Text(BoardKey.pageLabel(page), color = Color.White, fontSize = 12.sp, maxLines = 1, softWrap = false)
        Chip("›", onClick = onNext)
    }
}

@Composable
fun ControlPanel(
    state: OverlayState,
    onDrag: (Float, Float) -> Unit,
    onScan: () -> Unit,
    onReadOnce: () -> Unit,
    onConfirmUpdate: (Banner.Shifted) -> Unit,
    onCalibrate: () -> Unit,
    onStop: () -> Unit,
) {
    val board = Repository.activeBoard
    val gear = Repository.gear
    val replace = state.mode == PanelMode.REPLACE
    Column(
        Modifier.widthIn(max = 340.dp).background(PillBg, RoundedCornerShape(20.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.pointerInput(Unit) {
                detectDragGestures { change, drag -> change.consume(); onDrag(drag.x, drag.y) }
            },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("⠿", color = Color.Gray, fontSize = 16.sp)
            if (state.collapsed) {
                Chip("Show") { state.collapsed = false }
            } else {
                Chip((if (replace) Repository.selectedPreset?.let { "Preset: ${it.name}" } ?: "No preset" else PresetMatcher.label(Repository.selectedPreset, board, gear)) + " ▾", modifier = Modifier.weight(1f, fill = false)) {
                    state.presetListOpen = !state.presetListOpen; state.filterListOpen = false; state.accountListOpen = false
                }
                Chip("–") { state.collapsed = true; state.presetListOpen = false; state.filterListOpen = false; state.accountListOpen = false }
                Chip("✕", color = Color(0xFFFF8A80), onClick = onStop)
            }
        }
        if (state.collapsed) return@Column

        state.deckBoss?.let { boss ->
            val known = Repository.presets.any { it.name.equals(boss, ignoreCase = true) }
            Chip(if (known) "Use: $boss" else "+ Preset: $boss", bg = Emerald, color = Color.Black) {
                Repository.usePreset(boss); state.deckDone = boss; state.deckBoss = null
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip("Inv", bg = if (!replace) Amber else Color(0x33FFFFFF), color = if (!replace) Color.Black else Color.White) { state.switchMode(PanelMode.INV) }
            Chip("Replace", bg = if (replace) Amber else Color(0x33FFFFFF), color = if (replace) Color.Black else Color.White) { state.switchMode(PanelMode.REPLACE) }
            Chip(if (state.auto) "Auto ✓" else "Auto", bg = if (state.auto) Emerald else Color(0x33FFFFFF),
                color = if (state.auto) Color.Black else Color.White) {
                state.auto = !state.auto
                if (!state.auto) state.replaceSlots = state.replaceSlots.reveal()
            }
        }

        if (replace) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                com.souls.gear.core.GearClass.values().forEach { gc ->
                    val on = gc == state.replaceSlots.gearClass
                    Chip(gc.name, bg = if (on) Amber else Color(0x33FFFFFF), color = if (on) Color.Black else Color.White) {
                        state.replaceSlots = state.replaceSlots.selectClass(gc)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReplaceSlot.values().forEach { s ->
                    val on = s == state.replaceSlots.activeSlot
                    val has = state.replaceSlots.hasReadings(s)
                    Chip(
                        s.label + if (has && !on) " •" else "",
                        bg = if (on) Amber else Color(0x33FFFFFF),
                        color = if (on) Color.Black else if (has) Emerald else Color.White,
                    ) { state.replaceSlots = state.replaceSlots.selectSlot(s) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Chip(if (state.gridOn) "Grid ✓" else "Grid") { state.gridOn = !state.gridOn }
            if (replace) {
                Chip("Clear") { state.replaceSlots = state.replaceSlots.clearActive() }
            } else {
                Chip(if (Repository.allTags) "Tags ✓" else "Tags") { Repository.saveAllTags(!Repository.allTags) }
                Chip(if (state.mapping) "Map ✓" else "Map", bg = if (state.mapping) Amber else Color(0x33FFFFFF),
                    color = if (state.mapping) Color.Black else Color.White) { state.mapping = !state.mapping }
            }
            Chip("⚙") { onCalibrate() }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (!replace) {
                Chip(board.filter + " ▾") { state.filterListOpen = !state.filterListOpen; state.presetListOpen = false; state.accountListOpen = false }
                Pager(board.page, { Repository.stepPage(-1); state.onBoardSwitched() }) { Repository.stepPage(1); state.onBoardSwitched() }
            }
            if (Repository.accounts.size > 1) {
                Chip(Repository.activeAccount.name + " ▾", modifier = Modifier.weight(1f, fill = false)) {
                    state.accountListOpen = !state.accountListOpen; state.filterListOpen = false; state.presetListOpen = false
                }
            }
        }
        if (state.accountListOpen && Repository.accounts.size > 1) {
            Repository.accounts.forEach { a ->
                Chip(a.name, color = if (a.id == Repository.activeAccount.id) Emerald else Color.White) {
                    Repository.selectAccount(a.id); state.accountListOpen = false; state.onBoardSwitched()
                }
            }
        }
        if (state.filterListOpen) {
            Repository.store.filters.forEach { f ->
                Chip(f, color = if (f == board.filter) Emerald else Color.White) {
                    Repository.select(f, board.page); state.filterListOpen = false; state.onBoardSwitched()
                }
            }
        }

        if (state.presetListOpen) {
            if (Repository.presets.isEmpty()) {
                Text("No presets yet - create one in the app", color = Color.LightGray, fontSize = 12.sp)
            }
            Chip("No preset", color = if (Repository.selectedPresetId == null) Emerald else Color.White) {
                Repository.selectPreset(null); state.presetListOpen = false
            }
            Repository.presets.forEach { p ->
                Chip(p.name, color = if (p.id == Repository.selectedPresetId) Emerald else Color.White) {
                    Repository.selectPreset(p.id); state.presetListOpen = false
                }
            }
        }

        if (replace) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(state.replaceSlots.stepLabel, color = Color.White, fontSize = 12.sp)
                Chip("◄") { state.replaceSlots = state.replaceSlots.stepSlot(-1) }
                Chip("►") { state.replace = state.replace.step(1) }
                Pager(state.replaceSlots.page, { state.replaceSlots = state.replaceSlots.stepPage(-1) }) { state.replaceSlots = state.replaceSlots.stepPage(1) }
                if (!state.auto) Chip("Read", bg = Emerald, color = Color.Black) { onReadOnce() }
            }
        } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Cell ${state.selected.row + 1},${state.selected.col + 1}", color = Color.White, fontSize = 12.sp)
            Chip("◀") { state.selected = GridGeometry.next(state.selected, -1) }
            Chip("▶") { state.selected = GridGeometry.next(state.selected, 1) }
            Chip(
                when { state.busy -> "Reading…"; state.mapping -> "Capture"; else -> "Scan" },
                bg = Emerald, color = Color.Black,
            ) { if (!state.busy) onScan() }
        }

        when (val b = state.banner) {
            null -> {}
            is Banner.Info -> Banner(b.text, Color(0xFF37474F)) { state.banner = null }
            is Banner.Match -> Banner("✓ " + b.text, Color(0xFF1B5E20)) { state.banner = null }
            is Banner.Error -> Banner(b.text, Color(0xFFB71C1C)) { state.banner = null }
            is Banner.Shifted -> Column(
                Modifier.background(Color(0xFF8A5A00), RoundedCornerShape(10.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("⚠ Grid Shifted", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Expected ${b.expected}, saw ${b.seen}", color = Color.White, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("Update Map", color = Color.Black, bg = Amber) { onConfirmUpdate(b) }
                    Chip("Dismiss") { state.banner = null }
                }
            }
        }
    }
}

@Composable
private fun Banner(text: String, bg: Color, onDismiss: () -> Unit) {
    Text(
        text, color = Color.White, fontSize = 12.sp,
        modifier = Modifier.background(bg, RoundedCornerShape(10.dp)).clickable(onClick = onDismiss).padding(8.dp),
    )
}

/** Draggable / resizable calibration of the 5x4 grid bounds and the substat OCR box. */
@Composable
fun CalibrationScreen(screenW: Int, screenH: Int, replace: Boolean, onSave: (NRect, NRect, NRect) -> Unit, onCancel: () -> Unit) {
    val start = Repository.calibration
    val defaults = com.souls.gear.core.Calibration.DEFAULT
    val rows = if (replace) 2 else Slot.ROWS
    var grid by remember { mutableStateOf((if (replace) start.replaceGrid else start.grid).toPx(screenW, screenH)) }
    var ocr by remember { mutableStateOf((if (replace) start.replaceOcr else start.ocr).toPx(screenW, screenH)) }
    var eq by remember { mutableStateOf(start.replaceEquippedOcr.toPx(screenW, screenH)) }
    Box(Modifier.fillMaxSize().background(Color(0x66000000))) {
        EditableRect(if (replace) "Replace grid 5×2" else "Gear grid 5×4", Emerald, grid, screenW, screenH, grid = true, rows = rows) { grid = it }
        EditableRect(if (replace) "Candidate OCR box" else "Substat OCR box", Color(0xFF40C4FF), ocr, screenW, screenH, grid = false) { ocr = it }
        if (replace) EditableRect("Equipped OCR box", Color(0xFFFFB300), eq, screenW, screenH, grid = false) { eq = it }
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 52.dp)
                .background(PillBg, RoundedCornerShape(20.dp)).padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Chip("Save", color = Color.Black, bg = Emerald) { onSave(grid.toNorm(screenW, screenH), ocr.toNorm(screenW, screenH), eq.toNorm(screenW, screenH)) }
            Chip("Reset") {
                grid = (if (replace) defaults.replaceGrid else defaults.grid).toPx(screenW, screenH)
                ocr = (if (replace) defaults.replaceOcr else defaults.ocr).toPx(screenW, screenH)
                eq = defaults.replaceEquippedOcr.toPx(screenW, screenH)
            }
            Chip("Cancel", onClick = onCancel)
        }
    }
}

private data class PxRect(val l: Float, val t: Float, val r: Float, val b: Float)

private fun NRect.toPx(w: Int, h: Int) = PxRect(left * w, top * h, right * w, bottom * h)
private fun PxRect.toNorm(w: Int, h: Int) = NRect(l / w, t / h, r / w, b / h)

@Composable
private fun EditableRect(
    label: String, color: Color, rect: PxRect, screenW: Int, screenH: Int, grid: Boolean, rows: Int = Slot.ROWS, onChange: (PxRect) -> Unit,
) {
    val d = LocalDensity.current
    val minPx = 80f
    val cur by rememberUpdatedState(rect)
    val change by rememberUpdatedState(onChange)
    Box(
        Modifier
            .offset { IntOffset(rect.l.roundToInt(), rect.t.roundToInt()) }
            .size(with(d) { (rect.r - rect.l).toDp() }, with(d) { (rect.b - rect.t).toDp() })
            .border(BorderStroke(2.dp, color))
            .drawBehind {
                if (grid) {
                    for (i in 1 until Slot.COLS) drawLine(color.copy(alpha = 0.5f), Offset(size.width * i / Slot.COLS, 0f), Offset(size.width * i / Slot.COLS, size.height))
                    for (i in 1 until rows) drawLine(color.copy(alpha = 0.5f), Offset(0f, size.height * i / rows), Offset(size.width, size.height * i / rows))
                }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, drag ->
                    change.consume()
                    val w = cur.r - cur.l
                    val h = cur.b - cur.t
                    val nl = (cur.l + drag.x).coerceIn(0f, screenW - w)
                    val nt = (cur.t + drag.y).coerceIn(0f, screenH - h)
                    change(PxRect(nl, nt, nl + w, nt + h))
                }
            },
    ) {
        Text(label, color = color, fontSize = 12.sp, modifier = Modifier.padding(4.dp).background(Color(0xAA000000)))
        Box(
            Modifier.align(Alignment.BottomEnd).size(36.dp).background(color, RoundedCornerShape(topStart = 12.dp))
                .pointerInput(Unit) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        change(
                            cur.copy(
                                r = (cur.r + drag.x).coerceIn(cur.l + minPx, screenW.toFloat()),
                                b = (cur.b + drag.y).coerceIn(cur.t + minPx, screenH.toFloat()),
                            ),
                        )
                    }
                },
        )
    }
}
