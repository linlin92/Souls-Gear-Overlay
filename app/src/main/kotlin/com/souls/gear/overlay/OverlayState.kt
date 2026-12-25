package com.souls.gear.overlay

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.souls.gear.core.BoardKey
import com.souls.gear.core.GearItem
import com.souls.gear.core.Slot

sealed interface Banner {
    data class Info(val text: String) : Banner
    data class Match(val text: String) : Banner
    data class Error(val text: String) : Banner

    /** Needs explicit user confirmation before the map changes. */
    data class Shifted(val board: BoardKey, val slot: Slot, val expected: String, val seen: String, val pending: GearItem) : Banner
}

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
    var busy by mutableStateOf(false)
    var selected by mutableStateOf(Slot(0, 0))
    var banner by mutableStateOf<Banner?>(null)
    /** True once Android has stopped MediaProjection; the service must be restarted from the app. */
    var captureStopped by mutableStateOf(false)

    /** Filter / page / account changed: drop the stale cursor and banner. */
    fun onBoardSwitched() { selected = Slot(0, 0); banner = null }
}
