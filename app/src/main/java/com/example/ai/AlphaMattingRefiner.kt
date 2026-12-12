package com.example.ai

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Studio-grade 4K-capable on-device alpha matting refinement & halo-free foreground decontamination engine.
 *
 * Key stages:
 * 1. Background-matched enclosed gap suppression (e.g., narrow pockets between arms & torso).
 * 2. Two-pass multi-scale 3-channel RGB Fast Guided Filter (He & Sun) to snap coarse segmentation masks
 *    tightly to full-resolution hair strands, eyelashes, glasses, face jawlines, and fabric contours.
 * 3. Eroded-core pure foreground & background color field diffusion + analytical unmixing + rim halo choke
 *    to eliminate white/grey/colored edge outlines (halos) on both dark and light backgrounds.
 * 4. Full-4K guided upsampling that transfers working-res alpha masks (including manual edits) onto
 *    untouched 4K original pixels without losing edge crispness.
 */
object AlphaMattingRefiner {

    /**
     * Refines a raw segmentation probability mask (0f..1f) aligned to [source] RGB edges.
     */
    fun refineMask(source: Bitmap, rawMask: FloatArray): FloatArray {
        val w = source.width
        val h = source.height
        val size = w * h
        if (w < 8 || h < 8 || rawMask.size < size) return rawMask

        val pixels = IntArray(size)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        // 1. Suppress uncertain trapped background pockets matching outer BG
        val gapCleaned = suppressBackgroundMatchedGaps(pixels, rawMask, w, h)

        // 2. Two-pass coarse-to-fine RGB Guided Filter for clean hair volume + razor-sharp face/collar edges
        val longest = max(w, h)
        val coarseSubsample = when {
            longest >= 2400 -> 4
            longest >= 960 -> 2
            else -> 1
        }
        val coarseRadius = when {
            longest >= 2400 -> 14
            longest >= 960 -> 9
            else -> 6
        }
        val coarseGuided = fastGuidedFilterRgb(
            pixels = pixels,
            mask = gapCleaned,
            width = w,
            height = h,
            radius = coarseRadius,
            eps = 0.0028f,
            subsample = coarseSubsample
        )

        val fineSubsample = when {
            longest >= 2400 -> 2
            else -> 1
        }
        val fineRadius = when {
            longest >= 2400 -> 5
            else -> 3
        }
        val fineGuided = fastGuidedFilterRgb(
            pixels = pixels,
            mask = coarseGuided,
            width = w,
            height = h,
            radius = fineRadius,
            eps = 0.00075f,
            subsample = fineSubsample
        )

        // 3. Clean alpha curve: eliminates faint grey haze while preserving silky hair wisps
        return polishAlphaCurve(fineGuided)
    }

    /**
     * Upsamples a working-resolution alpha mask to full 4K [fullSource] dimensions and runs a fast
     * high-resolution RGB-Guided edge snap so every 4K hair strand and face edge aligns to the untouched
     * original 4K pixels while honoring any manual erase/restore edits.
     */
    fun upscaleAndRefineMaskToFullRes(
        fullSource: Bitmap,
        workingMask: FloatArray,
        workingWidth: Int,
        workingHeight: Int,
        preserveManualEdits: Boolean = false
    ): FloatArray {
        val targetW = fullSource.width
        val targetH = fullSource.height
        if (workingWidth == targetW && workingHeight == targetH && workingMask.size == targetW * targetH) {
            return workingMask.copyOf()
        }

        val upscaled = bilinearScaleMask(workingMask, workingWidth, workingHeight, targetW, targetH)
        if (targetW < 16 || targetH < 16) return upscaled

        val pixels = IntArray(targetW * targetH)
        fullSource.getPixels(pixels, 0, targetW, 0, 0, targetW, targetH)

        // Tight high-res guided snap onto actual 4K RGB contours
        val longest = max(targetW, targetH)
        val subsample = when {
            longest >= 2800 -> 4
            longest >= 1400 -> 2
            else -> 1
        }
        val radius = when {
            longest >= 2800 -> 8
            longest >= 1400 -> 5
            else -> 3
        }
        val guided = fastGuidedFilterRgb(
            pixels = pixels,
            mask = upscaled,
            width = targetW,
            height = targetH,
            radius = radius,
            eps = 0.0009f,
            subsample = subsample
        )
        val polished = polishAlphaCurve(guided)

        if (!preserveManualEdits) return polished

        // Keep strictly interior/exterior manual brush strokes intact; only apply RGB-guided snap along transition bands
        val out = FloatArray(targetW * targetH)
        for (i in out.indices) {
            val u = upscaled[i]
            out[i] = when {
                u <= 0.015f -> 0f
                u >= 0.985f -> 1f
                else -> polished[i]
            }
        }
        return out
    }

