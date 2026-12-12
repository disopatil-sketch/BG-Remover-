package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.localizedString
import com.example.editor.BackgroundMode
import com.example.editor.CropAspect
import com.example.editor.EditorAdjustments
import com.example.ui.components.BeforeAfterComparisonSlider
import com.example.ui.components.CheckerboardBackground
import com.example.ui.viewmodel.EditorToolTab
import com.example.ui.viewmodel.EditorUiState
import kotlin.math.min

@Composable
fun EditorScreen(
    uiState: EditorUiState,
    cloudAiConsentGranted: Boolean,
    onRequestCloudConsent: () -> Unit,
    onBack: () -> Unit,
    onNavigateExport: () -> Unit,
    onSelectTool: (EditorToolTab) -> Unit,
    onBrushSizeChange: (Float) -> Unit,
    onBeginBrushStroke: () -> Unit,
    onApplyBrushPoint: (Float, Float, Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onBgTransparent: () -> Unit,
    onBgSolidColor: (Int) -> Unit,
    onBgGradient: (Int, Int) -> Unit,
    onBgBlur: (Int) -> Unit,
    onBgCustomUri: (Uri) -> Unit,
    onBgPresetDrawable: (Int, String) -> Unit,
    onToggleFavoriteBg: (String, Int, Int) -> Unit,
    onUpdateAdjustments: ((EditorAdjustments) -> EditorAdjustments) -> Unit,
    onAnalyzeCloudSubject: () -> Unit,
    onGenerateAiBg: (String) -> Unit
) {
    var compareMode by remember { mutableStateOf(false) }
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
    var aiPrompt by remember { mutableStateOf("Sunlit minimalist Scandinavian photo studio with soft shadows") }

    val customBgPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onBgCustomUri) }

    val sourceBmp = uiState.sourceBitmap
    val composedBmp = uiState.composedBitmap

    if (sourceBmp == null || composedBmp == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Select an image first to open the Background Editor.")
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Editor Bar
        Surface(tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("editor_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    IconButton(onClick = onUndo, enabled = uiState.canUndo, modifier = Modifier.testTag("editor_undo")) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = onRedo, enabled = uiState.canRedo, modifier = Modifier.testTag("editor_redo")) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(
                        onClick = { compareMode = !compareMode },
                        modifier = Modifier.testTag("editor_compare_toggle")
                    ) {
                        Icon(
                            Icons.Default.Compare,
                            contentDescription = "Before and after compare",
                            tint = if (compareMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Button(
                    onClick = onNavigateExport,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("editor_export_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Export")
                }
            }
        }

        // Canvas Preview Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(22.dp))
                .clipToBounds()
                .onSizeChanged { boxSize = it }
        ) {
            if (compareMode) {
                BeforeAfterComparisonSlider(
                    beforeBitmap = sourceBmp,
                    afterBitmap = composedBmp,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val isBrushTool = uiState.activeTool == EditorToolTab.ERASE || uiState.activeTool == EditorToolTab.RESTORE
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isBrushTool, uiState.activeTool, composedBmp.width, composedBmp.height) {
                            if (isBrushTool) {
                                // Single finger paints Erase/Restore; two fingers pinch-zoom/pan
                                awaitEachGesture {
                                    val first = awaitFirstDown(requireUnconsumed = false)
                                    var strokeStarted = false
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        if (pressed.size >= 2) {
                                            val zoom = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            panOffset = if (zoomScale > 1f) panOffset + pan else Offset.Zero
                                            event.changes.forEach { it.consume() }
                                        } else {
                                            val change = pressed.first()
                                            if (!strokeStarted) {
                                                onBeginBrushStroke()
                                                strokeStarted = true
                                            }
                                            val p = change.position
                                            val bw = boxSize.width.toFloat().coerceAtLeast(1f)
                                            val bh = boxSize.height.toFloat().coerceAtLeast(1f)
                                            // Map screen tap back through zoom/pan & Fit aspect ratio
                                            val centeredX = (p.x - bw / 2f - panOffset.x) / zoomScale + bw / 2f
                                            val centeredY = (p.y - bh / 2f - panOffset.y) / zoomScale + bh / 2f
                                            val imgAspect = composedBmp.width.toFloat() / composedBmp.height.toFloat()
                                            val boxAspect = bw / bh
                                            val drawW: Float
                                            val drawH: Float
                                            if (imgAspect > boxAspect) {
                                                drawW = bw
                                                drawH = bw / imgAspect
                                            } else {
                                                drawH = bh
                                                drawW = bh * imgAspect
                                            }
                                            val left = (bw - drawW) / 2f
                                            val top = (bh - drawH) / 2f
                                            val normX = (centeredX - left) / drawW
                                            val normY = (centeredY - top) / drawH
                                            if (normX in 0f..1f && normY in 0f..1f) {
                                                onApplyBrushPoint(
                                                    normX,
                                                    normY,
                                                    uiState.activeTool == EditorToolTab.ERASE
                                                )
                                            }
                                            change.consume()
                                        }
                                    }
                                    if (first.pressed) Unit
                                }
                            } else {
                                awaitEachGesture {
                                    awaitFirstDown(requireUnconsumed = false)
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val pressed = event.changes.filter { it.pressed }
                                        if (pressed.isEmpty()) break
                                        if (pressed.size >= 2) {
                                            val zoom = event.calculateZoom()
                                            val pan = event.calculatePan()
                                            zoomScale = (zoomScale * zoom).coerceIn(1f, 4f)
                                            panOffset = if (zoomScale > 1f) panOffset + pan else Offset.Zero
                                            event.changes.forEach { it.consume() }
                                        } else {
                                            val pan = event.calculatePan()
                                            if (zoomScale > 1f) {
                                                panOffset += pan
                                                event.changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    CheckerboardBackground(modifier = Modifier.fillMaxSize())
                    Image(
                        bitmap = composedBmp.asImageBitmap(),
                        contentDescription = "Edited cutout canvas",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(
                                scaleX = zoomScale,
                                scaleY = zoomScale,
                                translationX = panOffset.x,
                                translationY = panOffset.y
                            )
                    )
                }

                // Engine & Zoom Badge
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = uiState.engineUsed,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    if (zoomScale > 1.05f) {
                        Surface(
                            onClick = { zoomScale = 1f; panOffset = Offset.Zero },
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "${String.format("%.1fx", zoomScale)} Reset",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                // Cloud AI Insights chip (top-right)
                Surface(
                    onClick = {
                        if (!cloudAiConsentGranted) onRequestCloudConsent() else onAnalyzeCloudSubject()
                    },
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .testTag("editor_cloud_analyze_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (uiState.isAnalyzingCloud) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                        }
                        Text(
                            text = uiState.subjectAnalysis?.subjectCategory ?: "AI Detect",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        // Tool Tab Bar
        val tabs = EditorToolTab.entries
        TabRow(selectedTabIndex = tabs.indexOf(uiState.activeTool)) {
            tabs.forEach { tab ->
                val label = when (tab) {
                    EditorToolTab.ERASE -> localizedString(R.string.tab_erase)
                    EditorToolTab.RESTORE -> localizedString(R.string.tab_restore)
                    EditorToolTab.BACKGROUND -> localizedString(R.string.tab_background)
                    EditorToolTab.ADJUST -> localizedString(R.string.tab_adjust)
                    EditorToolTab.EFFECTS -> localizedString(R.string.tab_effects)
                }
                Tab(
                    selected = uiState.activeTool == tab,
                    onClick = { onSelectTool(tab) },
                    text = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
                )
            }
        }

        // Active Tool Controls Panel
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (uiState.activeTool) {
                    EditorToolTab.ERASE,
                    EditorToolTab.RESTORE -> {
                        val isErase = uiState.activeTool == EditorToolTab.ERASE
                        Text(
                            text = if (isErase) "Drag finger on image to erase background. Pinch with 2 fingers to zoom."
                            else "Drag finger on image to restore erased subject details. Pinch to zoom.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                if (isErase) Icons.Default.CleaningServices else Icons.Default.Brush,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text("Brush Size: ${uiState.brushSizePx.toInt()}", style = MaterialTheme.typography.labelMedium)
                            Slider(
                                value = uiState.brushSizePx,
                                onValueChange = onBrushSizeChange,
                                valueRange = 12f..110f,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    EditorToolTab.BACKGROUND -> {
                        BackgroundControlsPanel(
                            uiState = uiState,
                            aiPrompt = aiPrompt,
                            onAiPromptChange = { aiPrompt = it },
                            cloudAiConsentGranted = cloudAiConsentGranted,
                            onRequestCloudConsent = onRequestCloudConsent,
                            onBgTransparent = onBgTransparent,
                            onBgSolidColor = onBgSolidColor,
                            onBgGradient = onBgGradient,
                            onBgBlur = onBgBlur,
                            onPickCustomBg = {
                                customBgPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            onBgPresetDrawable = onBgPresetDrawable,
                            onToggleFavoriteBg = onToggleFavoriteBg,
                            onGenerateAiBg = { onGenerateAiBg(aiPrompt) }
                        )
                    }

                    EditorToolTab.ADJUST -> {
                        AdjustControlsPanel(
                            adj = uiState.adjustments,
                            onUpdate = onUpdateAdjustments
                        )
                    }

                    EditorToolTab.EFFECTS -> {
                        EffectsControlsPanel(
                            adj = uiState.adjustments,
                            onUpdate = onUpdateAdjustments
                        )
                    }
                }

                // Cloud AI subject insight banner if available or errored
                uiState.subjectAnalysis?.let { info ->
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "${info.subjectLabel} • ${info.edgeComplexity}",
                                style = MaterialTheme.typography.labelLarge
                            )
                            Text(
                                "Tip: ${info.recommendedBackdrop} — ${info.lightingTip}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
                uiState.cloudAnalysisError?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun BackgroundControlsPanel(
    uiState: EditorUiState,
    aiPrompt: String,
    onAiPromptChange: (String) -> Unit,
    cloudAiConsentGranted: Boolean,
    onRequestCloudConsent: () -> Unit,
    onBgTransparent: () -> Unit,
    onBgSolidColor: (Int) -> Unit,
    onBgGradient: (Int, Int) -> Unit,
    onBgBlur: (Int) -> Unit,
    onPickCustomBg: () -> Unit,
    onBgPresetDrawable: (Int, String) -> Unit,
    onToggleFavoriteBg: (String, Int, Int) -> Unit,
    onGenerateAiBg: () -> Unit
) {
    val solidSwatches = listOf(
        0xFFFFFFFF.toInt() to "White",
        0xFF0F172A.toInt() to "Obsidian",
        0xFF6D28D9.toInt() to "Violet",
        0xFFDCEEFB.toInt() to "Passport Blue",
        0xFFFEF3C7.toInt() to "Cream",
        0xFF10B981.toInt() to "Emerald",
        0xFFF43F5E.toInt() to "Coral"
    )
    val gradients = listOf(
        (0xFF6D28D9.toInt() to 0xFFC026D3.toInt()) to "Violet Glow",
        (0xFFEC4899.toInt() to 0xFFF59E0B.toInt()) to "Sunset",
        (0xFF1E1B4B.toInt() to 0xFF3B82F6.toInt()) to "Midnight",
        (0xFF059669.toInt() to 0xFF34D399.toInt()) to "Mint"
    )
    val presets = listOf(
        Triple(R.drawable.bg_preset_studio_1794675202366, "Sunlit Studio", 0xFFEDE9FE.toInt()),
        Triple(R.drawable.bg_preset_neon_1794675201309, "Neon Bokeh", 0xFF7C3AED.toInt()),
        Triple(R.drawable.bg_preset_sunset_1794675224176, "Sunset Hills", 0xFFF59E0B.toInt())
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            FilterChip(
                selected = uiState.bgMode == BackgroundMode.TRANSPARENT,
                onClick = onBgTransparent,
                label = { Text("Transparent") },
                leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        item {
            FilterChip(
                selected = uiState.bgMode == BackgroundMode.BLUR_ORIGINAL,
                onClick = { onBgBlur(uiState.adjustments.bgBlurRadius) },
                label = { Text("Blur BG") },
                leadingIcon = { Icon(Icons.Default.BlurOn, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        item {
            FilterChip(
                selected = uiState.bgMode == BackgroundMode.CUSTOM_IMAGE,
                onClick = onPickCustomBg,
                label = { Text("Custom Photo") },
                leadingIcon = { Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        item {
            IconButton(
                onClick = { onToggleFavoriteBg("Current Backdrop", uiState.solidColor, uiState.gradientColors.second) }
            ) {
                Icon(Icons.Default.Favorite, contentDescription = "Save favorite background", tint = MaterialTheme.colorScheme.primary)
            }
        }
    }

    if (uiState.bgMode == BackgroundMode.BLUR_ORIGINAL) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Blur Strength", style = MaterialTheme.typography.labelMedium)
            Slider(
                value = uiState.adjustments.bgBlurRadius.toFloat(),
                onValueChange = { onBgBlur(it.toInt()) },
                valueRange = 4f..28f,
                modifier = Modifier.weight(1f)
            )
        }
    }

    // Solid Colors & Gradients & Presets
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(presets, key = { it.second }) { (resId, label, accent) ->
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                    .clickable { onBgPresetDrawable(resId, label) }
            ) {
                Image(
                    painter = painterResource(resId),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        items(gradients, key = { it.second }) { (pair, label) ->
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(pair.first), Color(pair.second))))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onBgGradient(pair.first, pair.second) }
            )
        }
        items(solidSwatches, key = { it.second }) { (colorInt, _) ->
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(colorInt))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
                    .clickable { onBgSolidColor(colorInt) }
            )
        }
    }

    // Gemini AI Background Replacement
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = aiPrompt,
            onValueChange = onAiPromptChange,
            label = { Text("AI Background Prompt (Gemini)") },
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        Button(
            onClick = {
                if (!cloudAiConsentGranted) onRequestCloudConsent() else onGenerateAiBg()
            },
            enabled = !uiState.isGeneratingCloudBg && aiPrompt.isNotBlank(),
            modifier = Modifier.testTag("generate_ai_bg_button")
        ) {
            if (uiState.isGeneratingCloudBg) {
                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(Icons.Default.AutoFixHigh, contentDescription = "Generate AI background")
            }
        }
    }
    uiState.cloudBgError?.let { err ->
        Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun AdjustControlsPanel(
    adj: EditorAdjustments,
    onUpdate: ((EditorAdjustments) -> EditorAdjustments) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        OutlinedButton(onClick = { onUpdate { it.copy(rotationSteps = (it.rotationSteps + 1) % 4) } }) {
            Icon(Icons.Default.RotateRight, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Rotate")
        }
        OutlinedButton(onClick = { onUpdate { it.copy(flipHorizontal = !it.flipHorizontal) } }) {
            Icon(Icons.Default.Flip, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
            Text("Flip H")
        }
        OutlinedButton(onClick = { onUpdate { it.copy(flipVertical = !it.flipVertical) } }) {
            Text("Flip V")
        }
    }

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(CropAspect.entries, key = { it.name }) { aspect ->
            FilterChip(
                selected = adj.cropAspect == aspect,
                onClick = { onUpdate { it.copy(cropAspect = aspect) } },
                label = { Text(aspect.label) }
            )
        }
    }

    LabeledSlider("Brightness", adj.brightness, -60f..60f) { v -> onUpdate { it.copy(brightness = v) } }
    LabeledSlider("Contrast", adj.contrast, 0.6f..1.6f) { v -> onUpdate { it.copy(contrast = v) } }
    LabeledSlider("Saturation", adj.saturation, 0f..1.8f) { v -> onUpdate { it.copy(saturation = v) } }
    LabeledSlider("Sharpness", adj.sharpness, 0f..1f) { v -> onUpdate { it.copy(sharpness = v) } }
}

@Composable
private fun EffectsControlsPanel(
    adj: EditorAdjustments,
    onUpdate: ((EditorAdjustments) -> EditorAdjustments) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Drop Shadow", style = MaterialTheme.typography.titleSmall)
        Switch(
            checked = adj.shadowEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(shadowEnabled = enabled) } }
        )
    }
    if (adj.shadowEnabled) {
        LabeledSlider("Shadow Blur", adj.shadowRadius, 4f..36f) { v -> onUpdate { it.copy(shadowRadius = v) } }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Subject Outline (Sticker Glow)", style = MaterialTheme.typography.titleSmall)
        Switch(
            checked = adj.outlineEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(outlineEnabled = enabled) } }
        )
    }
    if (adj.outlineEnabled) {
        LabeledSlider("Outline Width", adj.outlineWidth, 4f..28f) { v -> onUpdate { it.copy(outlineWidth = v) } }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("Custom Frame Border", style = MaterialTheme.typography.titleSmall)
        Switch(
            checked = adj.borderEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(borderEnabled = enabled) } }
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(86.dp))
        Slider(value = value, onValueChange = onValueChange, valueRange = range, modifier = Modifier.weight(1f))
    }
}
