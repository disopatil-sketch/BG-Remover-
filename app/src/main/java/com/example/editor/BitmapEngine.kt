package com.example.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    SQUARE("1:1", 1f),
    INSTAGRAM("4:5", 4f / 5f),
    PORTRAIT("3:4", 3f / 4f),
    YOUTUBE("16:9", 16f / 9f),
    PASSPORT("Passport", 35f / 45f)
}

enum class BackgroundMode {
    TRANSPARENT,
    SOLID_COLOR,
    GRADIENT,
    BLUR_ORIGINAL,
    PRESET_TEMPLATE,
    CUSTOM_IMAGE,
    AI_GENERATED
}

data class EditorAdjustments(
    val brightness: Float = 0f,      // -100f .. 100f
    val contrast: Float = 1f,        // 0.5f .. 1.8f
    val saturation: Float = 1f,      // 0f .. 2f
    val sharpness: Float = 0f,       // 0f .. 1f
    val rotationSteps: Int = 0,      // 0, 1, 2, 3 (90 deg steps)
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE,
    val shadowEnabled: Boolean = false,
    val shadowOpacity: Float = 0.45f,
    val shadowRadius: Float = 18f,
    val outlineEnabled: Boolean = false,
    val outlineColor: Int = Color.WHITE,
    val outlineWidth: Float = 10f,
    val borderEnabled: Boolean = false,
    val borderColor: Int = 0xFF6D28D9.toInt(),
    val borderWidth: Float = 16f,
    val bgBlurRadius: Int = 18
)

object BitmapEngine {

    /** True 4K maximum dimension (supports 3840x2160 UHD 4K and 4096x3072 DCI/camera 4K). */
    const val MAX_4K_DIM = 4096

    /** Responsive interactive working dimension for 60fps brush editing & undo history. */
    const val EDITOR_WORKING_MAX_DIM = 1600