    /**
     * Bilinearly scales a float alpha mask from [srcW]x[srcH] to [dstW]x[dstH].
     */
    fun bilinearScaleMask(
        src: FloatArray,
        srcW: Int,
        srcH: Int,
        dstW: Int,
        dstH: Int
    ): FloatArray {
        if (srcW == dstW && srcH == dstH && src.size >= dstW * dstH) return src.copyOf(dstW * dstH)
        val out = FloatArray(dstW * dstH)
        val scaleX = (srcW - 1).toFloat() / max(dstW - 1, 1).toFloat()
        val scaleY = (srcH - 1).toFloat() / max(dstH - 1, 1).toFloat()
        for (y in 0 until dstH) {
            val sy = (y * scaleY).coerceIn(0f, (srcH - 1).toFloat())
            val y0 = sy.toInt()
            val y1 = min(y0 + 1, srcH - 1)
            val fy = sy - y0
            val y0Off = y0 * srcW
            val y1Off = y1 * srcW
            val row = y * dstW
            for (x in 0 until dstW) {
                val sx = (x * scaleX).coerceIn(0f, (srcW - 1).toFloat())
                val x0 = sx.toInt()
                val x1 = min(x0 + 1, srcW - 1)
                val fx = sx - x0

                val v00 = src[y0Off + x0]
                val v10 = src[y0Off + x1]
                val v01 = src[y1Off + x0]
                val v11 = src[y1Off + x1]

                val top = v00 + (v10 - v00) * fx
                val bot = v01 + (v11 - v01) * fx
                out[row + x] = (top + (bot - top) * fy).coerceIn(0f, 1f)
            }
        }
        return out
    }

    /**
     * Applies [alphaMask] onto [source] while completely eliminating white, grey, and colored background
     * halos from semi-transparent AND outer-rim pixels.
     *
     * Key improvements:
     * - Samples "pure foreground" strictly from eroded interior pixels (never contaminated by edge halo).
     * - Samples "pure background" strictly from eroded exterior pixels.
     * - Uses multi-radius diffusion so every hair/face edge pixel knows its exact true interior foreground color.
     * - Detects and strips white/grey halo pixels even on the outer 2px rim where alpha is near 1.0.
     * - Zeroes RGB channels on fully transparent pixels (ARGB = 0x00000000) for clean lossless PNGs.
     */
    fun applyDecontaminatedAlphaMask(source: Bitmap, alphaMask: FloatArray): Bitmap {
        val w = source.width
        val h = source.height
        val size = w * h
        val pixels = IntArray(size)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val count = min(size, alphaMask.size)

        if (w < 8 || h < 8) {
            for (i in 0 until count) {
                val a = (alphaMask[i].coerceIn(0f, 1f) * 255f).roundToInt()
                pixels[i] = if (a <= 2) 0 else (a shl 24) or (pixels[i] and 0x00FFFFFF)
            }
            return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
                setHasAlpha(true)
                setPixels(pixels, 0, w, 0, 0, w, h)
            }
        }

        // Choose downscale stride for fast color-field diffusion (keeps 4K fast & memory-light)
        val stride = when {
            max(w, h) >= 2600 -> 4
            else -> 2
        }
        val sw = (w / stride).coerceAtLeast(2)
        val sh = (h / stride).coerceAtLeast(2)
        val sSize = sw * sh

