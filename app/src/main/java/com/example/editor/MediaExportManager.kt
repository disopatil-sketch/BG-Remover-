package com.example.editor

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PNG("Transparent PNG", "png", "image/png"),
    JPG("JPG", "jpg", "image/jpeg"),
    WEBP("WEBP", "webp", "image/webp")
}

enum class ExportResolution(val label: String, val maxDim: Int, val isPro: Boolean) {
    ORIGINAL_4K("Original / 4K", BitmapEngine.MAX_4K_DIM, false),
    HD("HD (1080p)", 1920, false),
    STANDARD("Standard (720p)", 1280, false)
}

object MediaExportManager {

    suspend fun saveBitmapToAppFile(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG,
        quality: Int = 100
    ): File = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "projects").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(format, quality, out)
        }
        file
    }

    suspend fun saveImageToGallery(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat,
        resolution: ExportResolution,
        qualityPercent: Int
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val prepared = prepareBitmapForFormat(
                bitmap = scaleForExport(bitmap, resolution.maxDim),
                format = format
            )
            val name = "BG_Remover_${System.currentTimeMillis()}.${format.extension}"
            val compressFormat = resolveCompressFormat(format, qualityPercent)
            val finalQuality = if (format == ExportFormat.PNG) 100 else qualityPercent.coerceIn(50, 100)

            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, format.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/BG Remover")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Failed to create MediaStore entry")

            resolver.openOutputStream(uri)?.use { out ->
                prepared.compress(compressFormat, finalQuality, out)
            } ?: throw IllegalStateException("Failed to open output stream")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            uri
        }
    }

    suspend fun prepareShareIntent(
        context: Context,
        bitmap: Bitmap,
        format: ExportFormat,
        resolution: ExportResolution,
        qualityPercent: Int,
        targetPackage: String? = null
    ): Intent = withContext(Dispatchers.IO) {
        val prepared = prepareBitmapForFormat(
            bitmap = scaleForExport(bitmap, resolution.maxDim),
            format = format
        )
        val cacheDir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(cacheDir, "share_${System.currentTimeMillis()}.${format.extension}")
        val compressFormat = resolveCompressFormat(format, qualityPercent)
        val finalQuality = if (format == ExportFormat.PNG) 100 else qualityPercent.coerceIn(50, 100)
        FileOutputStream(file).use { out ->
            prepared.compress(compressFormat, finalQuality, out)
        }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = format.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }
        if (targetPackage != null && sendIntent.resolveActivity(context.packageManager) != null) {
            sendIntent
        } else {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(fallback, "Share Cutout")
        }
    }

    /**
     * Ensures true 32-bit transparent ARGB_8888 for PNG/WEBP, while safely flattening onto
     * pure white for JPEG (since JPEG lacks an alpha channel and would otherwise turn transparent areas black).
     */
    fun prepareBitmapForFormat(bitmap: Bitmap, format: ExportFormat): Bitmap {
        return when (format) {
            ExportFormat.PNG, ExportFormat.WEBP -> {
                if (bitmap.config == Bitmap.Config.ARGB_8888) {
                    bitmap.also { it.setHasAlpha(true) }
                } else {
                    bitmap.copy(Bitmap.Config.ARGB_8888, false).also { it.setHasAlpha(true) }
                }
            }
            ExportFormat.JPG -> {
                val flattened = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(flattened)
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(bitmap, 0f, 0f, null)
                flattened
            }
        }
    }

    private fun resolveCompressFormat(format: ExportFormat, qualityPercent: Int): Bitmap.CompressFormat {
        return when (format) {
            ExportFormat.PNG -> Bitmap.CompressFormat.PNG
            ExportFormat.JPG -> Bitmap.CompressFormat.JPEG
            ExportFormat.WEBP -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (qualityPercent >= 98) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
        }
    }

    /**
     * Never upscales or resizes when the bitmap is already within [maxDim], preserving original resolution.
     */
    fun scaleForExport(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }
}