    /**
     * Reads the oriented pixel dimensions (width x height) of an image URI without allocating pixel memory.
     */
    fun readOrientedDimensions(context: Context, uri: Uri): Pair<Int, Int>? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val rawW = boundsOpts.outWidth
            val rawH = boundsOpts.outHeight
            if (rawW <= 0 || rawH <= 0) return null
            val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
            val swapped = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
                orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
                orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
                orientation == ExifInterface.ORIENTATION_TRANSVERSE
            if (swapped) rawH to rawW else rawW to rawH
        }.getOrNull()
    }

    fun loadBitmapFromUri(context: Context, uri: Uri, maxDim: Int = MAX_4K_DIM): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, boundsOpts)
            }
            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, decodeOpts)
            } ?: return null

            val orientation = context.contentResolver.openInputStream(uri)?.use { input ->
                ExifInterface(input).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL

            val rotated = applyExifOrientation(raw, orientation)
            downscaleIfNeeded(rotated, maxDim)
        }.getOrNull()
    }

    fun loadBitmapFromPath(path: String, maxDim: Int = MAX_4K_DIM): Bitmap? {
        return runCatching {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, boundsOpts)
            val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxDim)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
                inScaled = false
            }
            val raw = BitmapFactory.decodeFile(path, opts) ?: return null
            val orientation = runCatching {
                ExifInterface(path).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            val rotated = applyExifOrientation(raw, orientation)
            downscaleIfNeeded(rotated, maxDim)
        }.getOrNull()
    }

    fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest.toFloat()
        val nw = (w * scale).roundToInt().coerceAtLeast(1)
        val nh = (h * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var inSampleSize = 1
        while ((width / (inSampleSize * 2)) >= maxDim || (height / (inSampleSize * 2)) >= maxDim) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    /**
     * Applies an alpha mask (values 0f..1f) onto source bitmap with smooth edge matting
     * and foreground color decontamination to eliminate background color halos on hair and edges.
     */
    fun applyAlphaMask(
        source: Bitmap,
        alphaMask: FloatArray,
        decontaminateEdges: Boolean = true
    ): Bitmap {
        if (decontaminateEdges) {
            return com.example.ai.AlphaMattingRefiner.applyDecontaminatedAlphaMask(source, alphaMask)
        }
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val count = min(pixels.size, alphaMask.size)
        for (i in 0 until count) {
            val a = (alphaMask[i].coerceIn(0f, 1f) * 255f).roundToInt()
            val c = pixels[i]
            pixels[i] = if (a == 0) 0 else (a shl 24) or (c and 0x00FFFFFF)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Extracts normalized alpha mask (0f..1f) from an ARGB_8888 cutout bitmap.
     */
    fun extractAlphaMask(cutout: Bitmap): FloatArray {
        val w = cutout.width
        val h = cutout.height
        val pixels = IntArray(w * h)
        cutout.getPixels(pixels, 0, w, 0, 0, w, h)
        return FloatArray(w * h) { i -> ((pixels[i] ushr 24) and 0xFF) / 255f }
    }

    /**
     * Softens jagged binary edges while keeping interior foreground crisp (hair/edge preservation).
     */
    fun featherAlphaMask(mask: FloatArray, width: Int, height: Int): FloatArray {
        val out = mask.copyOf()
        for (y in 1 until height - 1) {
            val row = y * width
            for (x in 1 until width - 1) {
                val idx = row + x
                val center = mask[idx]
                if (center in 0.02f..0.98f) {
                    val avg = (
                        mask[idx - 1] + mask[idx + 1] +
                            mask[idx - width] + mask[idx + width] +
                            center * 2f
                        ) / 6f
                    out[idx] = avg
                }
            }
        }
        return out
    }

    /**
     * Paints a manual Erase (targetAlpha = 0f) or Restore (targetAlpha = 1f) brush stroke into the mask.
     */
    fun applyBrushStroke(
        mask: FloatArray,
        width: Int,
        height: Int,
        centerX: Float,
        centerY: Float,
        radiusPx: Float,
        erase: Boolean,
        hardness: Float = 0.72f
    ) {
        val r = radiusPx.coerceAtLeast(2f)
        val minX = max(0, (centerX - r).toInt())
        val maxX = min(width - 1, (centerX + r).toInt())
        val minY = max(0, (centerY - r).toInt())
        val maxY = min(height - 1, (centerY + r).toInt())
        val target = if (erase) 0f else 1f

        for (y in minY..maxY) {
            val dy = y - centerY
            val row = y * width
            for (x in minX..maxX) {
                val dx = x - centerX
                val dist = hypot(dx, dy)
                if (dist <= r) {
                    val norm = dist / r
                    val strength = if (norm <= hardness) {
                        1f
                    } else {
                        1f - ((norm - hardness) / (1f - hardness).coerceAtLeast(0.01f))
                    }.coerceIn(0f, 1f)
                    val idx = row + x
                    val cur = mask[idx]
                    mask[idx] = if (erase) {
                        min(cur, 1f - strength)
                    } else {
                        max(cur, cur + (target - cur) * strength)
                    }
                }
            }
        }
    }

    /**
     * Fast high-quality box/downscale blur compatible with all API levels (24+).
     */
    fun fastBlur(source: Bitmap, radius: Int): Bitmap {
        if (radius <= 1) return source.copy(Bitmap.Config.ARGB_8888, false)
        val scale = (1f / (1f + radius * 0.14f)).coerceIn(0.12f, 0.7f)
        val smallW = (source.width * scale).roundToInt().coerceAtLeast(16)
        val smallH = (source.height * scale).roundToInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, smallW, smallH, true)

        val pixels = IntArray(smallW * smallH)
        small.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        val temp = IntArray(pixels.size)
        val passes = 2
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until smallH) {
                val row = y * smallW
                for (x in 0 until smallW) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    var count = 0
                    for (dx in -2..2) {
                        val nx = (x + dx).coerceIn(0, smallW - 1)
                        val c = pixels[row + nx]
                        rSum += (c shr 16) and 0xFF
                        gSum += (c shr 8) and 0xFF
                        bSum += c and 0xFF
                        count++
                    }
                    temp[row + x] = (0xFF shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
                }
            }
            // Vertical pass
            for (y in 0 until smallH) {
                for (x in 0 until smallW) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    var count = 0
                    for (dy in -2..2) {
                        val ny = (y + dy).coerceIn(0, smallH - 1)
                        val c = temp[ny * smallW + x]
                        rSum += (c shr 16) and 0xFF
                        gSum += (c shr 8) and 0xFF
                        bSum += c and 0xFF
                        count++
                    }
                    pixels[y * smallW + x] = (0xFF shl 24) or ((rSum / count) shl 16) or ((gSum / count) shl 8) or (bSum / count)
                }
            }
        }
        val blurredSmall = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        }
        return Bitmap.createScaledBitmap(blurredSmall, source.width, source.height, true)
    }

    /**
     * Composites the foreground subject (with adjustments, shadow, outline, transform) over the selected background.
     */
    fun composeFinalBitmap(
        source: Bitmap,
        alphaMask: FloatArray,
        bgMode: BackgroundMode,
        bgBitmap: Bitmap?,
        solidColor: Int,
        gradientColors: Pair<Int, Int>,
        adjustments: EditorAdjustments
    ): Bitmap {
        val rawCutout = applyAlphaMask(source, alphaMask)
        val adjustedSubject = applyColorAdjustments(rawCutout, adjustments)

        val w = adjustedSubject.width
        val h = adjustedSubject.height

        val baseComposite = if (
            bgMode == BackgroundMode.TRANSPARENT &&
            !adjustments.shadowEnabled &&
            !adjustments.outlineEnabled
        ) {
            adjustedSubject.also { it.setHasAlpha(true) }
        } else {
            val composite = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setHasAlpha(bgMode == BackgroundMode.TRANSPARENT)
            }
            val canvas = Canvas(composite)

            // 2. Draw background if not transparent
            when (bgMode) {
                BackgroundMode.TRANSPARENT -> Unit
                BackgroundMode.SOLID_COLOR -> {
                    canvas.drawColor(solidColor)
                }
                BackgroundMode.GRADIENT -> {
                    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        shader = android.graphics.LinearGradient(
                            0f, 0f, w.toFloat(), h.toFloat(),
                            gradientColors.first, gradientColors.second,
                            android.graphics.Shader.TileMode.CLAMP
                        )
                    }
                    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p)
                }
                BackgroundMode.BLUR_ORIGINAL -> {
                    val blurred = fastBlur(source, adjustments.bgBlurRadius)
                    canvas.drawBitmap(blurred, 0f, 0f, null)
                }
                BackgroundMode.PRESET_TEMPLATE,
                BackgroundMode.CUSTOM_IMAGE,
                BackgroundMode.AI_GENERATED -> {
                    if (bgBitmap != null) {
                        val scaledBg = centerCropBitmap(bgBitmap, w, h)
                        canvas.drawBitmap(scaledBg, 0f, 0f, null)
                    } else {
                        canvas.drawColor(solidColor)
                    }
                }
            }

            // 3. Optional subject drop shadow
            if (adjustments.shadowEnabled) {
                val alphaOnly = adjustedSubject.extractAlpha()
                val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb((adjustments.shadowOpacity * 255).roundToInt().coerceIn(0, 255), 15, 10, 35)
                    maskFilter = BlurMaskFilter(adjustments.shadowRadius.coerceAtLeast(2f), BlurMaskFilter.Blur.NORMAL)
                }
                canvas.drawBitmap(alphaOnly, 12f, 18f, shadowPaint)
            }

            // 4. Optional subject sticker outline
            if (adjustments.outlineEnabled) {
                val alphaOnly = adjustedSubject.extractAlpha()
                val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = adjustments.outlineColor
                    maskFilter = BlurMaskFilter(adjustments.outlineWidth.coerceAtLeast(2f), BlurMaskFilter.Blur.SOLID)
                }
                val step = (adjustments.outlineWidth * 0.45f).coerceAtLeast(2f)
                val offsets = listOf(-step to 0f, step to 0f, 0f to -step, 0f to step, -step to -step, step to step)
                offsets.forEach { (ox, oy) ->
                    canvas.drawBitmap(alphaOnly, ox, oy, outlinePaint)
                }
            }

            // 5. Draw subject
            canvas.drawBitmap(adjustedSubject, 0f, 0f, null)
            composite
        }

        // 6. Apply orientation transform (rotate & flip)
        val transformed = applyTransform(
            baseComposite,
            adjustments.rotationSteps,
            adjustments.flipHorizontal,
            adjustments.flipVertical
        )

        // 7. Apply aspect crop
        val cropped = applyCropAspect(transformed, adjustments.cropAspect)

        // 8. Optional outer frame border
        if (adjustments.borderEnabled) {
            val bordered = cropped.copy(Bitmap.Config.ARGB_8888, true)
            val bCanvas = Canvas(bordered)
            val strokeW = adjustments.borderWidth.coerceAtLeast(4f)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = adjustments.borderColor
                style = Paint.Style.STROKE
                strokeWidth = strokeW
            }
            val half = strokeW / 2f
            bCanvas.drawRect(
                half,
                half,
                bordered.width - half,
                bordered.height - half,
                borderPaint
            )
            return bordered
        }

        return cropped
    }

    private fun applyColorAdjustments(subject: Bitmap, adj: EditorAdjustments): Bitmap {
        val needsColor = abs(adj.brightness) > 0.5f ||
            abs(adj.contrast - 1f) > 0.01f ||
            abs(adj.saturation - 1f) > 0.01f
        var working = if (needsColor) {
            val out = Bitmap.createBitmap(subject.width, subject.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val satMatrix = ColorMatrix().apply { setSaturation(adj.saturation) }
            val c = adj.contrast
            val t = (1f - c) * 128f + adj.brightness
            val bcMatrix = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            satMatrix.postConcat(bcMatrix)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(satMatrix)
            }
            canvas.drawBitmap(subject, 0f, 0f, paint)
            out
        } else {
            subject
        }

        if (adj.sharpness > 0.05f) {
            working = applySharpen(working, adj.sharpness)
        }
        return working
    }

    private fun applySharpen(src: Bitmap, amount: Float): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()
        val k = amount.coerceIn(0f, 1f) * 0.7f
        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val c = pixels[idx]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue
                val n = pixels[idx - w]
                val s = pixels[idx + w]
                val wPx = pixels[idx - 1]
                val ePx = pixels[idx + 1]

                val r = sharpenChannel((c shr 16) and 0xFF, (n shr 16) and 0xFF, (s shr 16) and 0xFF, (wPx shr 16) and 0xFF, (ePx shr 16) and 0xFF, k)
                val g = sharpenChannel((c shr 8) and 0xFF, (n shr 8) and 0xFF, (s shr 8) and 0xFF, (wPx shr 8) and 0xFF, (ePx shr 8) and 0xFF, k)
                val b = sharpenChannel(c and 0xFF, n and 0xFF, s and 0xFF, wPx and 0xFF, ePx and 0xFF, k)
                out[idx] = (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun sharpenChannel(c: Int, n: Int, s: Int, w: Int, e: Int, k: Float): Int {
        val avg = (n + s + w + e) * 0.25f
        return (c + (c - avg) * k).roundToInt().coerceIn(0, 255)
    }

    private fun applyTransform(bmp: Bitmap, rotationSteps: Int, flipH: Boolean, flipV: Boolean): Bitmap {
        val rot = ((rotationSteps % 4) + 4) % 4
        if (rot == 0 && !flipH && !flipV) return bmp
        val m = Matrix().apply {
            if (rot != 0) postRotate(rot * 90f)
            postScale(if (flipH) -1f else 1f, if (flipV) -1f else 1f)
        }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    private fun applyCropAspect(bmp: Bitmap, aspect: CropAspect): Bitmap {
        val targetRatio = aspect.ratio ?: return bmp
        val w = bmp.width
        val h = bmp.height
        val currentRatio = w.toFloat() / h.toFloat()
        if (abs(currentRatio - targetRatio) < 0.01f) return bmp

        val cropW: Int
        val cropH: Int
        if (currentRatio > targetRatio) {
            cropH = h
            cropW = (h * targetRatio).roundToInt().coerceIn(1, w)
        } else {
            cropW = w
            cropH = (w / targetRatio).roundToInt().coerceIn(1, h)
        }
        val left = ((w - cropW) / 2).coerceAtLeast(0)
        val top = ((h - cropH) / 2).coerceAtLeast(0)
        return Bitmap.createBitmap(bmp, left, top, cropW, cropH)
    }

    fun centerCropBitmap(src: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val out = Bitmap.createBitmap(targetW.coerceAtLeast(1), targetH.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val scale = max(targetW.toFloat() / src.width, targetH.toFloat() / src.height)
        val scaledW = src.width * scale
        val scaledH = src.height * scale
        val left = (targetW - scaledW) / 2f
        val top = (targetH - scaledH) / 2f
        val dst = RectF(left, top, left + scaledW, top + scaledH)
        canvas.drawBitmap(src, null, dst, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        return out
    }
}
