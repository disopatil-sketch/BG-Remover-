package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.R

enum class TemplateCategory(val title: String) {
    PASSPORT("Passport Photo"),
    PRODUCT("Product Studio"),
    SOCIAL("Social Media"),
    PROFILE("Profile Photo"),
    YOUTUBE("YouTube Thumbnail"),
    FESTIVAL("Festival & Birthday")
}

data class BackgroundTemplate(
    val id: String,
    val title: String,
    val category: TemplateCategory,
    val isPremium: Boolean = false,
    val primaryColor: Int,
    val secondaryColor: Int,
    val drawableResId: Int? = null,
    val aspectLabel: String = "3:4"
)

object TemplateCatalog {
    val allTemplates: List<BackgroundTemplate> = listOf(
        BackgroundTemplate(
            id = "passport_white",
            title = "Passport Pure White",
            category = TemplateCategory.PASSPORT,
            isPremium = false,
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFFF8FAFC.toInt(),
            aspectLabel = "35x45mm"
        ),
        BackgroundTemplate(
            id = "passport_sky",
            title = "Passport Studio Blue",
            category = TemplateCategory.PASSPORT,
            isPremium = false,
            primaryColor = 0xFFDCEEFB.toInt(),
            secondaryColor = 0xFFC4E2F7.toInt(),
            aspectLabel = "35x45mm"
        ),
        BackgroundTemplate(
            id = "product_white",
            title = "E-Commerce Pure White",
            category = TemplateCategory.PRODUCT,
            isPremium = false,
            primaryColor = 0xFFFFFFFF.toInt(),
            secondaryColor = 0xFFF1F5F9.toInt(),
            aspectLabel = "1:1"
        ),
        BackgroundTemplate(
            id = "product_studio_sun",
            title = "Sunlit Lavender Studio",
            category = TemplateCategory.PRODUCT,
            isPremium = false,
            primaryColor = 0xFFEDE9FE.toInt(),
            secondaryColor = 0xFFFFFFFF.toInt(),
            drawableResId = R.drawable.bg_preset_studio_1794675202366,
            aspectLabel = "1:1"
        ),
        BackgroundTemplate(
            id = "social_neon",
            title = "Neon Bokeh Lounge",
            category = TemplateCategory.SOCIAL,
            isPremium = true,
            primaryColor = 0xFF7C3AED.toInt(),
            secondaryColor = 0xFFEC4899.toInt(),
            drawableResId = R.drawable.bg_preset_neon_1794675201309,
            aspectLabel = "4:5"
        ),
        BackgroundTemplate(
            id = "social_sunset",
            title = "Golden Lavender Hills",
            category = TemplateCategory.SOCIAL,
            isPremium = false,
            primaryColor = 0xFFF59E0B.toInt(),
            secondaryColor = 0xFF8B5CF6.toInt(),
            drawableResId = R.drawable.bg_preset_sunset_1794675224176,
            aspectLabel = "4:5"
        ),
        BackgroundTemplate(
            id = "profile_royal",
            title = "Executive Violet Aura",
            category = TemplateCategory.PROFILE,
            isPremium = false,
            primaryColor = 0xFF4C1D95.toInt(),
            secondaryColor = 0xFF7C3AED.toInt(),
            aspectLabel = "1:1"
        ),
        BackgroundTemplate(
            id = "profile_slate",
            title = "Clean Minimal Slate",
            category = TemplateCategory.PROFILE,
            isPremium = false,
            primaryColor = 0xFF1E293B.toInt(),
            secondaryColor = 0xFF475569.toInt(),
            aspectLabel = "1:1"
        ),
        BackgroundTemplate(
            id = "yt_cyber",
            title = "YouTube Pop Accent",
            category = TemplateCategory.YOUTUBE,
            isPremium = true,
            primaryColor = 0xFF5B21B6.toInt(),
            secondaryColor = 0xFF06B6D4.toInt(),
            aspectLabel = "16:9"
        ),
        BackgroundTemplate(
            id = "yt_crimson",
            title = "Creator Spotlight",
            category = TemplateCategory.YOUTUBE,
            isPremium = false,
            primaryColor = 0xFF9333EA.toInt(),
            secondaryColor = 0xFFF43F5E.toInt(),
            aspectLabel = "16:9"
        ),
        BackgroundTemplate(
            id = "festival_diwali",
            title = "Festive Marigold Glow",
            category = TemplateCategory.FESTIVAL,
            isPremium = true,
            primaryColor = 0xFFD97706.toInt(),
            secondaryColor = 0xFF7E22CE.toInt(),
            aspectLabel = "4:5"
        ),
        BackgroundTemplate(
            id = "festival_birthday",
            title = "Birthday Confetti Pop",
            category = TemplateCategory.FESTIVAL,
            isPremium = false,
            primaryColor = 0xFFEC4899.toInt(),
            secondaryColor = 0xFF8B5CF6.toInt(),
            aspectLabel = "4:5"
        )
    )

