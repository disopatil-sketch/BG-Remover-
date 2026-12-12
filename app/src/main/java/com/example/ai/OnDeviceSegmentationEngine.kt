package com.example.ai

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.Log
import com.example.editor.BitmapEngine
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.FloatBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val TAG = "OnDeviceSegmentation"

enum class LiveBgType {
    TRANSPARENT_GRID,
    BLUR,
    SOLID_COLOR,
    PRESET_IMAGE,
    CUSTOM_IMAGE
}

data class SegmentationOutcome(
    val sourceBitmap: Bitmap,
    val alphaMask: FloatArray,
    val engineUsed: String,
    val foregroundCoverage: Float
)

class OnDeviceSegmentationEngine {

    private val subjectSegmenter by lazy {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
        SubjectSegmentation.getClient(options)
    }

    private val selfieSegmenter by lazy {
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        Segmentation.getClient(options)
    }

    /**
     * Removes background on-device using ML Kit Subject Segmentation (people, objects, animals, products),
     * falling back to bundled Selfie Segmentation and border-contrast saliency matte if needed.
     *
     * Runs ML Kit inference at an optimal working size (<= 1440px) while preserving the exact input
     * [bitmap] resolution for multi-scale RGB-Guided hair/face matting so no unwanted resizing occurs.
     */
    suspend fun segmentPhoto(bitmap: Bitmap): SegmentationOutcome = withContext(Dispatchers.Default) {
        val inferenceBmp = BitmapEngine.downscaleIfNeeded(bitmap, 1440)
        val input = InputImage.fromBitmap(inferenceBmp, 0)

        // 1. Primary: ML Kit Subject Segmentation (general subjects: people, products, pets, objects)
        val subjectMask = runCatching {
            val result = subjectSegmenter.process(input).awaitTask()
            result.foregroundConfidenceMask?.let { buffer ->
                val raw = floatBufferToArray(buffer, inferenceBmp.width * inferenceBmp.height)
                if (inferenceBmp.width == bitmap.width && inferenceBmp.height == bitmap.height) {
                    raw
                } else {
                    AlphaMattingRefiner.bilinearScaleMask(raw, inferenceBmp.width, inferenceBmp.height, bitmap.width, bitmap.height)
                }
            }
        }.onFailure { e ->
            Log.w(TAG, "SubjectSegmentation unavailable/failed, trying SelfieSegmentation", e)
        }.getOrNull()

        if (subjectMask != null) {
            val coverage = computeCoverage(subjectMask)
            if (coverage in 0.02f..0.97f) {
                val refined = AlphaMattingRefiner.refineMask(bitmap, subjectMask)
                return@withContext SegmentationOutcome(
                    sourceBitmap = bitmap,
                    alphaMask = refined,
                    engineUsed = "ML Kit Subject AI + 4K Guided Matte",
                    foregroundCoverage = computeCoverage(refined)
                )
            }
        }

        // 2. Secondary: Bundled ML Kit Selfie Segmentation (always bundled offline in APK)
        val selfieMask = runCatching {
            val mask = selfieSegmenter.process(input).awaitTask()
            byteBufferMaskToScaledArray(mask.buffer, mask.width, mask.height, bitmap.width, bitmap.height)
        }.onFailure { e ->
            Log.w(TAG, "SelfieSegmentation failed", e)
        }.getOrNull()

        if (selfieMask != null) {
            val coverage = computeCoverage(selfieMask)
            if (coverage in 0.02f..0.97f) {
                val refined = AlphaMattingRefiner.refineMask(bitmap, selfieMask)
                return@withContext SegmentationOutcome(
                    sourceBitmap = bitmap,
                    alphaMask = refined,
                    engineUsed = "ML Kit Portrait AI + 4K Guided Matte",
                    foregroundCoverage = computeCoverage(refined)
                )
            }
        }

        // 3. Object/Product Border-Saliency Flood-Fill Fallback (works offline for products/objects without Play Services download)
        val saliencySmall = computeBorderSaliencyMask(inferenceBmp)
        val saliencyMask = if (inferenceBmp.width == bitmap.width && inferenceBmp.height == bitmap.height) {
            saliencySmall
        } else {
            AlphaMattingRefiner.bilinearScaleMask(saliencySmall, inferenceBmp.width, inferenceBmp.height, bitmap.width, bitmap.height)
        }
        val refined = AlphaMattingRefiner.refineMask(bitmap, saliencyMask)
        SegmentationOutcome(
            sourceBitmap = bitmap,
            alphaMask = refined,
            engineUsed = "Edge Saliency Matte",
            foregroundCoverage = computeCoverage(refined)
        )
    }

