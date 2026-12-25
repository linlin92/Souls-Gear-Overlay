package com.souls.gear.overlay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.souls.gear.core.BoardKey
import com.souls.gear.core.GearItem
import com.souls.gear.core.ReplaceSession
import com.souls.gear.core.ReplaceSlots
import com.souls.gear.core.Slot

sealed interface Banner {
    data class Info(val text: String) : Banner
    data class Match(val text: String) : Banner
    data class Error(val text: String) : Banner

    /** Needs explicit user confirmation before the map changes. */
    data class Shifted(val board: BoardKey, val slot: Slot, val expected: String, val seen: String, val pending: GearItem) : Banner
}

enum class PanelMode { INV, REPLACE }

class OverlayState {
    var mapping by mutableStateOf(false)
    var collapsed by mutableStateOf(false)
    var presetListOpen by mutableStateOf(false)
    var filterListOpen by mutableStateOf(false)
    var accountListOpen by mutableStateOf(false)
    /** Temporarily false while a scan captures the screen. */
    var markersVisible by mutableStateOf(true)
    /** User Grid toggle. */
    var gridOn by mutableStateOf(true)
    var mode by mutableStateOf(PanelMode.INV)
    /** Replace mode: live OCR sweep of the candidate piece. */
    var auto by mutableStateOf(false)
    /** Boss preset name seen on "Deck Setup Information" (offered as a one-tap chip). */
    var deckBoss by mutableStateOf<String?>(null)
    /** Boss name already applied via the chip, so the chip doesn't reappear while the notice is on screen. */
    var deckDone: String? = null
    /** Replace mode: temporary labels on the 5x2 picker (never saved). */
    var replaceSlots by mutableStateOf(ReplaceSlots())
    /** Session of the active gear-type tab. */
    var replace: ReplaceSession
        get() = replaceSlots.session
        set(v) { replaceSlots = replaceSlots.withSession(v) }
    val replaceTagsHidden: Boolean get() = replaceSlots.tagsHidden
    /** True while the calibration screen is open (pauses the sweep). */
    var calibrating by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var selected by mutableStateOf(Slot(0, 0))
    var banner by mutableStateOf<Banner?>(null)
    /** True once Android has stopped MediaProjection; the service must be restarted from the app. */
    var captureStopped by mutableStateOf(false)

    /** Filter / page / account changed: drop the stale cursor and banner. */
    fun switchMode(m: PanelMode) {
        if (m == mode) return
        mode = m
        banner = null
        presetListOpen = false; filterListOpen = false; accountListOpen = false
        auto = m == PanelMode.REPLACE // Replace sweeps by default; Inventory Auto is opt-in
        if (m == PanelMode.REPLACE) replaceSlots = ReplaceSlots()
    }

    fun onBoardSwitched() { selected = Slot(0, 0); banner = null }
}