    fun renderTemplateBitmap(context: Context, template: BackgroundTemplate, width: Int, height: Int): Bitmap {
        template.drawableResId?.let { resId ->
            val decoded = BitmapFactory.decodeResource(context.resources, resId)
            if (decoded != null) {
                return Bitmap.createScaledBitmap(decoded, width.coerceAtLeast(1), height.coerceAtLeast(1), true)
            }
        }
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            template.primaryColor, template.secondaryColor,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)

        when (template.category) {
            TemplateCategory.YOUTUBE -> {
                val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width * 0.72f, height * 0.3f, width * 0.65f,
                        intArrayOf(0x66FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(width * 0.72f, height * 0.3f, width * 0.65f, glow)
            }
            TemplateCategory.FESTIVAL -> {
                val confettiColors = intArrayOf(0xAAFEF08A.toInt(), 0xAAFFFFFF.toInt(), 0xAAF9A8D4.toInt(), 0xAA67E8F9.toInt())
                val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
                for (i in 0 until 28) {
                    dotPaint.color = confettiColors[i % confettiColors.size]
                    val cx = ((i * 73 + 29) % 100) / 100f * width
                    val cy = ((i * 41 + 17) % 100) / 100f * height
                    val r = (width * 0.015f) + (i % 4) * (width * 0.008f)
                    canvas.drawCircle(cx, cy, r, dotPaint)
                }
            }
            TemplateCategory.PRODUCT -> {
                val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        width * 0.5f, height * 0.78f, width * 0.48f,
                        intArrayOf(0x160F172A, 0x000F172A), null, Shader.TileMode.CLAMP
                    )
                }
                canvas.drawOval(
                    RectF(width * 0.1f, height * 0.7f, width * 0.9f, height * 0.88f),
                    floorPaint
                )
            }
            else -> Unit
        }
        return bmp
    }
}

object SampleAssets {
    data class SampleItem(
        val id: String,
        val title: String,
        val subtitle: String
    )

    val items = listOf(
        SampleItem("sample_sneaker", "Studio Sneaker", "Product & Object AI"),
        SampleItem("sample_portrait", "Studio Portrait", "Hair & Edge Cutout"),
        SampleItem("sample_camera", "Vintage Camera", "Sharp Product Edge")
    )

    /**
     * Generates a crisp high-contrast studio sample bitmap with a real background
     * so users can test background removal immediately on any device or emulator.
     */
    fun generateSampleBitmap(sampleId: String, size: Int = 900): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val w = size.toFloat()
        val h = size.toFloat()