    private fun computeCoverage(mask: FloatArray): Float {
        if (mask.isEmpty()) return 0f
        var fg = 0
        for (v in mask) {
            if (v > 0.45f) fg++
        }
        return fg.toFloat() / mask.size.toFloat()
    }

    /**
     * Border-seeded BFS color-distance background segmentation for isolated products/objects.
     */
    private fun computeBorderSaliencyMask(bitmap: Bitmap): FloatArray {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        val isBg = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        fun seed(idx: Int) {
            if (!isBg[idx]) {
                isBg[idx] = true
                queue[tail++] = idx
            }
        }

        for (x in 0 until w) {
            seed(x)
            seed((h - 1) * w + x)
        }
        for (y in 0 until h) {
            seed(y * w)
            seed(y * w + (w - 1))
        }

        val threshold = 48
        while (head < tail) {
            val cur = queue[head++]
            val cx = cur % w
            val cy = cur / w
            val c = pixels[cur]
            val cr = (c shr 16) and 0xFF
            val cg = (c shr 8) and 0xFF
            val cb = c and 0xFF

            fun checkNeighbor(nx: Int, ny: Int) {
                val nIdx = ny * w + nx
                if (isBg[nIdx]) return
                val nc = pixels[nIdx]
                val dr = abs(((nc shr 16) and 0xFF) - cr)
                val dg = abs(((nc shr 8) and 0xFF) - cg)
                val db = abs((nc and 0xFF) - cb)
                if (dr + dg + db < threshold) {
                    isBg[nIdx] = true
                    queue[tail++] = nIdx
                }
            }

            if (cx > 0) checkNeighbor(cx - 1, cy)
            if (cx + 1 < w) checkNeighbor(cx + 1, cy)
            if (cy > 0) checkNeighbor(cx, cy - 1)
            if (cy + 1 < h) checkNeighbor(cx, cy + 1)
        }

        val mask = FloatArray(w * h) { i -> if (isBg[i]) 0f else 1f }
        // If border flood-fill consumed almost everything or almost nothing, keep center-weighted oval
        val cov = computeCoverage(mask)
        if (cov < 0.04f || cov > 0.96f) {
            val cx = w * 0.5f
            val cy = h * 0.5f
            val rx = w * 0.34f
            val ry = h * 0.36f
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val d = ((x - cx) / rx) * ((x - cx) / rx) + ((y - cy) / ry) * ((y - cy) / ry)
                    mask[y * w + x] = (1f - ((d - 0.8f) * 2.5f)).coerceIn(0f, 1f)
                }
            }
        }
        return mask
    }

    private fun floatBufferToArray(buffer: FloatBuffer, expectedSize: Int): FloatArray {
        buffer.rewind()
        val count = min(buffer.remaining(), expectedSize)
        val arr = FloatArray(expectedSize)
        for (i in 0 until count) {
            arr[i] = buffer.get()
        }
        return arr
    }

    fun close() {
        runCatching { subjectSegmenter.close() }
        runCatching { selfieSegmenter.close() }
    }
}

/**
 * Real-time STREAM_MODE ML Kit segmenter for Live Video Camera & Imported Video Frames.
 */
class LiveVideoSegmenter {
    private val options = SelfieSegmenterOptions.Builder()
        .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
        .enableRawSizeMask()
        .build()

    private val segmenter = Segmentation.getClient(options)
    private var previousMask: FloatArray? = null
    private var cachedBgKey: String? = null
    private var cachedBgScaled: Bitmap? = null

