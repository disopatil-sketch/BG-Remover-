package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ai.LiveBgType
import com.example.ai.LiveVideoSegmenter
import com.example.editor.BitmapEngine
import com.example.ui.components.CheckerboardBackground
import com.example.ui.viewmodel.LiveVideoUiState
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.util.concurrent.Executors

private const val TAG = "LiveVideoScreen"

private data class LiveBgOption(
    val id: String,
    val label: String,
    val type: LiveBgType,
    val colorInt: Int? = null,
    val resId: Int? = null
)

@Composable
fun LiveVideoScreen(
    uiState: LiveVideoUiState,
    segmenter: LiveVideoSegmenter,
    onSelectBgType: (LiveBgType, Int, String) -> Unit,
    onSelectPresetBg: (Int, String) -> Unit,
    onSelectCustomBgUri: (Uri) -> Unit,
    onBlurRadiusChange: (Int) -> Unit,
    onFlipCamera: () -> Unit,
    onToggleRecord: () -> Unit,
    onAppendRecordedFrame: (Bitmap) -> Unit,
    onCaptureSnapshotToEditor: (Bitmap) -> Unit,
    onProcessVideoUri: (Uri) -> Unit,
    onDismissStatus: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var currentFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var lastRawCameraBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val latestUiState by rememberUpdatedState(uiState)
    val cameraPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
    }

    val bgPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onSelectCustomBgUri) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> uri?.let(onProcessVideoUri) }

    val bgOptions = remember {
        listOf(
            LiveBgOption("blur", "Blur", LiveBgType.BLUR),
            LiveBgOption("grid", "Transparent", LiveBgType.TRANSPARENT_GRID),
            LiveBgOption("green", "Green Screen", LiveBgType.SOLID_COLOR, colorInt = 0xFF16A34A.toInt()),
            LiveBgOption("violet", "Royal Violet", LiveBgType.SOLID_COLOR, colorInt = 0xFF6D28D9.toInt()),
            LiveBgOption("white", "Studio White", LiveBgType.SOLID_COLOR, colorInt = 0xFFFFFFFF.toInt()),
            LiveBgOption("neon", "Neon Studio", LiveBgType.PRESET_IMAGE, resId = R.drawable.bg_preset_neon_1794675201309),
            LiveBgOption("sunlit", "Sunlit Studio", LiveBgType.PRESET_IMAGE, resId = R.drawable.bg_preset_studio_1794675202366),
            LiveBgOption("sunset", "Golden Hills", LiveBgType.PRESET_IMAGE, resId = R.drawable.bg_preset_sunset_1794675224176)
        )
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPerm) {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Bind CameraX ImageAnalysis for real-time AI background removal
    if (hasCameraPerm) {
        val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
        DisposableEffect(uiState.isFrontCamera, lifecycleOwner) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            val mainExecutor = ContextCompat.getMainExecutor(context)
            var providerRef: ProcessCameraProvider? = null

            cameraProviderFuture.addListener({
                runCatching {
                    val provider = cameraProviderFuture.get()
                    providerRef = provider
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                        try {
                            val raw = imageProxy.toBitmap()
                            val rot = imageProxy.imageInfo.rotationDegrees.toFloat()
                            val matrix = Matrix().apply {
                                if (rot != 0f) postRotate(rot)
                                if (latestUiState.isFrontCamera) postScale(-1f, 1f)
                            }
                            val oriented = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                            val scaled = BitmapEngine.downscaleIfNeeded(oriented, 540)
                            val state = latestUiState
                            val processed = runBlocking {
                                segmenter.processFrame(
                                    frame = scaled,
                                    bgType = state.bgType,
                                    solidColor = state.solidColor,
                                    bgImage = state.bgBitmap,
                                    bgKey = state.bgKey,
                                    blurRadius = state.blurRadius
                                )
                            }
                            mainExecutor.execute {
                                lastRawCameraBitmap = scaled
                                currentFrameBitmap = processed
                                onAppendRecordedFrame(processed)
                            }
                        } catch (e: Exception) {
                            Log.e(TAG, "Frame segmentation error", e)
                        } finally {
                            imageProxy.close()
                        }
                    }

                    val selector = if (uiState.isFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, analysis)
                }.onFailure { e ->
                    Log.e(TAG, "CameraX bind failed", e)
                }
            }, mainExecutor)

            onDispose {
                runCatching { providerRef?.unbindAll() }
                analysisExecutor.shutdown()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Live Video BG Studio", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Real-time AI segmentation & video export",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("live_import_video_button")
                ) {
                    Icon(Icons.Default.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Video File")
                }
            }
        }

        // Live Segmented Video Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(26.dp))
                .border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(26.dp))
        ) {
            CheckerboardBackground(modifier = Modifier.fillMaxSize())

            if (!hasCameraPerm) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        Icons.Default.Videocam,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "Camera access powers Live Video Background Removal",
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Your live feed is segmented on-device with ML Kit STREAM_MODE. You can also import a saved video file above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { cameraPermLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier.testTag("grant_camera_live_button")
                    ) {
                        Text("Enable Live Camera")
                    }
                }
            } else if (currentFrameBitmap != null) {
                Image(
                    bitmap = currentFrameBitmap!!.asImageBitmap(),
                    contentDescription = "Live segmented camera preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text("Starting Live AI Camera...", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Live overlay badges & Flip Camera
            if (hasCameraPerm) {
                Surface(
                    color = Color.Black.copy(alpha = 0.58f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(14.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (uiState.isRecording) Color(0xFFEF4444) else Color(0xFF10B981))
                        )
                        Text(
                            text = if (uiState.isRecording) "REC ${uiState.recordedFramesCount}f" else "LIVE AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }

                Surface(
                    onClick = onFlipCamera,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(14.dp)
                        .size(48.dp)
                        .testTag("live_flip_camera")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = "Switch camera", tint = Color.White)
                    }
                }
            }

            // Export Progress / Status Banner
            if (uiState.isExportingVideo) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                        .fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(uiState.statusMessage ?: "Processing video...", style = MaterialTheme.typography.labelLarge)
                        LinearProgressIndicator(
                            progress = { uiState.videoProgress.coerceIn(0.1f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            } else if (!uiState.statusMessage.isNullOrBlank()) {
                Surface(
                    onClick = onDismissStatus,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(14.dp)
                ) {
                    Text(
                        text = uiState.statusMessage,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Blur strength slider when Blur is active
        if (uiState.bgType == LiveBgType.BLUR) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.BlurOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Blur", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = uiState.blurRadius.toFloat(),
                    onValueChange = { onBlurRadiusChange(it.toInt()) },
                    valueRange = 6f..28f,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Live Background Picker Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(bgOptions, key = { it.id }) { opt ->
                val selected = uiState.bgKey == opt.id ||
                    (opt.type == LiveBgType.BLUR && uiState.bgType == LiveBgType.BLUR) ||
                    (opt.type == LiveBgType.TRANSPARENT_GRID && uiState.bgType == LiveBgType.TRANSPARENT_GRID)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            when (opt.type) {
                                LiveBgType.PRESET_IMAGE -> opt.resId?.let { onSelectPresetBg(it, opt.id) }
                                LiveBgType.SOLID_COLOR -> onSelectBgType(opt.type, opt.colorInt ?: 0xFF6D28D9.toInt(), opt.id)
                                else -> onSelectBgType(opt.type, uiState.solidColor, opt.id)
                            }
                        }
                        .padding(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = RoundedCornerShape(14.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            opt.resId != null -> Image(
                                painter = painterResource(opt.resId),
                                contentDescription = opt.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            opt.colorInt != null -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(opt.colorInt))
                            )
                            opt.type == LiveBgType.BLUR -> Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.BlurOn, contentDescription = opt.label, tint = MaterialTheme.colorScheme.primary)
                            }
                            else -> {
                                CheckerboardBackground(modifier = Modifier.fillMaxSize(), cellSizeDp = 8f)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(opt.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                }
            }

            item {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            bgPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                        .padding(4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(54.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Image, contentDescription = "Custom background", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Custom", style = MaterialTheme.typography.labelSmall)
                }
            }
        }

        // Bottom Capture & Record Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    lastRawCameraBitmap?.let(onCaptureSnapshotToEditor)
                },
                enabled = lastRawCameraBitmap != null && !uiState.isExportingVideo,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("live_snap_photo_button")
            ) {
                Icon(Icons.Default.PhotoCamera, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Snap Cutout")
            }

            Button(
                onClick = onToggleRecord,
                enabled = hasCameraPerm && currentFrameBitmap != null && !uiState.isExportingVideo,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (uiState.isRecording) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("live_record_video_button")
            ) {
                Icon(
                    imageVector = if (uiState.isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord,
                    contentDescription = null
                )
                Spacer(Modifier.width(8.dp))
                Text(if (uiState.isRecording) "Stop & Save MP4" else "Record Video")
            }
        }
    }
}