        // Compute eroded interior alpha & dilated exterior alpha on subsampled grid so edge halo pixels
        // are NEVER mixed into the pure foreground color estimate
        val subAlpha = FloatArray(sSize)
        for (sy in 0 until sh) {
            val y = min(sy * stride, h - 1)
            val row = y * w
            val sRow = sy * sw
            for (sx in 0 until sw) {
                val x = min(sx * stride, w - 1)
                val idx = row + x
                subAlpha[sRow + sx] = if (idx < count) alphaMask[idx].coerceIn(0f, 1f) else 0f
            }
        }

        val fgR = FloatArray(sSize)
        val fgG = FloatArray(sSize)
        val fgB = FloatArray(sSize)
        val fgW = FloatArray(sSize)

        val bgR = FloatArray(sSize)
        val bgG = FloatArray(sSize)
        val bgB = FloatArray(sSize)
        val bgW = FloatArray(sSize)

        // Track whether each subsampled cell is near a boundary so we can also decontaminate the outer 2px rim
        val nearBoundary = BooleanArray(sSize)

        for (sy in 0 until sh) {
            val y = min(sy * stride, h - 1)
            val row = y * w
            val sRow = sy * sw
            val ym = max(sy - 1, 0) * sw
            val yp = min(sy + 1, sh - 1) * sw
            val ym2 = max(sy - 2, 0) * sw
            val yp2 = min(sy + 2, sh - 1) * sw

            for (sx in 0 until sw) {
                val si = sRow + sx
                val a = subAlpha[si]
                val xm = max(sx - 1, 0)
                val xp = min(sx + 1, sw - 1)
                val xm2 = max(sx - 2, 0)
                val xp2 = min(sx + 2, sw - 1)

                val minNbr1 = min(
                    min(subAlpha[sRow + xm], subAlpha[sRow + xp]),
                    min(subAlpha[ym + sx], subAlpha[yp + sx])
                )
                val maxNbr1 = max(
                    max(subAlpha[sRow + xm], subAlpha[sRow + xp]),
                    max(subAlpha[ym + sx], subAlpha[yp + sx])
                )
                val minNbr2 = min(
                    minNbr1,
                    min(
                        min(subAlpha[sRow + xm2], subAlpha[sRow + xp2]),
                        min(subAlpha[ym2 + sx], subAlpha[yp2 + sx])
                    )
                )

                if (minNbr1 < 0.92f && maxNbr1 > 0.08f) {
                    nearBoundary[si] = true
                }

                val x = min(sx * stride, w - 1)
                val c = pixels[row + x]
                val r = ((c shr 16) and 0xFF).toFloat()
                val g = ((c shr 8) and 0xFF).toFloat()
                val b = (c and 0xFF).toFloat()

                // Pure eroded foreground core: strictly interior pixels free of background color spill
                if (a > 0.96f && minNbr2 > 0.92f) {
                    fgR[si] = r
                    fgG[si] = g
                    fgB[si] = b
                    fgW[si] = 1f
                } else if (a < 0.04f && maxNbr1 < 0.08f) {
                    // Pure eroded background core
                    bgR[si] = r
                    bgG[si] = g
                    bgB[si] = b
                    bgW[si] = 1f
                }
            }
        }

        // Propagate pure foreground & background color fields outward across the edge band
        // Two passes of increasing radius handle both tight edges and wispy hair smoothly
        val scratch = FloatArray(sSize)
        val rSmall = 4
        val rLarge = 8
        boxFilterInPlace(fgR, scratch, sw, sh, rSmall)
        boxFilterInPlace(fgG, scratch, sw, sh, rSmall)
        boxFilterInPlace(fgB, scratch, sw, sh, rSmall)
        boxFilterInPlace(fgW, scratch, sw, sh, rSmall)
        boxFilterInPlace(fgR, scratch, sw, sh, rLarge)
        boxFilterInPlace(fgG, scratch, sw, sh, rLarge)
        boxFilterInPlace(fgB, scratch, sw, sh, rLarge)
        boxFilterInPlace(fgW, scratch, sw, sh, rLarge)