    suspend fun processFrame(
        frame: Bitmap,
        bgType: LiveBgType,
        solidColor: Int,
        bgImage: Bitmap?,
        bgKey: String,
        blurRadius: Int
    ): Bitmap = withContext(Dispatchers.Default) {
        val input = InputImage.fromBitmap(frame, 0)
        val mask = runCatching {
            val result = segmenter.process(input).awaitTask()
            val raw = byteBufferMaskToScaledArray(
                result.buffer,
                result.width,
                result.height,
                frame.width,
                frame.height
            )
            smoothTemporal(raw)
        }.getOrNull()

        if (mask == null) {
            return@withContext frame
        }

        val w = frame.width
        val h = frame.height
        val fgPixels = IntArray(w * h)
        frame.getPixels(fgPixels, 0, w, 0, 0, w, h)

        val bgPixels: IntArray? = when (bgType) {
            LiveBgType.TRANSPARENT_GRID -> null
            LiveBgType.SOLID_COLOR -> null
            LiveBgType.BLUR -> {
                val blurred = BitmapEngine.fastBlur(frame, blurRadius.coerceIn(6, 28))
                IntArray(w * h).also { blurred.getPixels(it, 0, w, 0, 0, w, h) }
            }
            LiveBgType.PRESET_IMAGE,
            LiveBgType.CUSTOM_IMAGE -> {
                if (bgImage != null) {
                    val key = "${bgKey}_${w}x${h}"
                    val scaled = if (cachedBgKey == key && cachedBgScaled != null) {
                        cachedBgScaled!!
                    } else {
                        BitmapEngine.centerCropBitmap(bgImage, w, h).also {
                            cachedBgKey = key
                            cachedBgScaled = it
                        }
                    }
                    IntArray(w * h).also { scaled.getPixels(it, 0, w, 0, 0, w, h) }
                } else null
            }
        }

        val outPixels = IntArray(w * h)
        val bgR = (solidColor shr 16) and 0xFF
        val bgG = (solidColor shr 8) and 0xFF
        val bgB = solidColor and 0xFF

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val i = row + x
                val alpha = ((mask[i] - 0.18f) / 0.62f).coerceIn(0f, 1f)
                val fg = fgPixels[i]
                val fr = (fg shr 16) and 0xFF
                val fgG = (fg shr 8) and 0xFF
                val fb = fg and 0xFF

                val (br, bgCol, bb) = when {
                    bgType == LiveBgType.TRANSPARENT_GRID -> {
                        val checker = ((x / 18) + (y / 18)) % 2 == 0
                        if (checker) Triple(236, 232, 248) else Triple(208, 198, 232)
                    }
                    bgPixels != null -> {
                        val b = bgPixels[i]
                        Triple((b shr 16) and 0xFF, (b shr 8) and 0xFF, b and 0xFF)
                    }
                    else -> Triple(bgR, bgG, bgB)
                }

                val r = (fr * alpha + br * (1f - alpha)).roundToInt().coerceIn(0, 255)
                val g = (fgG * alpha + bgCol * (1f - alpha)).roundToInt().coerceIn(0, 255)
                val b = (fb * alpha + bb * (1f - alpha)).roundToInt().coerceIn(0, 255)
                outPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }

        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun smoothTemporal(current: FloatArray): FloatArray {
        val prev = previousMask
        if (prev == null || prev.size != current.size) {
            previousMask = current
            return current
        }
        val blended = FloatArray(current.size) { i ->
            prev[i] * 0.35f + current[i] * 0.65f
        }
        previousMask = blended
        return blended
    }

    fun close() {
        runCatching { segmenter.close() }
    }
}

private fun byteBufferMaskToScaledArray(
    buffer: ByteBuffer,
    maskW: Int,
    maskH: Int,
    targetW: Int,
    targetH: Int
): FloatArray {
    buffer.rewind()
    val raw = FloatArray(maskW * maskH)
    for (i in raw.indices) {
        if (buffer.remaining() >= 4) {
            raw[i] = buffer.float
        }
    }
    if (maskW == targetW && maskH == targetH) return raw

    val out = FloatArray(targetW * targetH)
    val scaleX = maskW.toFloat() / targetW.toFloat()
    val scaleY = maskH.toFloat() / targetH.toFloat()
    for (y in 0 until targetH) {
        val sy = (y * scaleY).coerceIn(0f, (maskH - 1).toFloat())
        val y0 = sy.toInt()
        val y1 = min(y0 + 1, maskH - 1)
        val fy = sy - y0
        for (x in 0 until targetW) {
            val sx = (x * scaleX).coerceIn(0f, (maskW - 1).toFloat())
            val x0 = sx.toInt()
            val x1 = min(x0 + 1, maskW - 1)
            val fx = sx - x0

            val v00 = raw[y0 * maskW + x0]
            val v10 = raw[y0 * maskW + x1]
            val v01 = raw[y1 * maskW + x0]
            val v11 = raw[y1 * maskW + x1]

            val top = v00 + (v10 - v00) * fx
            val bot = v01 + (v11 - v01) * fx
            out[y * targetW + x] = top + (bot - top) * fy
        }
    }
    return out
}

suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { e ->
        if (cont.isActive) cont.resumeWithException(e)
    }
}
