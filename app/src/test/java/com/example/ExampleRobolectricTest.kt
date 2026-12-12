package com.example

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.core.SampleAssets
import com.example.editor.BitmapEngine
import com.example.editor.EditorAdjustments
import com.example.ui.viewmodel.BatchBackgroundPreset
import com.example.ui.viewmodel.BatchItem
import com.example.ui.viewmodel.BatchItemStatus
import com.example.ui.viewmodel.BatchUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read app name string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("BG Remover", appName)
  }

  @Test
  fun `sample bitmap and alpha brush stroke modify mask cleanly`() {
    val bmp = SampleAssets.generateSampleBitmap("sample_sneaker", 128)
    assertEquals(128, bmp.width)
    val mask = FloatArray(128 * 128) { 1f }
    BitmapEngine.applyBrushStroke(
      mask = mask,
      width = 128,
      height = 128,
      centerX = 64f,
      centerY = 64f,
      radiusPx = 12f,
      erase = true
    )
    assertTrue(mask[64 * 128 + 64] < 0.1f)
    val cutout: Bitmap = BitmapEngine.applyAlphaMask(bmp, mask)
    assertEquals(128, cutout.width)
  }

  @Test
  fun `batch ui state tracks progress selection and preset compositing`() {
    val items = listOf(
      BatchItem(id = "1", label = "Photo 1", statusType = BatchItemStatus.COMPLETED, isSelected = true),
      BatchItem(id = "2", label = "Photo 2", statusType = BatchItemStatus.COMPLETED, isSelected = false),
      BatchItem(id = "3", label = "Photo 3", statusType = BatchItemStatus.FAILED, isSelected = true),
      BatchItem(id = "4", label = "Photo 4", statusType = BatchItemStatus.PROCESSING, isSelected = true)
    )
    val state = BatchUiState(items = items, isRunning = true)
    assertEquals(2, state.completedCount)
    assertEquals(1, state.failedCount)
    assertEquals(1, state.selectedCompletedCount)
    assertEquals(0.75f, state.overallProgress, 0.001f)

    val src = SampleAssets.generateSampleBitmap("sample_portrait", 64)
    val mask = FloatArray(64 * 64) { idx -> if (idx % 64 in 16..48) 1f else 0f }
    val preset = BatchBackgroundPreset.PURE_WHITE
    val composed = BitmapEngine.composeFinalBitmap(
      source = src,
      alphaMask = mask,
      bgMode = preset.bgMode,
      solidColor = preset.primaryColor,
      gradientColors = preset.primaryColor to preset.secondaryColor,
      bgBitmap = null,
      adjustments = EditorAdjustments()
    )
    assertEquals(64, composed.width)
    assertEquals(64, composed.height)
  }
}
