package com.example.ui.screens

import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ads.AdManager
import com.example.core.BackgroundTemplate
import com.example.core.TemplateCatalog
import com.example.core.TemplateCategory
import com.example.core.localizedString
import com.example.R
import com.example.editor.ExportFormat
import com.example.editor.ExportResolution
import com.example.ui.components.CheckerboardBackground
import com.example.ui.viewmodel.ExportUiState

@Composable
fun TemplatesScreen(
    isPremium: Boolean,
    rewardedCredits: Int,
    onSelectTemplate: (BackgroundTemplate) -> Unit,
    onGrantRewardedCredit: () -> Unit,
    onOpenPremium: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var selectedCategory by remember { mutableStateOf<TemplateCategory?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val filtered = remember(selectedCategory) {
        if (selectedCategory == null) TemplateCatalog.allTemplates
        else TemplateCatalog.allTemplates.filter { it.category == selectedCategory }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Background Templates", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Passport, E-commerce, Social, YouTube & Festivals",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!isPremium) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(999.dp)
                ) {
                    Text(
                        text = "$rewardedCredits Credits",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        statusBanner?.let { msg ->
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(msg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(10.dp))
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text("All") }
                )
            }
            items(TemplateCategory.entries, key = { it.name }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat.title) }
                )
            }
        }

        LazyVerticalGrid(
            columns = GridCells.Adaptive(155.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f)
        ) {
            items(filtered, key = { it.id }) { template ->
                val locked = template.isPremium && !isPremium
                OutlinedCard(
                    onClick = {
                        if (!locked) {
                            onSelectTemplate(template)
                        } else {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    onGrantRewardedCredit()
                                    onSelectTemplate(template)
                                },
                                onUnavailableOrClosed = { err ->
                                    statusBanner = err ?: "Unlock Pro or wait for rewarded ad to use ${template.title}."
                                    if (err == null) onOpenPremium()
                                }
                            )
                        }
                    },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("template_${template.id}")
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(132.dp)
                        ) {
                            if (template.drawableResId != null) {
                                Image(
                                    painter = painterResource(template.drawableResId),
                                    contentDescription = template.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(template.primaryColor), Color(template.secondaryColor))
                                            )
                                        )
                                )
                            }

                            Surface(
                                color = Color.Black.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = template.aspectLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }

                            if (locked) {
                                Surface(
                                    color = Color(0xFFF59E0B),
                                    shape = RoundedCornerShape(999.dp),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                        Text("PRO", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                    }
                                }
                            }
                        }

                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = template.title,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = template.category.title,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExportScreen(
    previewBitmap: Bitmap?,
    exportState: ExportUiState,
    isPremium: Boolean,
    rewardedCredits: Int,
    outputDimensions: Pair<Int, Int>? = null,
    onBack: () -> Unit,
    onSelectFormat: (ExportFormat) -> Unit,
    onSelectResolution: (ExportResolution) -> Unit,
    onQualityChange: (Int) -> Unit,
    onSaveGallery: (Activity?) -> Unit,
    onSaveProject: () -> Unit,
    onShare: (Activity?, String?) -> Unit,
    onWatchRewardedForCredit: () -> Unit,
    onOpenPremium: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    var rewardedInfo by remember { mutableStateOf<String?>(null) }

    val resolvedDims = remember(outputDimensions, previewBitmap, exportState.resolution) {
        val baseW = outputDimensions?.first ?: previewBitmap?.width ?: 0
        val baseH = outputDimensions?.second ?: previewBitmap?.height ?: 0
        if (baseW <= 0 || baseH <= 0) null
        else {
            val longest = maxOf(baseW, baseH)
            if (longest <= exportState.resolution.maxDim) {
                baseW to baseH
            } else {
                val ratio = exportState.resolution.maxDim.toFloat() / longest.toFloat()
                (baseW * ratio).toInt().coerceAtLeast(1) to (baseH * ratio).toInt().coerceAtLeast(1)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to editor")
            }
            Text("Export & Share", style = MaterialTheme.typography.headlineMedium)
        }

        // Preview Box
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(22.dp))
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
        ) {
            CheckerboardBackground(modifier = Modifier.fillMaxSize())
            if (previewBitmap != null) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Final export preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Exact Output Quality Summary Pill
        if (resolvedDims != null) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    val qualityBadge = if (exportState.format == ExportFormat.PNG) {
                        "Lossless True Transparent PNG • Halo-Free"
                    } else {
                        "${exportState.format.label} • ${exportState.qualityPercent}% Quality"
                    }
                    Text(
                        text = "${resolvedDims.first} × ${resolvedDims.second} px • $qualityBadge",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Format Picker
        Text("Format", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportFormat.entries.forEach { fmt ->
                FilterChip(
                    selected = exportState.format == fmt,
                    onClick = { onSelectFormat(fmt) },
                    label = { Text(fmt.label) }
                )
            }
        }

        // Resolution Picker
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Resolution", style = MaterialTheme.typography.titleMedium)
            if (exportState.resolution == ExportResolution.ORIGINAL_4K) {
                Text(
                    text = "Original Size • No Resize",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ExportResolution.entries.forEach { res ->
                FilterChip(
                    selected = exportState.resolution == res,
                    onClick = { onSelectResolution(res) },
                    label = {
                        Text(if (res.isPro && !isPremium) "${res.label} (Pro)" else res.label)
                    }
                )
            }
        }

        if (exportState.resolution.isPro && !isPremium && rewardedCredits <= 0) {
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Watch a short video ad for 1 free 4K export, or go Pro.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Button(
                        onClick = {
                            AdManager.showRewardedAd(
                                activity = activity,
                                onRewardEarned = {
                                    onWatchRewardedForCredit()
                                    rewardedInfo = "Unlocked 1 free 4K export credit!"
                                },
                                onUnavailableOrClosed = { err ->
                                    rewardedInfo = err ?: "Ad dismissed before reward."
                                }
                            )
                        }
                    ) {
                        Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Watch Ad")
                    }
                }
            }
        }

        if (exportState.format != ExportFormat.PNG) {
            Column {
                Text("Compression Quality: ${exportState.qualityPercent}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = exportState.qualityPercent.toFloat(),
                    onValueChange = { onQualityChange(it.toInt()) },
                    valueRange = 50f..100f
                )
            }
        }

        // Primary Save Actions
        Button(
            onClick = { onSaveGallery(activity) },
            enabled = !exportState.isWorking && previewBitmap != null,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("export_save_gallery_button")
        ) {
            if (exportState.isWorking) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(localizedString(R.string.export_save_gallery), fontWeight = FontWeight.Bold)
            }
        }

        OutlinedButton(
            onClick = onSaveProject,
            enabled = previewBitmap != null,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("export_save_project_button")
        ) {
            Icon(Icons.Default.BookmarkAdd, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(localizedString(R.string.export_save_project))
        }

        // Messages
        val statusMsg = rewardedInfo ?: exportState.message
        statusMsg?.let { msg ->
            Surface(
                color = Color(0xFFD1FAE5),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF065F46))
                    Text(msg, style = MaterialTheme.typography.bodySmall, color = Color(0xFF065F46))
                }
            }
        }
        exportState.error?.let { err ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.weight(1f))
                    TextButtonOrPro(onClick = onOpenPremium)
                }
            }
        }

        // Direct Share Targets
        Text("Direct Share", style = MaterialTheme.typography.titleMedium)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ShareTargetButton("WhatsApp", modifier = Modifier.weight(1f)) {
                onShare(activity, "com.whatsapp")
            }
            ShareTargetButton("Instagram", modifier = Modifier.weight(1f)) {
                onShare(activity, "com.instagram.android")
            }
            ShareTargetButton("Facebook", modifier = Modifier.weight(1f)) {
                onShare(activity, "com.facebook.katana")
            }
            ShareTargetButton("More", modifier = Modifier.weight(1f)) {
                onShare(activity, null)
            }
        }
    }
}

@Composable
private fun TextButtonOrPro(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) {
        Icon(Icons.Default.WorkspacePremium, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Pro")
    }
}

@Composable
private fun ShareTargetButton(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .height(56.dp)
            .testTag("share_${label.lowercase()}")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(Icons.Default.Share, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}
