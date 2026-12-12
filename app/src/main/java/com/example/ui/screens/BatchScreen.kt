package com.example.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.editor.ExportFormat
import com.example.ui.components.CheckerboardBackground
import com.example.ui.viewmodel.BatchBackgroundPreset
import com.example.ui.viewmodel.BatchItem
import com.example.ui.viewmodel.BatchUiState

@Composable
fun BatchScreen(
    batchState: BatchUiState,
    isPremium: Boolean,
    onBack: () -> Unit,
    onPickMultipleUris: (List<Uri>) -> Unit,
    onTrySampleBatch: () -> Unit,
    onCancelProcessing: () -> Unit,
    onRetryFailed: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onToggleSelectItem: (String) -> Unit,
    onToggleSelectAll: (Boolean) -> Unit,
    onToggleOriginalPreview: () -> Unit,
    onSelectBgPreset: (BatchBackgroundPreset) -> Unit,
    onSelectExportFormat: (ExportFormat) -> Unit,
    onExportAll: (Activity?) -> Unit,
    onOpenItemInEditor: (BatchItem) -> Unit,
    onUpgradePro: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val maxPick = if (isPremium) 12 else 4
    val multiPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = maxPick)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onPickMultipleUris(uris)
        }
    }

    val allSelected = batchState.items.isNotEmpty() && batchState.items.all { it.isSelected }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("batch_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = "Batch BG Remover",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isPremium) "Pro: up to 12 photos simultaneously" else "Free: up to 4 photos (Pro unlocks 12)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (!isPremium) {
                Surface(
                    onClick = onUpgradePro,
                    shape = RoundedCornerShape(999.dp),
                    color = Color(0xFFFEF3C7),
                    modifier = Modifier.testTag("batch_upgrade_pro")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.WorkspacePremium, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                        Text("12+", style = MaterialTheme.typography.labelMedium, color = Color(0xFF92400E))
                    }
                }
            } else if (batchState.items.isNotEmpty()) {
                IconButton(
                    onClick = onClearQueue,
                    enabled = !batchState.isRunning && !batchState.isExporting,
                    modifier = Modifier.testTag("batch_clear_queue")
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear batch queue")
                }
            }
        }

        // Primary Pick / Cancel / Export Action Bar
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (batchState.isRunning) {
                Button(
                    onClick = onCancelProcessing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("batch_cancel_button")
                ) {
                    Icon(Icons.Default.StopCircle, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Cancel Batch")
                }
            } else {
                Button(
                    onClick = {
                        multiPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !batchState.isExporting,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("batch_pick_button")
                ) {
                    Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (batchState.items.isEmpty()) "Select Photos" else "Add Photos")
                }
            }

            OutlinedButton(
                onClick = { onExportAll(activity) },
                enabled = !batchState.isRunning && !batchState.isExporting && batchState.selectedCompletedCount > 0,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("batch_export_all_button")
            ) {
                if (batchState.isExporting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Download, contentDescription = null)
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (batchState.selectedCompletedCount > 0) {
                        "Export (${batchState.selectedCompletedCount})"
                    } else {
                        "Export"
                    },
                    maxLines = 1
                )
            }
        }

        // Live Progress & Status Card
        AnimatedVisibility(visible = batchState.isRunning || batchState.isExporting || batchState.message != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = batchState.message ?: "Processing queue...",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        if (batchState.failedCount > 0 && !batchState.isRunning) {
                            TextButton(
                                onClick = onRetryFailed,
                                modifier = Modifier.testTag("batch_retry_failed_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Retry (${batchState.failedCount})")
                            }
                        }
                    }
                    if (batchState.isRunning || batchState.isExporting) {
                        val prog = if (batchState.isExporting) batchState.exportProgress else batchState.overallProgress
                        LinearProgressIndicator(
                            progress = { prog.coerceIn(0.05f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }
        }

        if (batchState.items.isEmpty()) {
            // Empty State with Instant 3-Photo Studio Sample Batch Option
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 16.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(76.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.FilterNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Text(
                        "Simultaneous Multi-Photo Cutout",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        "Pick multiple portraits, sneakers, or product shots from your gallery. " +
                            "AI removes all backgrounds concurrently, applies a unified backdrop, and exports crisp PNGs in one tap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onTrySampleBatch,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("batch_try_sample_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Try 3-Photo Sample Batch")
                    }
                }
            }
        } else {
            // Unified Batch Background Strip
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Batch Background", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = batchState.showOriginalPreview,
                            onClick = onToggleOriginalPreview,
                            label = { Text(if (batchState.showOriginalPreview) "Original" else "Cutouts") },
                            leadingIcon = { Icon(Icons.Default.Compare, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("batch_compare_toggle")
                        )
                        FilterChip(
                            selected = allSelected,
                            onClick = { onToggleSelectAll(!allSelected) },
                            label = { Text(if (allSelected) "Deselect" else "Select All") }
                        )
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(BatchBackgroundPreset.entries, key = { it.name }) { preset ->
                        val active = batchState.selectedBgPreset == preset
                        Surface(
                            onClick = { onSelectBgPreset(preset) },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                width = if (active) 2.dp else 1.dp,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
                            ),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.testTag("batch_bg_${preset.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                ) {
                                    when (preset) {
                                        BatchBackgroundPreset.TRANSPARENT -> CheckerboardBackground(
                                            modifier = Modifier.fillMaxSize(),
                                            cellSizeDp = 5f
                                        )
                                        BatchBackgroundPreset.BLUR_ORIGINAL -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.BlurOn, contentDescription = null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                        }
                                        BatchBackgroundPreset.SUNSET_GRADIENT -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Brush.linearGradient(listOf(Color(preset.primaryColor), Color(preset.secondaryColor))))
                                        )
                                        else -> Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(Color(preset.primaryColor))
                                        )
                                    }
                                }
                                Text(preset.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }

            // Export Format Chips + Clear Queue
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ExportFormat.entries.forEach { fmt ->
                        FilterChip(
                            selected = batchState.exportFormat == fmt,
                            onClick = { onSelectExportFormat(fmt) },
                            label = { Text(fmt.extension.uppercase()) }
                        )
                    }
                }
                if (!batchState.isRunning && !batchState.isExporting) {
                    TextButton(
                        onClick = onClearQueue,
                        modifier = Modifier.testTag("batch_clear_all_text")
                    ) {
                        Text("Clear (${batchState.items.size})")
                    }
                }
            }

            // Batch Results Grid
            LazyVerticalGrid(
                columns = GridCells.Adaptive(152.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(batchState.items, key = { it.id }) { item ->
                    BatchResultCard(
                        item = item,
                        showOriginal = batchState.showOriginalPreview,
                        canRemove = !batchState.isRunning && !batchState.isExporting,
                        onToggleSelect = { onToggleSelectItem(item.id) },
                        onOpenEditor = { onOpenItemInEditor(item) },
                        onRemove = { onRemoveItem(item.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BatchResultCard(
    item: BatchItem,
    showOriginal: Boolean,
    canRemove: Boolean,
    onToggleSelect: () -> Unit,
    onOpenEditor: () -> Unit,
    onRemove: () -> Unit
) {
    val borderColor = when {
        item.isFailed -> MaterialTheme.colorScheme.error
        item.isSelected && item.isCompleted -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
    }

    OutlinedCard(
        onClick = { if (item.isCompleted) onOpenEditor() },
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(if (item.isSelected && item.isCompleted) 2.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("batch_card_${item.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(146.dp)
            ) {
                CheckerboardBackground(modifier = Modifier.fillMaxSize())

                val displayBmp = if (showOriginal) item.source ?: item.cutout else item.cutout ?: item.source
                if (displayBmp != null) {
                    Image(
                        bitmap = displayBmp.asImageBitmap(),
                        contentDescription = item.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Processing Overlay
                if (item.isProcessing) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }

                // Top-Left Selection Checkbox for completed items
                if (item.isCompleted) {
                    Surface(
                        onClick = onToggleSelect,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.45f),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(32.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (item.isSelected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (item.isSelected) "Selected for export" else "Not selected",
                                tint = if (item.isSelected) Color(0xFF10B981) else Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                } else if (item.isFailed) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                            .size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.ErrorOutline,
                                contentDescription = "Failed",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Top-Right Remove Button
                if (canRemove) {
                    Surface(
                        onClick = onRemove,
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.48f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove from batch",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                // Bottom-Right Quick Edit Badge
                if (item.isCompleted) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.88f),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                            Text("Edit", style = MaterialTheme.typography.labelSmall, color = Color.White)
                        }
                    }
                }
            }

            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = item.status,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (item.isFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
