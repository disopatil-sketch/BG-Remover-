package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.editor.BitmapEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CloudAiEngine"

data class SubjectAnalysis(
    val subjectCategory: String,
    val subjectLabel: String,
    val edgeComplexity: String,
    val recommendedBackdrop: String,
    val lightingTip: String
)

sealed interface CloudAiResult<out T> {
    data class Success<T>(val data: T) : CloudAiResult<T>
    data class Error(val message: String) : CloudAiResult<Nothing>
}

class CloudAiEngine {

    private val analysisSchema = Schema.obj(
        properties = mapOf(
            "subjectCategory" to Schema.enumeration(
                values = listOf("Person", "Product", "Animal", "Vehicle", "Object"),
                description = "Primary subject category detected in the image"
            ),
            "subjectLabel" to Schema.string(description = "Short 2-4 word label of the foreground subject"),
            "edgeComplexity" to Schema.enumeration(
                values = listOf("Smooth", "Moderate", "Fine Hair & Fur"),
                description = "Complexity of foreground boundaries"
            ),
            "recommendedBackdrop" to Schema.string(description = "Recommended background style in under 8 words"),
            "lightingTip" to Schema.string(description = "Short lighting or shadow tip in under 12 words")
        )
    )

    private val analysisModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = analysisSchema
            }
        )
    }

    private val imageEditModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-nano-banana-2.1",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.IMAGE)
            }
        )
    }

    suspend fun analyzeSubject(bitmap: Bitmap): CloudAiResult<SubjectAnalysis> {
        return try {
            val scaled = BitmapEngine.downscaleIfNeeded(bitmap, 768)
            val response = withTimeout(45_000L) {
                analysisModel.generateContent(
                    content {
                        image(scaled)
                        text(
                            "Identify the main foreground subject, evaluate edge/hair detail complexity, " +
                                "and suggest a studio background style and lighting tip."
                        )
                    }
                )
            }
            val jsonStr = response.text ?: throw IllegalStateException("Gemini returned empty analysis.")
            val json = JSONObject(jsonStr)
            CloudAiResult.Success(
                SubjectAnalysis(
                    subjectCategory = json.optString("subjectCategory", "Object"),
                    subjectLabel = json.optString("subjectLabel", "Detected Subject"),
                    edgeComplexity = json.optString("edgeComplexity", "Moderate"),
                    recommendedBackdrop = json.optString("recommendedBackdrop", "Clean sunlit studio backdrop"),
                    lightingTip = json.optString("lightingTip", "Add a soft drop shadow for studio depth.")
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Subject analysis timed out", e)
            CloudAiResult.Error("Cloud AI analysis timed out after 45 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Cloud AI subject analysis failed", e)
            CloudAiResult.Error(e.localizedMessage ?: "Cloud AI analysis failed.")
        }
    }

    suspend fun replaceBackgroundWithGemini(
        subjectOrSource: Bitmap,
        backgroundPrompt: String
    ): CloudAiResult<Bitmap> {
        return try {
            val scaled = BitmapEngine.downscaleIfNeeded(subjectOrSource, 1024)
            val response = withTimeout(60_000L) {
                imageEditModel.generateContent(
                    content {
                        image(scaled)
                        text(
                            "Keep the exact foreground subject, face, hair, clothing, and product details completely unchanged. " +
                                "Replace only the background with: $backgroundPrompt. " +
                                "Match natural lighting, shadows, and perspective cleanly."
                        )
                    }
                )
            }
            val img = response.candidates.firstOrNull()
                ?.content?.parts?.filterIsInstance<ImagePart>()
                ?.firstOrNull()?.image
            if (img != null) {
                CloudAiResult.Success(img)
            } else {
                CloudAiResult.Error("Gemini did not return an edited image.")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI background replacement timed out", e)
            CloudAiResult.Error("Cloud AI background replacement timed out after 60 seconds.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI background replacement failed", e)
            CloudAiResult.Error(e.localizedMessage ?: "Cloud AI background replacement failed.")
        }
    }
}
