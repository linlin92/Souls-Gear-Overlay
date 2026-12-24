package com.souls.gear.overlay

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.souls.gear.core.BoardKey
import com.souls.gear.core.DriftDetector
import com.souls.gear.core.DriftResult
import com.souls.gear.core.GearItem
import com.souls.gear.core.EquipType
import com.souls.gear.core.GridGeometry
import com.souls.gear.core.NRect
import com.souls.gear.core.Slot
import com.souls.gear.core.SubstatParser
import com.souls.gear.core.TagFormatter
import com.souls.gear.data.Repository
import com.souls.gear.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.launch

/** Hosts the floating overlay windows and the on-demand MediaProjection frame grab. */
class OverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val state = OverlayState()
    private val owner = ViewOwner()
    private lateinit var wm: WindowManager
    private var markers: ComposeView? = null
    private var panel: ComposeView? = null
    private var calibration: ComposeView? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var capturer: ScreenCapturer? = null
    private var ocr: OcrEngine? = null
    private var screenW = 0
    private var screenH = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_START -> {
                startForegroundWithType() // must be called promptly after startForegroundService
                val data = intent.getParcelableExtra<Intent>(EXTRA_DATA)
                if (capturer != null) return START_NOT_STICKY
                if (data == null) { stopSelf(); return START_NOT_STICKY }
                start(intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED), data)
            }
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun start(resultCode: Int, data: Intent) {
        Repository.init(this)
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val dm = DisplayMetrics().also { wm.defaultDisplay.getRealMetrics(it) }
        screenW = dm.widthPixels; screenH = dm.heightPixels

        // Android 14: the foreground service (type mediaProjection) must be running first.
        val projection = (getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager)
            .getMediaProjection(resultCode, data)
        capturer = ScreenCapturer(projection, screenW, screenH, dm.densityDpi) {
            state.captureStopped = true
            state.banner = Banner.Error(CAPTURE_STOPPED_MSG)
        }
        ocr = OcrEngine()

        owner.start()
        addMarkerWindow()
        addPanelWindow()
        // Auto-watch: runs only in Replace mode with Auto on; collectLatest cancels it on any change.
        scope.launch {
            snapshotFlow { state.mode == PanelMode.REPLACE && state.auto && !state.captureStopped && !state.calibrating }
                .distinctUntilChanged()
                .collectLatest { on -> if (on) while (true) { watchOnce(); delay(WATCH_INTERVAL_MS) } }
        }
    }

    /** One sweep: grab a frame, OCR only the candidate column, stamp the active slot, recycle everything. */
    private suspend fun watchOnce() {
        val frame = withContext(Dispatchers.Default) { capturer?.grab() } ?: return
        try {
            val text = ocr!!.read(frame, Repository.calibration.replaceOcr)
            state.replaceSlots = state.replaceSlots.poll(SubstatParser.parse(text))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // transient OCR failure: try again next tick
        } finally {
            frame.recycle()
        }
    }

    private fun readOnce() {
        if (state.captureStopped) { state.banner = Banner.Error(CAPTURE_STOPPED_MSG); return }
        state.replaceSlots = state.replaceSlots.reveal()
        scope.launch { watchOnce() }
    }

    private fun startForegroundWithType() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Overlay", NotificationManager.IMPORTANCE_LOW))
        fun pi(i: Intent) = PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            this, 1, Intent(this, OverlayService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        val n: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentTitle("Souls Gear Overlay running")
            .setContentIntent(pi(Intent(this, MainActivity::class.java)))
            .addAction(0, "Stop", stop)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(1, n)
        }
    }

    private fun params(touchable: Boolean, full: Boolean) = WindowManager.LayoutParams(
        if (full) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
        if (full) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            (if (touchable) WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE),
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (full) {
            // Start at physical (0,0) so the window matches MediaProjection pixels.
            if (Build.VERSION.SDK_INT >= 30) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
            } else {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun compose(content: @androidx.compose.runtime.Composable () -> Unit) = ComposeView(this).also {
        it.setViewTreeLifecycleOwner(owner)
        it.setViewTreeViewModelStoreOwner(owner)
        it.setViewTreeSavedStateRegistryOwner(owner)
        it.setContent { com.souls.gear.ui.AppFontScope(content) }
    }

    /** Full-screen, touch-through layer with tags / outlines / glow. */
    private fun addMarkerWindow() {
        markers = compose { MarkerLayer(state, screenW, screenH) }
        wm.addView(markers, params(touchable = false, full = true))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun addPanelWindow() {
        val p = params(touchable = true, full = false).apply {
            flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            x = 24; y = 80
        }
        panelParams = p
        val v = compose {
            ControlPanel(
                state = state,
                onDrag = { dx, dy -> p.x += dx.toInt(); p.y += dy.toInt(); wm.updateViewLayout(panel, p) },
                onScan = { scan(state.selected) },
                onReadOnce = ::readOnce,
                onConfirmUpdate = ::confirmUpdate,
                onCalibrate = ::openCalibration,
                onStop = ::stopSelf,
            )
        }
        // Best effort (unverified on device): outside taps may carry coordinates -> auto-pick the cell, then scan.
        v.setOnTouchListener { _, e ->
            val live = e.action == MotionEvent.ACTION_OUTSIDE && (e.rawX != 0f || e.rawY != 0f) && !state.collapsed && calibration == null
            if (live && state.mode == PanelMode.REPLACE) {
                // Picking a candidate in the game's 5x2 grid: follow it as the active session slot.
                GridGeometry.cellAt(Repository.calibration.replaceGrid, e.rawX / screenW, e.rawY / screenH, rows = 2)?.let { s ->
                    state.replace = state.replace.select(s.row * Slot.COLS + s.col)
                }
            } else if (live && state.mapping) {
                GridGeometry.cellAt(Repository.calibration.grid, e.rawX / screenW, e.rawY / screenH)?.let { slot ->
                    state.selected = slot
                    scope.launch { delay(PANE_OPEN_DELAY_MS); scan(slot) }
                }
            }
            false
        }
        panel = v
        wm.addView(v, p)
    }

    private fun scan(slot: com.souls.gear.core.Slot) {
        if (state.captureStopped) { state.banner = Banner.Error(CAPTURE_STOPPED_MSG); return }
        if (state.busy) return
        val board = Repository.activeBoard // a scan only ever touches the board it started on
        state.busy = true
        scope.launch {
            try {
                // Hide our own tags so they don't pollute the OCR frame, then let a fresh frame arrive.
                state.markersVisible = false
                delay(HIDE_SETTLE_MS)
                val frame = capturer?.grab()
                state.markersVisible = true
                if (frame == null) { state.banner = Banner.Error("No frame captured yet - try again"); return@launch }
                val box = Repository.calibration.ocr
                val text = ocr!!.read(frame, box)
                // Popup subtitle ("Agility Weapon") sits above the OCR box; a miss is non-fatal.
                val header = runCatching {
                    ocr!!.read(frame, NRect(0.15f, (box.top - 0.30f).coerceAtLeast(0.05f), 0.95f, box.top))
                }.getOrDefault("")
                frame.recycle()
                handleScan(board, slot, text, SubstatParser.parseEquipType(header))
            } catch (e: Exception) {
                state.banner = Banner.Error("Scan failed: ${e.message}")
            } finally {
                state.markersVisible = true
                state.busy = false
            }
        }
    }

    private fun handleScan(board: BoardKey, slot: com.souls.gear.core.Slot, text: String, equipType: EquipType? = null) {
        val seen = SubstatParser.parse(text)
        if (seen.isEmpty()) {
            val snip = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" / ").take(80)
            state.banner = Banner.Error(
                if (snip.isEmpty()) "Couldn't read substats (blank crop) - check the OCR box in ⚙"
                else "Couldn't read substats (saw: $snip)",
            )
            return
        }
        val now = System.currentTimeMillis()
        val existing = Repository.store.gearOn(board)[slot]
        val fresh = GearItem(
            slot = slot,
            equipType = equipType ?: existing?.equipType,
            refine = SubstatParser.parseRefine(text) ?: existing?.refine,
            substats = seen,
            tag = TagFormatter.compactTag(seen),
            verifiedAt = now,
            customTag = existing?.customTag,
        )
        val where = "(${slot.row + 1},${slot.col + 1})"
        if (existing == null) {
            Repository.putGear(board, fresh)
            state.banner = Banner.Match("Mapped $where ${fresh.label}")
            if (state.mapping) state.selected = GridGeometry.next(slot)
            return
        }
        when (val r = DriftDetector.check(existing.substats, seen)) {
            DriftResult.Match -> {
                Repository.putGear(board, existing.copy(verifiedAt = now))
                state.banner = Banner.Match("Match $where ${existing.label}")
                if (state.mapping) state.selected = GridGeometry.next(slot)
            }
            DriftResult.Unreadable -> state.banner = Banner.Error("Too little text read - try again")
            is DriftResult.Shifted -> state.banner = Banner.Shifted(board, slot, r.expected, r.seen, fresh)
        }
    }

    private fun confirmUpdate(b: Banner.Shifted) {
        Repository.putGear(b.board, b.pending)
        state.banner = Banner.Match("Map updated (${b.slot.row + 1},${b.slot.col + 1}) ${b.pending.label}")
    }

    private fun openCalibration() {
        if (calibration != null) return
        val replace = state.mode == PanelMode.REPLACE
        val v = compose {
            CalibrationScreen(
                screenW, screenH, replace,
                onSave = { g: NRect, o: NRect ->
                    val c = Repository.calibration
                    Repository.saveCalibration(if (replace) c.copy(replaceGrid = g, replaceOcr = o) else c.copy(grid = g, ocr = o))
                    closeCalibration()
                },
                onCancel = ::closeCalibration,
            )
        }
        calibration = v
        state.calibrating = true
        setOverlaysVisible(false)
        wm.addView(v, params(touchable = true, full = true))
    }

    private fun closeCalibration() {
        calibration?.let { runCatching { wm.removeView(it) } }
        calibration = null
        state.calibrating = false
        setOverlaysVisible(true)
    }

    private fun setOverlaysVisible(visible: Boolean) {
        val vis = if (visible) View.VISIBLE else View.GONE
        panel?.visibility = vis
        markers?.visibility = vis
    }

    override fun onDestroy() {
        scope.cancel()
        closeCalibration()
        listOf(markers, panel).forEach { v -> v?.let { runCatching { wm.removeView(it) } } }
        markers = null; panel = null
        capturer?.release(); capturer = null
        ocr?.close(); ocr = null
        owner.stop()
        super.onDestroy()
    }

    /** Minimal lifecycle/saved-state/viewmodel owner so ComposeView works outside an Activity. */
    private class ViewOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val viewModelStore = ViewModelStore()
        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = saved.savedStateRegistry

        fun start() {
            saved.performAttach(); saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun stop() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    companion object {
        private const val CHANNEL = "overlay"
        private const val ACTION_START = "com.souls.gear.START"
        private const val ACTION_STOP = "com.souls.gear.STOP"
        private const val EXTRA_RESULT_CODE = "resultCode"
        private const val EXTRA_DATA = "data"
        private const val CAPTURE_STOPPED_MSG = "Screen capture stopped by Android — restart overlay from the app"
        private const val HIDE_SETTLE_MS = 250L
        private const val PANE_OPEN_DELAY_MS = 700L
        private const val WATCH_INTERVAL_MS = 600L

        fun start(context: Context, resultCode: Int, data: Intent) {
            context.startForegroundService(
                Intent(context, OverlayService::class.java)
                    .setAction(ACTION_START).putExtra(EXTRA_RESULT_CODE, resultCode).putExtra(EXTRA_DATA, data),
            )
        }

        fun stop(context: Context) {
            context.startService(Intent(context, OverlayService::class.java).setAction(ACTION_STOP))
        }
    }
}
