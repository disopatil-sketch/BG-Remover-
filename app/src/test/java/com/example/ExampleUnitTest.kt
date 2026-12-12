package com.example

import com.example.ai.AlphaMattingRefiner
import com.example.ui.viewmodel.BatchItem
import com.example.ui.viewmodel.BatchItemStatus
import com.example.ui.viewmodel.BatchUiState
import org.junit.Assert.*
import org.junit.Test

/**
 * Example local unit test, which will execute on the development machine (host).
 *
 * See [testing documentation](http://d.android.com/tools/testing).
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun batchState_tracksProgressAndSelection() {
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
  }

  @Test
  fun guidedFilter_snapsBlurryMaskToRgbEdge() {
    val w = 32
    val h = 32
    // Left half warm wall (background), right half crisp white shirt (foreground)
    val pixels = IntArray(w * h) { idx ->
      val x = idx % w
      if (x < 16) 0xFFD49A6A.toInt() else 0xFFF5F5F8.toInt()
    }
    // Blurry coarse mask centered at x=16
    val rawMask = FloatArray(w * h) { idx ->
      val x = idx % w
      ((x - 10f) / 12f).coerceIn(0f, 1f)
    }
    val refined = AlphaMattingRefiner.fastGuidedFilterRgb(
      pixels = pixels,
      mask = rawMask,
      width = w,
      height = h,
      radius = 4,
      eps = 0.002f,
      subsample = 1
    )
    assertEquals(w * h, refined.size)
    assertTrue(refined.all { !it.isNaN() && it in 0f..1f })
    // Verify the RGB Guided Filter snaps the blurry ramp onto the crisp x=15|16 RGB edge
    val bgEdgeIdx = 16 * w + 15
    val fgEdgeIdx = 16 * w + 16
    val rawJump = rawMask[fgEdgeIdx] - rawMask[bgEdgeIdx]
    val refinedJump = refined[fgEdgeIdx] - refined[bgEdgeIdx]
    assertTrue("Expected bg edge pulled down: ${refined[bgEdgeIdx]} < ${rawMask[bgEdgeIdx]}", refined[bgEdgeIdx] < rawMask[bgEdgeIdx])
    assertTrue("Expected fg edge pulled up: ${refined[fgEdgeIdx]} > ${rawMask[fgEdgeIdx]}", refined[fgEdgeIdx] > rawMask[fgEdgeIdx])
    assertTrue("Expected >3x sharper edge jump: $refinedJump vs $rawJump", refinedJump > rawJump * 3f)
  }

  @Test
  fun fourKExportDefaults_preserveOriginalDimensionsAndTransparency() {
    val exportState = com.example.ui.viewmodel.ExportUiState()
    assertEquals(com.example.editor.ExportFormat.PNG, exportState.format)
    assertEquals(com.example.editor.ExportResolution.ORIGINAL_4K, exportState.resolution)
    assertEquals(4096, exportState.resolution.maxDim)
    assertEquals(100, exportState.qualityPercent)

    val editor4K = com.example.ui.viewmodel.EditorUiState(
      originalWidth = 3840,
      originalHeight = 2160
    )
    assertEquals(3840 to 2160, editor4K.maxExportDimensions)

    val smallMask = FloatArray(8 * 8) { idx -> if (idx % 8 >= 4) 1f else 0f }
    val upscaled = AlphaMattingRefiner.bilinearScaleMask(smallMask, 8, 8, 32, 32)
    assertEquals(32 * 32, upscaled.size)
    assertTrue(upscaled.all { !it.isNaN() && it in 0f..1f })
    assertEquals(0f, upscaled[16 * 32 + 2], 0.001f)
    assertEquals(1f, upscaled[16 * 32 + 29], 0.001f)
  }
}
