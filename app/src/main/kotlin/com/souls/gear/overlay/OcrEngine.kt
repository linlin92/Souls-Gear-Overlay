package com.souls.gear.overlay

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.souls.gear.core.LineAssembler
import com.souls.gear.core.NRect
import com.souls.gear.core.OcrLine
import com.souls.gear.core.OrangeFilter
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** On-device ML Kit OCR (bundled model; no network). */
class OcrEngine {
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun read(frame: Bitmap, region: NRect, orangeOnly: Boolean = false): String {
        val x = (region.left * frame.width).toInt().coerceIn(0, frame.width - 1)
        val y = (region.top * frame.height).toInt().coerceIn(0, frame.height - 1)
        val w = (region.width * frame.width).toInt().coerceIn(1, frame.width - x)
        val h = (region.height * frame.height).toInt().coerceIn(1, frame.height - y)
        val raw = Bitmap.createBitmap(frame, x, y, w, h)
        val crop = if (!orangeOnly) raw else try {
            val px = IntArray(w * h).also { raw.getPixels(it, 0, w, 0, 0, w, h) }
            Bitmap.createBitmap(OrangeFilter.mask(px, w), w, h, Bitmap.Config.ARGB_8888)
        } finally {
            raw.recycle()
        }
        return try {
            suspendCancellableCoroutine { cont ->
                recognizer.process(InputImage.fromBitmap(crop, 0))
                    .addOnSuccessListener { res ->
                        val lines = res.textBlocks.flatMap { it.lines }.mapNotNull { l ->
                            l.boundingBox?.let { OcrLine(l.text, it.left, it.top, it.bottom) }
                        }
                        cont.resume(LineAssembler.assemble(lines))
                    }
                    .addOnFailureListener { cont.resumeWithException(it) }
            }
        } finally {
            crop.recycle()
        }
    }

    fun close() = recognizer.close()
}