        // Textured colorful studio background
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, w, h,
                when (sampleId) {
                    "sample_portrait" -> intArrayOf(0xFF1E3A8A.toInt(), 0xFF3B82F6.toInt(), 0xFF93C5FD.toInt())
                    "sample_camera" -> intArrayOf(0xFF065F46.toInt(), 0xFF10B981.toInt(), 0xFFA7F3D0.toInt())
                    else -> intArrayOf(0xFF312E81.toInt(), 0xFF6366F1.toInt(), 0xFFC7D2FE.toInt())
                },
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Add subtle backdrop shapes so removal difference is dramatic
        val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x26FFFFFF }
        canvas.drawCircle(w * 0.18f, h * 0.2f, w * 0.14f, decorPaint)
        canvas.drawCircle(w * 0.84f, h * 0.78f, w * 0.18f, decorPaint)

        when (sampleId) {
            "sample_portrait" -> drawStylizedPortrait(canvas, w, h)
            "sample_camera" -> drawRetroCamera(canvas, w, h)
            else -> drawSneakerSubject(canvas, w, h)
        }
        return bmp
    }

    private fun drawSneakerSubject(canvas: Canvas, w: Float, h: Float) {
        val solePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF7C3AED.toInt() }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF59E0B.toInt() }
        val darkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1B4B.toInt() }

        val shoePath = Path().apply {
            moveTo(w * 0.18f, h * 0.62f)
            lineTo(w * 0.24f, h * 0.36f)
            quadTo(w * 0.36f, h * 0.38f, w * 0.44f, h * 0.30f)
            lineTo(w * 0.54f, h * 0.42f)
            quadTo(w * 0.74f, h * 0.46f, w * 0.84f, h * 0.58f)
            lineTo(w * 0.82f, h * 0.65f)
            close()
        }
        canvas.drawPath(shoePath, bodyPaint)
        canvas.drawRoundRect(RectF(w * 0.16f, h * 0.61f, w * 0.85f, h * 0.70f), w * 0.04f, w * 0.04f, solePaint)
        canvas.drawRoundRect(RectF(w * 0.36f, h * 0.45f, w * 0.65f, h * 0.53f), w * 0.02f, w * 0.02f, accentPaint)
        canvas.drawCircle(w * 0.32f, h * 0.48f, w * 0.045f, darkPaint)
    }

    private fun drawStylizedPortrait(canvas: Canvas, w: Float, h: Float) {
        val coatPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1E1B4B.toInt() }
        val shirtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val skinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF3C6A5.toInt() }
        val hairPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2D1B14.toInt() }

        // Shoulders / blazer
        val torso = Path().apply {
            moveTo(w * 0.22f, h * 0.92f)
            quadTo(w * 0.26f, h * 0.64f, w * 0.5f, h * 0.62f)
            quadTo(w * 0.74f, h * 0.64f, w * 0.78f, h * 0.92f)
            close()
        }
        canvas.drawPath(torso, coatPaint)
        // Collar
        val collar = Path().apply {
            moveTo(w * 0.41f, h * 0.63f)
            lineTo(w * 0.5f, h * 0.82f)
            lineTo(w * 0.59f, h * 0.63f)
            close()
        }
        canvas.drawPath(collar, shirtPaint)
        // Neck & Head
        canvas.drawRoundRect(RectF(w * 0.44f, h * 0.50f, w * 0.56f, h * 0.66f), w * 0.04f, w * 0.04f, skinPaint)
        canvas.drawOval(RectF(w * 0.34f, h * 0.24f, w * 0.66f, h * 0.57f), hairPaint)
        canvas.drawOval(RectF(w * 0.37f, h * 0.27f, w * 0.63f, h * 0.55f), skinPaint)
        // Hair fringe
        canvas.drawArc(RectF(w * 0.36f, h * 0.22f, w * 0.64f, h * 0.42f), 180f, 180f, true, hairPaint)
    }

    private fun drawRetroCamera(canvas: Canvas, w: Float, h: Float) {
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1F2937.toInt() }
        val silverPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE5E7EB.toInt() }
        val lensOuter = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111827.toInt() }
        val lensGlass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF6D28D9.toInt() }

        canvas.drawRoundRect(RectF(w * 0.2f, h * 0.34f, w * 0.8f, h * 0.72f), w * 0.05f, w * 0.05f, bodyPaint)
        canvas.drawRoundRect(RectF(w * 0.2f, h * 0.34f, w * 0.8f, h * 0.45f), w * 0.05f, w * 0.05f, silverPaint)
        canvas.drawRoundRect(RectF(w * 0.38f, h * 0.27f, w * 0.62f, h * 0.36f), w * 0.03f, w * 0.03f, silverPaint)
        canvas.drawCircle(w * 0.5f, h * 0.54f, w * 0.15f, silverPaint)
        canvas.drawCircle(w * 0.5f, h * 0.54f, w * 0.125f, lensOuter)
        canvas.drawCircle(w * 0.5f, h * 0.54f, w * 0.08f, lensGlass)
        canvas.drawCircle(w * 0.47f, h * 0.51f, w * 0.025f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x99FFFFFF.toInt() })
    }
}
