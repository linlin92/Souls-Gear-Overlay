package com.souls.gear.overlay

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper

/**
 * Holds MediaProjection's (Android 14 allows one) virtual display, but only retains the newest
 * frame reference and converts it to a Bitmap on demand. Nothing is recorded or saved.
 */
class ScreenCapturer(private val projection: MediaProjection, val width: Int, val height: Int, dpi: Int,
    private val onStopped: () -> Unit = {},
) {
    private val thread = HandlerThread("capture").apply { start() }
    private val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 3)
    private val display: VirtualDisplay
    private var latest: Image? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val stopCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            release()
            mainHandler.post(onStopped)
        }
    }

    init {
        projection.registerCallback(stopCallback, Handler(thread.looper))
        reader.setOnImageAvailableListener({ r ->
            val img = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            synchronized(this) { latest?.close(); latest = img }
        }, Handler(thread.looper))
        display = projection.createVirtualDisplay(
            "souls-gear-capture", width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, null,
        )
    }

    /** Newest frame as a Bitmap, or null if none has been produced yet. */
    @Synchronized
    fun grab(): Bitmap? {
        val img = latest ?: return null
        val plane = img.planes[0]
        val rowPixels = plane.rowStride / plane.pixelStride
        val full = Bitmap.createBitmap(rowPixels, img.height, Bitmap.Config.ARGB_8888)
        plane.buffer.rewind()
        full.copyPixelsFromBuffer(plane.buffer)
        return if (rowPixels == img.width) full else Bitmap.createBitmap(full, 0, 0, img.width, img.height).also { full.recycle() }
    }

    @Synchronized
    fun release() {
        runCatching { display.release() }
        latest?.close(); latest = null
        runCatching { reader.close() }
        runCatching { projection.unregisterCallback(stopCallback) }
        runCatching { projection.stop() }
        thread.quitSafely()
    }
}