        boxFilterInPlace(bgR, scratch, sw, sh, rSmall)
        boxFilterInPlace(bgG, scratch, sw, sh, rSmall)
        boxFilterInPlace(bgB, scratch, sw, sh, rSmall)
        boxFilterInPlace(bgW, scratch, sw, sh, rSmall)
        boxFilterInPlace(bgR, scratch, sw, sh, rLarge)
        boxFilterInPlace(bgG, scratch, sw, sh, rLarge)
        boxFilterInPlace(bgB, scratch, sw, sh, rLarge)
        boxFilterInPlace(bgW, scratch, sw, sh, rLarge)

        val outPixels = IntArray(size)
        for (y in 0 until h) {
            val row = y * w
            val sy = min(y / stride, sh - 1)
            val sRow = sy * sw
            for (x in 0 until w) {
                val idx = row + x
                val aRaw = if (idx < count) alphaMask[idx].coerceIn(0f, 1f) else 0f
                if (aRaw <= 0.01f) {
                    // True zero-alpha transparent pixel with cleared RGB (prevents PNG halo bleed)
                    outPixels[idx] = 0
                    continue
                }

                val c = pixels[idx]
                val si = sRow + min(x / stride, sw - 1)

                // Deep interior pixel: preserve untouched original pixel quality 100%
                if (aRaw >= 0.99f && !nearBoundary[si]) {
                    outPixels[idx] = (0xFF shl 24) or (c and 0x00FFFFFF)
                    continue
                }

                val origR = ((c shr 16) and 0xFF).toFloat()
                val origG = ((c shr 8) and 0xFF).toFloat()
                val origB = (c and 0xFF).toFloat()

                val wf = fgW[si]
                val wb = bgW[si]
                val hasFg = wf > 1e-4f
                val hasBg = wb > 1e-4f

                var finalAlpha = aRaw
                var estR = origR
                var estG = origG
                var estB = origB

                if (hasFg && hasBg) {
                    val fR = fgR[si] / wf
                    val fG = fgG[si] / wf
                    val fB = fgB[si] / wf

                    val bR = bgR[si] / wb
                    val bG = bgG[si] / wb
                    val bB = bgB[si] / wb

                    // Measure how strongly this boundary pixel resembles local background vs pure foreground
                    val distToBg = colorDist(origR, origG, origB, bR, bG, bB)
                    val distToFg = colorDist(origR, origG, origB, fR, fG, fB)
                    val fgBgSep = colorDist(fR, fG, fB, bR, bG, bB)

                    if (aRaw < 0.99f) {
                        // Analytical color unmixing: I = a*F + (1-a)*B => F = (I - (1-a)*B) / a
                        val denom = max(aRaw, 0.25f)
                        val unmixedR = ((origR - (1f - aRaw) * bR) / denom).coerceIn(0f, 255f)
                        val unmixedG = ((origG - (1f - aRaw) * bG) / denom).coerceIn(0f, 255f)
                        val unmixedB = ((origB - (1f - aRaw) * bB) / denom).coerceIn(0f, 255f)

                        // Strong pull toward pure interior foreground at lower alpha completely erases white/grey outline
                        val lowAlphaFactor = (1f - aRaw).coerceIn(0f, 1f)
                        val pullToFg = (0.35f + lowAlphaFactor * 0.60f).coerceIn(0.35f, 0.95f)
                        estR = unmixedR * (1f - pullToFg) + fR * pullToFg
                        estG = unmixedG * (1f - pullToFg) + fG * pullToFg
                        estB = unmixedB * (1f - pullToFg) + fB * pullToFg

                        // Adaptive white/grey halo choke: if edge pixel is noticeably closer to BG than FG,
                        // gently suppress leftover background fringe alpha while preserving hair texture
                        if (fgBgSep > 38f && distToBg < distToFg * 0.85f && aRaw < 0.72f) {
                            val bgDominance = ((distToFg - distToBg) / (distToFg + distToBg + 1f)).coerceIn(0f, 1f)
                            finalAlpha = (aRaw * (1f - bgDominance * 0.55f)).coerceIn(0f, 1f)
                        }
                    } else if (nearBoundary[si] && fgBgSep > 42f && distToBg < distToFg * 0.72f) {
                        // Outer 1-2px rim where mask slightly over-expanded into a white/grey wall or sky:
                        // replace halo color with pure interior foreground & soften rim alpha cleanly
                        val bgRatio = (1f - distToBg / (distToFg + 1f)).coerceIn(0f, 1f)
                        val blend = (bgRatio * 0.85f).coerceIn(0f, 0.85f)
                        estR = origR * (1f - blend) + fR * blend
                        estG = origG * (1f - blend) + fG * blend
                        estB = origB * (1f - blend) + fB * blend
                        finalAlpha = (aRaw * (1f - bgRatio * 0.35f)).coerceIn(0f, 1f)
                    }
                } else if (hasFg && aRaw < 0.98f) {
                    val fR = fgR[si] / wf
                    val fG = fgG[si] / wf
                    val fB = fgB[si] / wf
                    val pullToFg = ((1f - aRaw) * 0.78f).coerceIn(0f, 0.78f)
                    estR = origR * (1f - pullToFg) + fR * pullToFg
                    estG = origG * (1f - pullToFg) + fG * pullToFg
                    estB = origB * (1f - pullToFg) + fB * pullToFg
                }

                val alphaByte = (finalAlpha * 255f).roundToInt().coerceIn(0, 255)
                if (alphaByte <= 2) {
                    outPixels[idx] = 0
                } else {
                    val outR = estR.roundToInt().coerceIn(0, 255)
                    val outG = estG.roundToInt().coerceIn(0, 255)
                    val outB = estB.roundToInt().coerceIn(0, 255)
                    outPixels[idx] = (alphaByte shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setHasAlpha(true)
            setPixels(outPixels, 0, w, 0, 0, w, h)
        }
    }

    private fun colorDist(r1: Float, g1: Float, b1: Float, r2: Float, g2: Float, b2: Float): Float {
        val dr = r1 - r2
        val dg = g1 - g2
        val db = b1 - b2
        return sqrt(dr * dr + dg * dg + db * db)
    }

    /**
     * Uses 8x8x8 RGB color histograms of confident outer background vs. core foreground to suppress
     * weakly-confident trapped background pockets (like gaps between arms and torso).
     */
    private fun suppressBackgroundMatchedGaps(
        pixels: IntArray,
        rawMask: FloatArray,
        width: Int,
        height: Int
    ): FloatArray {
        val bins = 8
        val histSize = bins * bins * bins
        val bgHist = FloatArray(histSize)
        val fgHist = FloatArray(histSize)
        var bgTotal = 0f
        var fgTotal = 0f

        val size = width * height
        val step = if (max(width, height) >= 2000) 4 else 2
        for (y in 2 until height - 2 step step) {
            val row = y * width
            for (x in 2 until width - 2 step step) {
                val idx = row + x
                val m = rawMask[idx]
                val c = pixels[idx]
                val br = ((c shr 16) and 0xFF) shr 5
                val bg = ((c shr 8) and 0xFF) shr 5
                val bb = (c and 0xFF) shr 5
                val hIdx = (br shl 6) or (bg shl 3) or bb

                if (m < 0.05f) {
                    bgHist[hIdx] += 1f
                    bgTotal += 1f
                } else if (m > 0.95f) {
                    if (rawMask[idx - 2] > 0.90f &&
                        rawMask[idx + 2] > 0.90f &&
                        rawMask[idx - width * 2] > 0.90f &&
                        rawMask[idx + width * 2] > 0.90f
                    ) {
                        fgHist[hIdx] += 1f
                        fgTotal += 1f
                    }
                }
            }
        }

        val minSamples = (size / (step * step) * 0.015f).coerceAtLeast(32f)
        if (bgTotal < minSamples || fgTotal < minSamples) {
            return rawMask.copyOf()
        }

        val bgProb = smooth3dHistogram(bgHist, bgTotal)
        val fgProb = smooth3dHistogram(fgHist, fgTotal)

        val out = rawMask.copyOf()
        for (i in 0 until size) {
            val m = rawMask[i]
            if (m <= 0.01f || m >= 0.88f) continue

            val c = pixels[i]
            val br = ((c shr 16) and 0xFF) shr 5
            val bg = ((c shr 8) and 0xFF) shr 5
            val bb = (c and 0xFF) shr 5
            val hIdx = (br shl 6) or (bg shl 3) or bb

            val pBg = bgProb[hIdx]
            val pFg = fgProb[hIdx]

            if (pBg > 0.0022f && pBg > pFg * 2.3f) {
                val bgShare = pBg / (pBg + pFg + 1e-6f)
                val bgStrength = ((bgShare - 0.68f) / 0.32f).coerceIn(0f, 1f)
                val uncertainty = ((0.88f - m) / 0.88f).coerceIn(0f, 1f)
                val suppression = (bgStrength * uncertainty * 1.5f).coerceIn(0f, 0.99f)
                out[i] = (m * (1f - suppression)).coerceIn(0f, 1f)
            }
        }
        return out
    }

    private fun smooth3dHistogram(raw: FloatArray, total: Float): FloatArray {
        val bins = 8
        val invTotal = 1f / total
        val norm = FloatArray(raw.size) { i -> raw[i] * invTotal }
        val smoothed = FloatArray(raw.size)
        for (r in 0 until bins) {
            for (g in 0 until bins) {
                for (b in 0 until bins) {
                    var sum = norm[(r shl 6) or (g shl 3) or b] * 4f
                    var wSum = 4f
                    if (r > 0) { sum += norm[((r - 1) shl 6) or (g shl 3) or b]; wSum += 1f }
                    if (r < bins - 1) { sum += norm[((r + 1) shl 6) or (g shl 3) or b]; wSum += 1f }
                    if (g > 0) { sum += norm[(r shl 6) or ((g - 1) shl 3) or b]; wSum += 1f }
                    if (g < bins - 1) { sum += norm[(r shl 6) or ((g + 1) shl 3) or b]; wSum += 1f }
                    if (b > 0) { sum += norm[(r shl 6) or (g shl 3) or (b - 1)]; wSum += 1f }
                    if (b < bins - 1) { sum += norm[(r shl 6) or (g shl 3) or (b + 1)]; wSum += 1f }
                    smoothed[(r shl 6) or (g shl 3) or b] = sum / wSum
                }
            }
        }
        return smoothed
    }

    /**
     * 3-channel RGB Fast Guided Filter (He & Sun, 2015).
     * Transfers crisp full-resolution RGB edges (hair strands, face contours, fingers, collars) onto the mask.
     */
    internal fun fastGuidedFilterRgb(
        pixels: IntArray,
        mask: FloatArray,
        width: Int,
        height: Int,
        radius: Int,
        eps: Float,
        subsample: Int
    ): FloatArray {
        val s = subsample.coerceAtLeast(1)
        val sw = (width / s).coerceAtLeast(2)
        val sh = (height / s).coerceAtLeast(2)
        val sSize = sw * sh
        val sr = (radius / s).coerceAtLeast(2)

        val iR = FloatArray(sSize)
        val iG = FloatArray(sSize)
        val iB = FloatArray(sSize)
        val p = FloatArray(sSize)

        val inv255 = 1f / 255f
        for (sy in 0 until sh) {
            val y = min(sy * s, height - 1)
            val row = y * width
            val sRow = sy * sw
            for (sx in 0 until sw) {
                val x = min(sx * s, width - 1)
                val idx = row + x
                val c = pixels[idx]
                val si = sRow + sx
                iR[si] = ((c shr 16) and 0xFF) * inv255
                iG[si] = ((c shr 8) and 0xFF) * inv255
                iB[si] = (c and 0xFF) * inv255
                p[si] = mask[idx].coerceIn(0f, 1f)
            }
        }

        val scratch = FloatArray(sSize)

        val meanR = boxFilterCopy(iR, scratch, sw, sh, sr)
        val meanG = boxFilterCopy(iG, scratch, sw, sh, sr)
        val meanB = boxFilterCopy(iB, scratch, sw, sh, sr)
        val meanP = boxFilterCopy(p, scratch, sw, sh, sr)

        val prod = FloatArray(sSize)

        fun filteredProduct(a: FloatArray, b: FloatArray): FloatArray {
            for (i in 0 until sSize) prod[i] = a[i] * b[i]
            return boxFilterCopy(prod, scratch, sw, sh, sr)
        }

        val corrRR = filteredProduct(iR, iR)
        val corrRG = filteredProduct(iR, iG)
        val corrRB = filteredProduct(iR, iB)
        val corrGG = filteredProduct(iG, iG)
        val corrGB = filteredProduct(iG, iB)
        val corrBB = filteredProduct(iB, iB)

        val corrRP = filteredProduct(iR, p)
        val corrGP = filteredProduct(iG, p)
        val corrBP = filteredProduct(iB, p)

        val aR = FloatArray(sSize)
        val aG = FloatArray(sSize)
        val aB = FloatArray(sSize)
        val bCoeff = FloatArray(sSize)

        for (i in 0 until sSize) {
            val mR = meanR[i]
            val mG = meanG[i]
            val mB = meanB[i]
            val mP = meanP[i]

            val sRR = corrRR[i] - mR * mR + eps
            val sRG = corrRG[i] - mR * mG
            val sRB = corrRB[i] - mR * mB
            val sGG = corrGG[i] - mG * mG + eps
            val sGB = corrGB[i] - mG * mB
            val sBB = corrBB[i] - mB * mB + eps

            val covRP = corrRP[i] - mR * mP
            val covGP = corrGP[i] - mG * mP
            val covBP = corrBP[i] - mB * mP

            // Symmetric 3x3 cofactor inverse
            val cRR = sGG * sBB - sGB * sGB
            val cRG = sRB * sGB - sRG * sBB
            val cRB = sRG * sGB - sRB * sGG
            val cGG = sRR * sBB - sRB * sRB
            val cGB = sRG * sRB - sRR * sGB
            val cBB = sRR * sGG - sRG * sRG

            val det = sRR * cRR + sRG * cRG + sRB * cRB
            if (abs(det) > 1e-10f) {
                val invDet = 1f / det
                val ar = (cRR * covRP + cRG * covGP + cRB * covBP) * invDet
                val ag = (cRG * covRP + cGG * covGP + cGB * covBP) * invDet
                val ab = (cRB * covRP + cGB * covGP + cBB * covBP) * invDet
                aR[i] = ar
                aG[i] = ag
                aB[i] = ab
                bCoeff[i] = mP - ar * mR - ag * mG - ab * mB
            } else {
                aR[i] = 0f
                aG[i] = 0f
                aB[i] = 0f
                bCoeff[i] = mP
            }
        }

        boxFilterInPlace(aR, scratch, sw, sh, sr)
        boxFilterInPlace(aG, scratch, sw, sh, sr)
        boxFilterInPlace(aB, scratch, sw, sh, sr)
        boxFilterInPlace(bCoeff, scratch, sw, sh, sr)

        val out = FloatArray(width * height)
        val scaleX = (sw - 1).toFloat() / max(width - 1, 1).toFloat()
        val scaleY = (sh - 1).toFloat() / max(height - 1, 1).toFloat()

        for (y in 0 until height) {
            val fyPos = y * scaleY
            val y0 = fyPos.toInt().coerceIn(0, sh - 1)
            val y1 = min(y0 + 1, sh - 1)
            val fy = fyPos - y0
            val y0Off = y0 * sw
            val y1Off = y1 * sw
            val row = y * width

            for (x in 0 until width) {
                val fxPos = x * scaleX
                val x0 = fxPos.toInt().coerceIn(0, sw - 1)
                val x1 = min(x0 + 1, sw - 1)
                val fx = fxPos - x0

                val i00 = y0Off + x0
                val i10 = y0Off + x1
                val i01 = y1Off + x0
                val i11 = y1Off + x1

                val w00 = (1f - fx) * (1f - fy)
                val w10 = fx * (1f - fy)
                val w01 = (1f - fx) * fy
                val w11 = fx * fy

                val ar = aR[i00] * w00 + aR[i10] * w10 + aR[i01] * w01 + aR[i11] * w11
                val ag = aG[i00] * w00 + aG[i10] * w10 + aG[i01] * w01 + aG[i11] * w11
                val ab = aB[i00] * w00 + aB[i10] * w10 + aB[i01] * w01 + aB[i11] * w11
                val bc = bCoeff[i00] * w00 + bCoeff[i10] * w10 + bCoeff[i01] * w01 + bCoeff[i11] * w11

                val idx = row + x
                val c = pixels[idx]
                val r = ((c shr 16) and 0xFF) * inv255
                val g = ((c shr 8) and 0xFF) * inv255
                val b = (c and 0xFF) * inv255

                out[idx] = (ar * r + ag * g + ab * b + bc).coerceIn(0f, 1f)
            }
        }
        return out
    }

    /**
     * Smooth S-curve contrast polish: eliminates faint white/grey halo haze (<0.10) and solidifies
     * confident interior pixels (>0.90) while preserving silky anti-aliased hair wisps.
     */
    private fun polishAlphaCurve(mask: FloatArray): FloatArray {
        val out = FloatArray(mask.size)
        val low = 0.10f
        val high = 0.90f
        val span = high - low
        for (i in mask.indices) {
            val v = mask[i]
            out[i] = when {
                v <= low -> 0f
                v >= high -> 1f
                else -> {
                    val t = ((v - low) / span).coerceIn(0f, 1f)
                    val smooth = t * t * (3f - 2f * t)
                    (t * 0.30f + smooth * 0.70f).coerceIn(0f, 1f)
                }
            }
        }
        return out
    }

    private fun boxFilterCopy(
        src: FloatArray,
        scratch: FloatArray,
        w: Int,
        h: Int,
        radius: Int
    ): FloatArray {
        val dst = FloatArray(src.size)
        boxFilter(src, dst, scratch, w, h, radius)
        return dst
    }

    private fun boxFilterInPlace(
        data: FloatArray,
        scratch: FloatArray,
        w: Int,
        h: Int,
        radius: Int
    ) {
        boxFilter(data, data, scratch, w, h, radius)
    }

    /**
     * Exact O(1)-per-pixel separable box filter with Double accumulator to prevent precision drift.
     */
    private fun boxFilter(
        src: FloatArray,
        dst: FloatArray,
        temp: FloatArray,
        w: Int,
        h: Int,
        radius: Int
    ) {
        val r = radius.coerceAtLeast(1)
        val invWin = 1.0 / (2 * r + 1)

        // Horizontal pass: src -> temp
        for (y in 0 until h) {
            val row = y * w
            var sum = src[row].toDouble() * (r + 1)
            for (dx in 1..r) {
                sum += src[row + min(dx, w - 1)].toDouble()
            }
            temp[row] = (sum * invWin).toFloat()
            for (x in 1 until w) {
                val addX = min(x + r, w - 1)
                val subX = max(x - r - 1, 0)
                sum += src[row + addX].toDouble() - src[row + subX].toDouble()
                temp[row + x] = (sum * invWin).toFloat()
            }
        }

        // Vertical pass: temp -> dst
        for (x in 0 until w) {
            var sum = temp[x].toDouble() * (r + 1)
            for (dy in 1..r) {
                sum += temp[min(dy, h - 1) * w + x].toDouble()
            }
            dst[x] = (sum * invWin).toFloat()
            for (y in 1 until h) {
                val addY = min(y + r, h - 1)
                val subY = max(y - r - 1, 0)
                sum += temp[addY * w + x].toDouble() - temp[subY * w + x].toDouble()
                dst[y * w + x] = (sum * invWin).toFloat()
            }
        }
    }
}
