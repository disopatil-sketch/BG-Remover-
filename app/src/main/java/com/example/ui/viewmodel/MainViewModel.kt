package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ads.AdManager
import com.example.ai.AlphaMattingRefiner
import com.example.ai.CloudAiEngine
import com.example.ai.CloudAiResult
import com.example.ai.LiveBgType
import com.example.ai.LiveVideoSegmenter
import com.example.ai.OnDeviceSegmentationEngine
import com.example.ai.SubjectAnalysis
import com.example.core.AppLanguage
import com.example.core.BackgroundTemplate
import com.example.core.SampleAssets
import com.example.core.TemplateCatalog
import com.example.data.AppDatabase
import com.example.data.FavoriteBackgroundEntity
import com.example.data.ProjectEntity
import com.example.data.ProjectRepository
import com.example.data.UserPreferencesRepository
import com.example.data.UserSettings
import com.example.editor.BackgroundMode
import com.example.editor.BitmapEngine
import com.example.editor.CropAspect
import com.example.editor.EditorAdjustments
import com.example.editor.ExportFormat
import com.example.editor.ExportResolution
import com.example.editor.MediaExportManager
import com.example.editor.VideoExporter
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

private const val TAG = "MainViewModel"

sealed interface ProcessingUiState {
    data object Idle : ProcessingUiState
    data class Running(val progress: Float, val statusMessage: String) : ProcessingUiState
    data object Done : ProcessingUiState
    data class Error(val message: String) : ProcessingUiState
}

enum class EditorToolTab {
    ERASE,
    RESTORE,
    BACKGROUND,
    ADJUST,
    EFFECTS
}

data class EditorUiState(
    val currentProjectId: Long = 0L,
    val title: String = "Untitled Cutout",
    val sourceBitmap: Bitmap? = null,
    val originalSourceUri: Uri? = null,
    val originalSourcePath: String? = null,
    val originalWidth: Int = 0,
    val originalHeight: Int = 0,
    val hasManualMaskEdits: Boolean = false,
    val alphaMask: FloatArray? = null,
    val composedBitmap: Bitmap? = null,
    val bgMode: BackgroundMode = BackgroundMode.TRANSPARENT,
    val bgBitmap: Bitmap? = null,
    val selectedTemplateId: String? = null,
    val solidColor: Int = 0xFFFFFFFF.toInt(),
    val gradientColors: Pair<Int, Int> = 0xFF6D28D9.toInt() to 0xFFC026D3.toInt(),
    val adjustments: EditorAdjustments = EditorAdjustments(),
    val activeTool: EditorToolTab = EditorToolTab.BACKGROUND,
    val brushSizePx: Float = 44f,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val engineUsed: String = "ML Kit Subject AI + 4K Guided Matte",
    val subjectAnalysis: SubjectAnalysis? = null,
    val isAnalyzingCloud: Boolean = false,
    val cloudAnalysisError: String? = null,
    val isGeneratingCloudBg: Boolean = false,
    val cloudBgError: String? = null
) {
    /** Exact output dimensions preserved up to 4K (4096px) with zero unwanted resizing. */
    val maxExportDimensions: Pair<Int, Int>?
        get() {
            val w = if (originalWidth > 0) originalWidth else sourceBitmap?.width ?: return null
            val h = if (originalHeight > 0) originalHeight else sourceBitmap?.height ?: return null
            val longest = maxOf(w, h)
            return if (longest <= BitmapEngine.MAX_4K_DIM) {
                w to h
            } else {
                val scale = BitmapEngine.MAX_4K_DIM.toFloat() / longest.toFloat()
                (w * scale).toInt().coerceAtLeast(1) to (h * scale).toInt().coerceAtLeast(1)
            }
        }
}

enum class BatchItemStatus {
    QUEUED,
    PROCESSING,
    COMPLETED,
    FAILED
}

enum class BatchBackgroundPreset(
    val label: String,
    val bgMode: BackgroundMode,
    val primaryColor: Int,
    val secondaryColor: Int = primaryColor
) {
    TRANSPARENT("Transparent", BackgroundMode.TRANSPARENT, 0x00000000),
    PURE_WHITE("Studio White", BackgroundMode.SOLID_COLOR, 0xFFFFFFFF.toInt()),
    PASSPORT_BLUE("Passport Blue", BackgroundMode.SOLID_COLOR, 0xFFDCEEFB.toInt()),
    ROYAL_VIOLET("Royal Violet", BackgroundMode.SOLID_COLOR, 0xFF6D28D9.toInt()),
    SUNSET_GRADIENT("Violet Glow", BackgroundMode.GRADIENT, 0xFF6D28D9.toInt(), 0xFFC026D3.toInt()),
    BLUR_ORIGINAL("Blur BG", BackgroundMode.BLUR_ORIGINAL, 0xFF3B0764.toInt())
}

data class BatchItem(
    val id: String,
    val label: String,
    val uri: Uri? = null,
    val source: Bitmap? = null,
    val alphaMask: FloatArray? = null,
    val cutout: Bitmap? = null,
    val statusType: BatchItemStatus = BatchItemStatus.QUEUED,
    val status: String = "Queued",
    val isSelected: Boolean = true
) {
    val isCompleted: Boolean get() = statusType == BatchItemStatus.COMPLETED
    val isFailed: Boolean get() = statusType == BatchItemStatus.FAILED
    val isProcessing: Boolean get() = statusType == BatchItemStatus.PROCESSING
}

data class BatchUiState(
    val items: List<BatchItem> = emptyList(),
    val isRunning: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: Float = 0f,
    val exportedCount: Int = 0,
    val selectedBgPreset: BatchBackgroundPreset = BatchBackgroundPreset.TRANSPARENT,
    val exportFormat: ExportFormat = ExportFormat.PNG,
    val showOriginalPreview: Boolean = false,
    val message: String? = null
) {
    val completedCount: Int get() = items.count { it.isCompleted }
    val failedCount: Int get() = items.count { it.isFailed }
    val selectedCompletedCount: Int get() = items.count { it.isCompleted && it.isSelected }
    val overallProgress: Float
        get() = if (items.isEmpty()) 0f
        else items.count { it.isCompleted || it.isFailed }.toFloat() / items.size.toFloat()
}

data class LiveVideoUiState(
    val bgType: LiveBgType = LiveBgType.BLUR,
    val solidColor: Int = 0xFF6D28D9.toInt(),
    val bgBitmap: Bitmap? = null,
    val bgKey: String = "blur",
    val blurRadius: Int = 16,
    val isFrontCamera: Boolean = true,
    val isRecording: Boolean = false,
    val recordedFramesCount: Int = 0,
    val isExportingVideo: Boolean = false,
    val videoProgress: Float = 0f,
    val lastSavedVideoUri: Uri? = null,
    val statusMessage: String? = null
)

data class ExportUiState(
    val format: ExportFormat = ExportFormat.PNG,
    val resolution: ExportResolution = ExportResolution.ORIGINAL_4K,
    val qualityPercent: Int = 100,
    val isWorking: Boolean = false,
    val savedGalleryUri: Uri? = null,
    val message: String? = null,
    val error: String? = null
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application)
    private val db = AppDatabase.getInstance(application)
    private val projectRepo = ProjectRepository(db.projectDao(), db.favoriteBackgroundDao())
    private val onDeviceEngine = OnDeviceSegmentationEngine()
    private val cloudAiEngine = CloudAiEngine()
    val liveVideoSegmenter = LiveVideoSegmenter()

    val settings: StateFlow<UserSettings> = prefsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val allProjects: StateFlow<List<ProjectEntity>> = projectRepo.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentProjects: StateFlow<List<ProjectEntity>> = projectRepo.recentProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteBackgrounds: StateFlow<List<FavoriteBackgroundEntity>> = projectRepo.favoriteBackgrounds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _processingState = MutableStateFlow<ProcessingUiState>(ProcessingUiState.Idle)
    val processingState: StateFlow<ProcessingUiState> = _processingState.asStateFlow()

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _batchState = MutableStateFlow(BatchUiState())
    val batchState: StateFlow<BatchUiState> = _batchState.asStateFlow()

    private val _liveVideoState = MutableStateFlow(LiveVideoUiState())
    val liveVideoState: StateFlow<LiveVideoUiState> = _liveVideoState.asStateFlow()

    private val _exportState = MutableStateFlow(ExportUiState())
    val exportState: StateFlow<ExportUiState> = _exportState.asStateFlow()

    private var pendingTemplate: BackgroundTemplate? = null

    private val undoStack = ArrayDeque<FloatArray>()
    private val redoStack = ArrayDeque<FloatArray>()
    private val recordedLiveFrames = mutableListOf<Bitmap>()
    private var composeJob: Job? = null
    private var batchJob: Job? = null

    init {
        AdManager.initialize(application)
    }

    // --- Settings & Preferences ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    fun setLanguage(language: AppLanguage) = viewModelScope.launch { prefsRepo.setLanguage(language) }
    fun completeOnboarding() = viewModelScope.launch { prefsRepo.setOnboardingCompleted(true) }
    fun setCloudAiConsent(granted: Boolean) = viewModelScope.launch { prefsRepo.setCloudAiConsent(granted) }

    fun unlockPremiumPlan(planName: String) = viewModelScope.launch {
        prefsRepo.setPremium(true, planName)
    }

    fun restoreFreePlan() = viewModelScope.launch {
        prefsRepo.setPremium(false, "Free")
    }

    fun grantRewardedCredit() = viewModelScope.launch {
        prefsRepo.addRewardedHdCredit(1)
    }

    // --- Templates ---
    fun setPendingTemplate(template: BackgroundTemplate?) {
        pendingTemplate = template
        if (_editorState.value.sourceBitmap != null && template != null) {
            applyTemplateToEditor(template)
        }
    }

    fun applyTemplateToEditor(template: BackgroundTemplate) {
        val src = _editorState.value.sourceBitmap ?: return
        viewModelScope.launch(Dispatchers.Default) {
            val bgBmp = TemplateCatalog.renderTemplateBitmap(
                getApplication(),
                template,
                src.width,
                src.height
            )
            // Keep CropAspect untouched (no unwanted cropping unless the user explicitly chooses a crop ratio)
            _editorState.update {
                it.copy(
                    bgMode = BackgroundMode.PRESET_TEMPLATE,
                    bgBitmap = bgBmp,
                    selectedTemplateId = template.id
                )
            }
            recomposeEditorBitmap()
        }
    }

    // --- Image Import & AI Removal ---
    fun processUriForRemoval(uri: Uri, useCloudAi: Boolean = false, title: String = "Photo Cutout") {
        viewModelScope.launch {
            _processingState.value = ProcessingUiState.Running(0.15f, "Loading original quality image...")
            val ctx = getApplication<Application>()
            val origDims = withContext(Dispatchers.IO) {
                BitmapEngine.readOrientedDimensions(ctx, uri)
            }
            val bitmap = withContext(Dispatchers.IO) {
                BitmapEngine.loadBitmapFromUri(ctx, uri, BitmapEngine.EDITOR_WORKING_MAX_DIM)
            }
            if (bitmap == null) {
                _processingState.value = ProcessingUiState.Error("Could not decode the selected image.")
                return@launch
            }
            runSegmentationPipeline(
                source = bitmap,
                title = title,
                useCloudAi = useCloudAi,
                originalUri = uri,
                originalWidth = origDims?.first ?: bitmap.width,
                originalHeight = origDims?.second ?: bitmap.height
            )
        }
    }

    fun processBitmapForRemoval(bitmap: Bitmap, title: String = "Studio Cutout", useCloudAi: Boolean = false) {
        viewModelScope.launch {
            val working = BitmapEngine.downscaleIfNeeded(bitmap, BitmapEngine.EDITOR_WORKING_MAX_DIM)
            val savedOriginalPath = if (maxOf(bitmap.width, bitmap.height) > BitmapEngine.EDITOR_WORKING_MAX_DIM) {
                val capped = BitmapEngine.downscaleIfNeeded(bitmap, BitmapEngine.MAX_4K_DIM)
                MediaExportManager.saveBitmapToAppFile(
                    getApplication(),
                    capped,
                    "source_4k_${System.currentTimeMillis()}.png"
                ).absolutePath
            } else {
                null
            }
            runSegmentationPipeline(
                source = working,
                title = title,
                useCloudAi = useCloudAi,
                originalPath = savedOriginalPath,
                originalWidth = bitmap.width,
                originalHeight = bitmap.height
            )
        }
    }

    fun processSampleAsset(sampleId: String, title: String) {
        viewModelScope.launch {
            _processingState.value = ProcessingUiState.Running(0.2f, "Preparing studio sample...")
            val bmp = withContext(Dispatchers.Default) {
                SampleAssets.generateSampleBitmap(sampleId, 960)
            }
            runSegmentationPipeline(bmp, title, useCloudAi = false)
        }
    }

    private suspend fun runSegmentationPipeline(
        source: Bitmap,
        title: String,
        useCloudAi: Boolean,
        originalUri: Uri? = null,
        originalPath: String? = null,
        originalWidth: Int = source.width,
        originalHeight: Int = source.height
    ) {
        undoStack.clear()
        redoStack.clear()
        _processingState.value = ProcessingUiState.Running(0.4f, "Detecting subject, hair & face edges...")
        try {
            val outcome = onDeviceEngine.segmentPhoto(source)
            _processingState.value = ProcessingUiState.Running(0.82f, "Refining halo-free transparent matte...")

            val template = pendingTemplate
            pendingTemplate = null
            var initialMode = BackgroundMode.TRANSPARENT
            var initialBg: Bitmap? = null
            val initialAdj = EditorAdjustments()
            var templateId: String? = null

            if (template != null) {
                initialMode = BackgroundMode.PRESET_TEMPLATE
                initialBg = withContext(Dispatchers.Default) {
                    TemplateCatalog.renderTemplateBitmap(
                        getApplication(),
                        template,
                        outcome.sourceBitmap.width,
                        outcome.sourceBitmap.height
                    )
                }
                templateId = template.id
            }

            val composed = withContext(Dispatchers.Default) {
                BitmapEngine.composeFinalBitmap(
                    source = outcome.sourceBitmap,
                    alphaMask = outcome.alphaMask,
                    bgMode = initialMode,
                    bgBitmap = initialBg,
                    solidColor = 0xFFFFFFFF.toInt(),
                    gradientColors = 0xFF6D28D9.toInt() to 0xFFC026D3.toInt(),
                    adjustments = initialAdj
                )
            }

            _editorState.value = EditorUiState(
                title = title,
                sourceBitmap = outcome.sourceBitmap,
                originalSourceUri = originalUri,
                originalSourcePath = originalPath,
                originalWidth = originalWidth,
                originalHeight = originalHeight,
                hasManualMaskEdits = false,
                alphaMask = outcome.alphaMask,
                composedBitmap = composed,
                bgMode = initialMode,
                bgBitmap = initialBg,
                selectedTemplateId = templateId,
                adjustments = initialAdj,
                engineUsed = outcome.engineUsed
            )

            // Save to recent project history locally
            saveCurrentProjectInternal(autoGenerated = true)

            if (useCloudAi && settings.value.cloudAiConsentGranted) {
                analyzeCurrentSubjectWithCloudAi()
            }
            _processingState.value = ProcessingUiState.Done
        } catch (e: Exception) {
            Log.e(TAG, "Segmentation failed", e)
            _processingState.value = ProcessingUiState.Error(e.localizedMessage ?: "AI background removal failed.")
        }
    }

    fun analyzeCurrentSubjectWithCloudAi() {
        val src = _editorState.value.sourceBitmap ?: return
        if (!settings.value.cloudAiConsentGranted) {
            _editorState.update { it.copy(cloudAnalysisError = "Enable Cloud AI consent in Settings first.") }
            return
        }
        viewModelScope.launch {
            _editorState.update { it.copy(isAnalyzingCloud = true, cloudAnalysisError = null) }
            when (val res = cloudAiEngine.analyzeSubject(src)) {
                is CloudAiResult.Success -> _editorState.update {
                    it.copy(
                        isAnalyzingCloud = false,
                        subjectAnalysis = res.data,
                        title = res.data.subjectLabel
                    )
                }
                is CloudAiResult.Error -> _editorState.update {
                    it.copy(isAnalyzingCloud = false, cloudAnalysisError = res.message)
                }
            }
        }
    }

    fun generateAiBackground(prompt: String) {
        val cur = _editorState.value
        val src = cur.sourceBitmap ?: return
        val mask = cur.alphaMask ?: return
        if (!settings.value.cloudAiConsentGranted) {
            _editorState.update { it.copy(cloudBgError = "Cloud AI consent is required to send this cutout to Gemini.") }
            return
        }
        viewModelScope.launch {
            _editorState.update { it.copy(isGeneratingCloudBg = true, cloudBgError = null) }
            val subjectOnWhite = withContext(Dispatchers.Default) {
                BitmapEngine.composeFinalBitmap(
                    source = src,
                    alphaMask = mask,
                    bgMode = BackgroundMode.SOLID_COLOR,
                    bgBitmap = null,
                    solidColor = 0xFFFFFFFF.toInt(),
                    gradientColors = cur.gradientColors,
                    adjustments = EditorAdjustments()
                )
            }
            when (val res = cloudAiEngine.replaceBackgroundWithGemini(subjectOnWhite, prompt)) {
                is CloudAiResult.Success -> {
                    val aiImg = res.data
                    // Apply generated AI scene cleanly as background composite
                    _editorState.update {
                        it.copy(
                            isGeneratingCloudBg = false,
                            bgMode = BackgroundMode.AI_GENERATED,
                            bgBitmap = aiImg,
                            composedBitmap = aiImg
                        )
                    }
                }
                is CloudAiResult.Error -> {
                    _editorState.update {
                        it.copy(isGeneratingCloudBg = false, cloudBgError = res.message)
                    }
                }
            }
        }
    }

    // --- Manual Editor & Brush ---
    fun selectEditorTool(tool: EditorToolTab) {
        _editorState.update { it.copy(activeTool = tool) }
    }

    fun setBrushSize(sizePx: Float) {
        _editorState.update { it.copy(brushSizePx = sizePx.coerceIn(10f, 120f)) }
    }

    fun beginBrushStroke() {
        val mask = _editorState.value.alphaMask ?: return
        if (undoStack.size >= 15) undoStack.removeFirst()
        undoStack.addLast(mask.copyOf())
        redoStack.clear()
        _editorState.update {
            it.copy(
                hasManualMaskEdits = true,
                canUndo = undoStack.isNotEmpty(),
                canRedo = false
            )
        }
    }

    fun applyBrushPoint(normX: Float, normY: Float, erase: Boolean) {
        val state = _editorState.value
        val src = state.sourceBitmap ?: return
        val mask = state.alphaMask ?: return
        val cx = normX.coerceIn(0f, 1f) * src.width
        val cy = normY.coerceIn(0f, 1f) * src.height
        BitmapEngine.applyBrushStroke(
            mask = mask,
            width = src.width,
            height = src.height,
            centerX = cx,
            centerY = cy,
            radiusPx = state.brushSizePx * (src.width / 800f).coerceAtLeast(0.75f),
            erase = erase
        )
        recomposeEditorBitmap()
    }

    fun undoBrush() {
        val prev = undoStack.removeLastOrNull() ?: return
        _editorState.value.alphaMask?.let { current -> redoStack.addLast(current.copyOf()) }
        _editorState.update {
            it.copy(
                alphaMask = prev,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        recomposeEditorBitmap()
    }

    fun redoBrush() {
        val next = redoStack.removeLastOrNull() ?: return
        _editorState.value.alphaMask?.let { current -> undoStack.addLast(current.copyOf()) }
        _editorState.update {
            it.copy(
                alphaMask = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        recomposeEditorBitmap()
    }

    fun setBackgroundTransparent() {
        _editorState.update { it.copy(bgMode = BackgroundMode.TRANSPARENT, selectedTemplateId = null) }
        recomposeEditorBitmap()
    }

    fun setBackgroundColor(color: Int) {
        _editorState.update { it.copy(bgMode = BackgroundMode.SOLID_COLOR, solidColor = color, selectedTemplateId = null) }
        recomposeEditorBitmap()
    }

    fun setBackgroundGradient(startColor: Int, endColor: Int) {
        _editorState.update { it.copy(bgMode = BackgroundMode.GRADIENT, gradientColors = startColor to endColor, selectedTemplateId = null) }
        recomposeEditorBitmap()
    }

    fun setBackgroundBlur(radius: Int = _editorState.value.adjustments.bgBlurRadius) {
        _editorState.update {
            it.copy(
                bgMode = BackgroundMode.BLUR_ORIGINAL,
                adjustments = it.adjustments.copy(bgBlurRadius = radius.coerceIn(4, 30)),
                selectedTemplateId = null
            )
        }
        recomposeEditorBitmap()
    }

    fun setCustomBackgroundUri(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                BitmapEngine.loadBitmapFromUri(getApplication(), uri, 2560)
            } ?: return@launch
            _editorState.update { it.copy(bgMode = BackgroundMode.CUSTOM_IMAGE, bgBitmap = bmp, selectedTemplateId = null) }
            recomposeEditorBitmap()
        }
    }

    fun setPresetBackgroundDrawable(resId: Int, label: String) {
        viewModelScope.launch(Dispatchers.Default) {
            val bmp = BitmapFactory.decodeResource(getApplication<Application>().resources, resId) ?: return@launch
            _editorState.update {
                it.copy(
                    bgMode = BackgroundMode.PRESET_TEMPLATE,
                    bgBitmap = bmp,
                    selectedTemplateId = label
                )
            }
            recomposeEditorBitmap()
        }
    }

    fun toggleFavoriteBackground(label: String, primary: Int, secondary: Int = primary, resName: String? = null) {
        val id = "${label}_${primary}_${secondary}"
        val currentlyFav = favoriteBackgrounds.value.any { it.id == id }
        viewModelScope.launch {
            projectRepo.toggleFavoriteBackground(
                FavoriteBackgroundEntity(
                    id = id,
                    label = label,
                    category = "Saved",
                    primaryColorHex = primary.toLong() and 0xFFFFFFFFL,
                    secondaryColorHex = secondary.toLong() and 0xFFFFFFFFL,
                    drawableResName = resName
                ),
                isCurrentlyFav = currentlyFav
            )
        }
    }

    fun updateAdjustments(transform: (EditorAdjustments) -> EditorAdjustments) {
        _editorState.update { it.copy(adjustments = transform(it.adjustments)) }
        recomposeEditorBitmap()
    }

    private fun recomposeEditorBitmap() {
        composeJob?.cancel()
        composeJob = viewModelScope.launch(Dispatchers.Default) {
            val cur = _editorState.value
            val src = cur.sourceBitmap ?: return@launch
            val mask = cur.alphaMask ?: return@launch
            val out = BitmapEngine.composeFinalBitmap(
                source = src,
                alphaMask = mask,
                bgMode = cur.bgMode,
                bgBitmap = cur.bgBitmap,
                solidColor = cur.solidColor,
                gradientColors = cur.gradientColors,
                adjustments = cur.adjustments
            )
            _editorState.update { it.copy(composedBitmap = out) }
        }
    }

    // --- Batch Background Removal (Simultaneous Concurrent Engine) ---
    fun addBatchUrisAndStart(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val maxAllowed = if (settings.value.isPremium) 12 else 4
        val existing = _batchState.value.items
        val remainingSlots = (maxAllowed - existing.size).coerceAtLeast(0)
        val urisToAdd = if (remainingSlots > 0) uris.take(remainingSlots) else uris.take(maxAllowed)
        val baseItems = if (remainingSlots > 0) existing else emptyList()

        val stamp = System.currentTimeMillis()
        val newItems = urisToAdd.mapIndexed { idx, uri ->
            BatchItem(
                id = "uri_${stamp}_${idx}_${uri.hashCode()}",
                label = "Photo ${baseItems.size + idx + 1}",
                uri = uri,
                statusType = BatchItemStatus.QUEUED,
                status = "Queued",
                isSelected = true
            )
        }
        val limitNotice = if (uris.size > urisToAdd.size) {
            "Added ${urisToAdd.size} of ${uris.size} photos (limit: $maxAllowed). Processing simultaneously..."
        } else {
            "Processing ${newItems.size} photo${if (newItems.size == 1) "" else "s"} simultaneously..."
        }

        _batchState.update {
            it.copy(
                items = baseItems + newItems,
                message = limitNotice
            )
        }
        runConcurrentBatchProcessing()
    }

    fun loadSampleBatchAndStart() {
        val stamp = System.currentTimeMillis()
        val sampleItems = SampleAssets.items.mapIndexed { idx, sample ->
            val bmp = SampleAssets.generateSampleBitmap(sample.id, 720)
            BatchItem(
                id = "sample_${stamp}_${idx}_${sample.id}",
                label = sample.title,
                source = bmp,
                statusType = BatchItemStatus.QUEUED,
                status = "Queued",
                isSelected = true
            )
        }
        _batchState.update {
            it.copy(
                items = sampleItems,
                message = "Removing backgrounds from ${sampleItems.size} studio samples simultaneously..."
            )
        }
        runConcurrentBatchProcessing()
    }

    fun runConcurrentBatchProcessing(retryFailedOnly: Boolean = false) {
        batchJob?.cancel()
        val targetIds = _batchState.value.items
            .filter { item ->
                if (retryFailedOnly) item.isFailed
                else item.statusType == BatchItemStatus.QUEUED || item.statusType == BatchItemStatus.FAILED
            }
            .map { it.id }
            .toSet()

        if (targetIds.isEmpty()) return

        batchJob = viewModelScope.launch {
            _batchState.update {
                it.copy(
                    isRunning = true,
                    message = "Processing ${targetIds.size} photos concurrently..."
                )
            }
            // Limit concurrency to 3 workers to maximize throughput while preventing bitmap OOM on mobile devices
            val concurrencyLimiter = Semaphore(permits = 3)
            try {
                coroutineScope {
                    val jobs = targetIds.map { itemId ->
                        async(Dispatchers.Default) {
                            concurrencyLimiter.withPermit {
                                processSingleBatchItem(itemId)
                            }
                        }
                    }
                    jobs.awaitAll()
                }
                val finalState = _batchState.value
                val done = finalState.completedCount
                val failed = finalState.failedCount
                val summary = if (failed == 0) {
                    "All $done cutouts ready! Tap Export or choose a batch background."
                } else {
                    "Completed $done cutouts ($failed failed). You can retry failed items."
                }
                _batchState.update { it.copy(isRunning = false, message = summary) }
            } catch (e: CancellationException) {
                _batchState.update { state ->
                    state.copy(
                        isRunning = false,
                        items = state.items.map { item ->
                            if (item.isProcessing) item.copy(statusType = BatchItemStatus.QUEUED, status = "Paused")
                            else item
                        },
                        message = "Batch processing cancelled."
                    )
                }
                throw e
            }
        }
    }

    private suspend fun processSingleBatchItem(itemId: String) {
        val currentItem = _batchState.value.items.firstOrNull { it.id == itemId } ?: return
        updateBatchItem(itemId) {
            it.copy(statusType = BatchItemStatus.PROCESSING, status = "Removing BG...")
        }

        val loadedSource: Bitmap? = currentItem.source ?: currentItem.uri?.let { uri ->
            withContext(Dispatchers.IO) {
                BitmapEngine.loadBitmapFromUri(getApplication(), uri, 1080)
            }
        }

        if (loadedSource == null) {
            updateBatchItem(itemId) {
                it.copy(statusType = BatchItemStatus.FAILED, status = "Decode failed")
            }
            return
        }

        val preset = _batchState.value.selectedBgPreset
        try {
            val outcome = onDeviceEngine.segmentPhoto(loadedSource)
            val composed = composeBatchItemBitmap(outcome.sourceBitmap, outcome.alphaMask, preset)
            updateBatchItem(itemId) {
                it.copy(
                    source = outcome.sourceBitmap,
                    alphaMask = outcome.alphaMask,
                    cutout = composed,
                    statusType = BatchItemStatus.COMPLETED,
                    status = "Ready (${outcome.engineUsed.substringBefore(" ")})"
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Batch item $itemId failed", e)
            updateBatchItem(itemId) {
                it.copy(
                    source = loadedSource,
                    statusType = BatchItemStatus.FAILED,
                    status = "Failed"
                )
            }
        }
    }

    private fun composeBatchItemBitmap(
        source: Bitmap,
        alphaMask: FloatArray,
        preset: BatchBackgroundPreset
    ): Bitmap {
        return BitmapEngine.composeFinalBitmap(
            source = source,
            alphaMask = alphaMask,
            bgMode = preset.bgMode,
            bgBitmap = null,
            solidColor = preset.primaryColor,
            gradientColors = preset.primaryColor to preset.secondaryColor,
            adjustments = EditorAdjustments()
        )
    }

    private fun updateBatchItem(itemId: String, transform: (BatchItem) -> BatchItem) {
        _batchState.update { state ->
            state.copy(
                items = state.items.map { if (it.id == itemId) transform(it) else it }
            )
        }
    }

    fun cancelBatchProcessing() {
        batchJob?.cancel()
        batchJob = null
    }

    fun removeBatchItem(itemId: String) {
        _batchState.update { state ->
            state.copy(items = state.items.filterNot { it.id == itemId })
        }
    }

    fun clearBatchQueue() {
        batchJob?.cancel()
        batchJob = null
        _batchState.value = BatchUiState()
    }

    fun toggleBatchItemSelection(itemId: String) {
        updateBatchItem(itemId) { it.copy(isSelected = !it.isSelected) }
    }

    fun setAllBatchItemsSelected(selected: Boolean) {
        _batchState.update { state ->
            state.copy(items = state.items.map { it.copy(isSelected = selected) })
        }
    }

    fun toggleBatchOriginalPreview() {
        _batchState.update { it.copy(showOriginalPreview = !it.showOriginalPreview) }
    }

    fun setBatchExportFormat(format: ExportFormat) {
        _batchState.update { it.copy(exportFormat = format) }
    }

    fun setBatchBackgroundPreset(preset: BatchBackgroundPreset) {
        _batchState.update { it.copy(selectedBgPreset = preset) }
        val completedItems = _batchState.value.items.filter { it.isCompleted && it.source != null && it.alphaMask != null }
        if (completedItems.isEmpty()) return

        viewModelScope.launch(Dispatchers.Default) {
            val semaphore = Semaphore(permits = 3)
            coroutineScope {
                completedItems.map { item ->
                    async {
                        semaphore.withPermit {
                            val src = item.source ?: return@withPermit
                            val mask = item.alphaMask ?: return@withPermit
                            val recomposed = composeBatchItemBitmap(src, mask, preset)
                            updateBatchItem(item.id) { it.copy(cutout = recomposed) }
                        }
                    }
                }.awaitAll()
            }
        }
    }

    fun exportAllBatchToGallery(activity: Activity? = null) {
        val state = _batchState.value
        val targets = state.items.filter { it.isCompleted && it.isSelected && it.cutout != null }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            _batchState.update {
                it.copy(
                    isExporting = true,
                    exportProgress = 0f,
                    message = "Exporting ${targets.size} ${state.exportFormat.extension.uppercase()} files..."
                )
            }
            var savedCount = 0
            val ctx = getApplication<Application>()
            targets.forEachIndexed { idx, item ->
                val workingSrc = item.source
                val workingMask = item.alphaMask
                val exportBmp = withContext(Dispatchers.Default) {
                    val fullSrc = item.uri?.let { uri ->
                        withContext(Dispatchers.IO) {
                            BitmapEngine.loadBitmapFromUri(ctx, uri, BitmapEngine.MAX_4K_DIM)
                        }
                    }
                    if (fullSrc != null && workingSrc != null && workingMask != null &&
                        (fullSrc.width > workingSrc.width || fullSrc.height > workingSrc.height)
                    ) {
                        val fullMask = AlphaMattingRefiner.upscaleAndRefineMaskToFullRes(
                            fullSource = fullSrc,
                            workingMask = workingMask,
                            workingWidth = workingSrc.width,
                            workingHeight = workingSrc.height,
                            preserveManualEdits = false
                        )
                        composeBatchItemBitmap(fullSrc, fullMask, state.selectedBgPreset)
                    } else {
                        item.cutout
                    }
                } ?: return@forEachIndexed

                val res = MediaExportManager.saveImageToGallery(
                    context = ctx,
                    bitmap = exportBmp,
                    format = state.exportFormat,
                    resolution = ExportResolution.ORIGINAL_4K,
                    qualityPercent = 100
                )
                if (res.isSuccess) {
                    savedCount++
                    // Also record batch export into local Room Projects history
                    runCatching {
                        val stamp = System.currentTimeMillis() + idx
                        val previewBmp = item.cutout ?: exportBmp
                        val origFile = MediaExportManager.saveBitmapToAppFile(ctx, workingSrc ?: previewBmp, "batch_orig_$stamp.png")
                        val cutoutBmp = if (workingSrc != null && workingMask != null) {
                            BitmapEngine.applyAlphaMask(workingSrc, workingMask)
                        } else previewBmp
                        val cutoutFile = MediaExportManager.saveBitmapToAppFile(ctx, cutoutBmp, "batch_cut_$stamp.png")
                        val editedFile = MediaExportManager.saveBitmapToAppFile(ctx, previewBmp, "batch_edit_$stamp.png")
                        projectRepo.saveProject(
                            ProjectEntity(
                                title = item.label,
                                originalPath = origFile.absolutePath,
                                cutoutPath = cutoutFile.absolutePath,
                                editedPath = editedFile.absolutePath,
                                mediaType = "IMAGE",
                                subjectLabel = "Batch 4K Cutout"
                            )
                        )
                    }
                }
                _batchState.update {
                    it.copy(exportProgress = (idx + 1).toFloat() / targets.size.toFloat())
                }
            }
            _batchState.update {
                it.copy(
                    isExporting = false,
                    exportProgress = 1f,
                    exportedCount = savedCount,
                    message = "Saved $savedCount original-quality ${state.exportFormat.extension.uppercase()} files to Pictures/BG Remover."
                )
            }
            AdManager.showInterstitialIfReady(activity, settings.value.isPremium) {}
        }
    }

    fun openBatchItemDirectlyInEditor(item: BatchItem): Boolean {
        val src = item.source ?: return false
        val mask = item.alphaMask ?: return false
        val preset = _batchState.value.selectedBgPreset
        val composed = item.cutout ?: composeBatchItemBitmap(src, mask, preset)
        val origDims = item.uri?.let { BitmapEngine.readOrientedDimensions(getApplication(), it) }
        undoStack.clear()
        redoStack.clear()
        _editorState.value = EditorUiState(
            title = item.label,
            sourceBitmap = src,
            originalSourceUri = item.uri,
            originalWidth = origDims?.first ?: src.width,
            originalHeight = origDims?.second ?: src.height,
            hasManualMaskEdits = false,
            alphaMask = mask.copyOf(),
            composedBitmap = composed,
            bgMode = preset.bgMode,
            solidColor = preset.primaryColor,
            gradientColors = preset.primaryColor to preset.secondaryColor,
            engineUsed = "Batch AI Cutout"
        )
        return true
    }

    // --- Live Video Studio ---
    fun setLiveBgType(type: LiveBgType, solidColor: Int = _liveVideoState.value.solidColor, bgKey: String = type.name) {
        _liveVideoState.update {
            it.copy(
                bgType = type,
                solidColor = solidColor,
                bgKey = bgKey
            )
        }
    }

    fun setLivePresetBackground(resId: Int, key: String) {
        viewModelScope.launch(Dispatchers.Default) {
            val bmp = BitmapFactory.decodeResource(getApplication<Application>().resources, resId) ?: return@launch
            _liveVideoState.update {
                it.copy(bgType = LiveBgType.PRESET_IMAGE, bgBitmap = bmp, bgKey = key)
            }
        }
    }

    fun setLiveCustomBackground(uri: Uri) {
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                BitmapEngine.loadBitmapFromUri(getApplication(), uri, 1080)
            } ?: return@launch
            _liveVideoState.update {
                it.copy(bgType = LiveBgType.CUSTOM_IMAGE, bgBitmap = bmp, bgKey = uri.toString())
            }
        }
    }

    fun setLiveBlurRadius(radius: Int) {
        _liveVideoState.update { it.copy(blurRadius = radius.coerceIn(6, 28)) }
    }

    fun toggleLiveCameraLens() {
        _liveVideoState.update { it.copy(isFrontCamera = !it.isFrontCamera) }
    }

    fun toggleLiveRecording() {
        val cur = _liveVideoState.value
        if (!cur.isRecording) {
            recordedLiveFrames.clear()
            _liveVideoState.update {
                it.copy(isRecording = true, recordedFramesCount = 0, statusMessage = "Recording live segmented video...")
            }
        } else {
            _liveVideoState.update {
                it.copy(isRecording = false, isExportingVideo = true, statusMessage = "Encoding MP4 video...")
            }
            val framesSnapshot = recordedLiveFrames.toList()
            recordedLiveFrames.clear()
            viewModelScope.launch {
                val res = VideoExporter.encodeFramesToMp4(getApplication(), framesSnapshot, fps = 10)
                res.onSuccess { (file, uri) ->
                    projectRepo.saveProject(
                        ProjectEntity(
                            title = "Live Video Cutout",
                            originalPath = file.absolutePath,
                            cutoutPath = file.absolutePath,
                            editedPath = file.absolutePath,
                            mediaType = "VIDEO",
                            subjectLabel = "Live Video"
                        )
                    )
                    _liveVideoState.update {
                        it.copy(
                            isExportingVideo = false,
                            lastSavedVideoUri = uri,
                            statusMessage = "Saved MP4 to Movies/BG Remover"
                        )
                    }
                }.onFailure { e ->
                    _liveVideoState.update {
                        it.copy(
                            isExportingVideo = false,
                            statusMessage = "Video export error: ${e.localizedMessage}"
                        )
                    }
                }
            }
        }
    }

    fun appendLiveFrameIfRecording(frame: Bitmap) {
        if (!_liveVideoState.value.isRecording) return
        if (recordedLiveFrames.size < 120) {
            recordedLiveFrames.add(frame.copy(Bitmap.Config.ARGB_8888, false))
            _liveVideoState.update { it.copy(recordedFramesCount = recordedLiveFrames.size) }
        } else {
            toggleLiveRecording()
        }
    }

    fun processImportedVideoUri(uri: Uri) {
        val state = _liveVideoState.value
        viewModelScope.launch {
            _liveVideoState.update {
                it.copy(isExportingVideo = true, videoProgress = 0.05f, statusMessage = "Removing video background...")
            }
            val res = VideoExporter.processImportedVideo(
                context = getApplication(),
                videoUri = uri,
                segmenter = liveVideoSegmenter,
                bgType = state.bgType,
                solidColor = state.solidColor,
                bgImage = state.bgBitmap,
                bgKey = state.bgKey,
                blurRadius = state.blurRadius,
                onProgress = { p -> _liveVideoState.update { it.copy(videoProgress = p) } }
            )
            res.onSuccess { (file, outUri) ->
                projectRepo.saveProject(
                    ProjectEntity(
                        title = "Video Cutout",
                        originalPath = file.absolutePath,
                        cutoutPath = file.absolutePath,
                        editedPath = file.absolutePath,
                        mediaType = "VIDEO",
                        subjectLabel = "Video Cutout"
                    )
                )
                _liveVideoState.update {
                    it.copy(
                        isExportingVideo = false,
                        videoProgress = 1f,
                        lastSavedVideoUri = outUri,
                        statusMessage = "Exported segmented video to Movies/BG Remover"
                    )
                }
            }.onFailure { e ->
                _liveVideoState.update {
                    it.copy(
                        isExportingVideo = false,
                        statusMessage = "Video processing failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun clearLiveStatus() {
        _liveVideoState.update { it.copy(statusMessage = null) }
    }

    // --- Export & Projects ---
    fun setExportFormat(format: ExportFormat) {
        _exportState.update { it.copy(format = format, savedGalleryUri = null, message = null, error = null) }
    }

    fun setExportResolution(res: ExportResolution) {
        _exportState.update { it.copy(resolution = res, savedGalleryUri = null, message = null, error = null) }
    }

    fun setExportQuality(quality: Int) {
        _exportState.update { it.copy(qualityPercent = quality.coerceIn(50, 100)) }
    }

    /**
     * Renders the export bitmap at true original / 4K resolution (up to [resolution.maxDim])
     * directly from the untouched original source pixels using 4K RGB-Guided alpha matting and
     * halo-free foreground decontamination, preserving exact original dimensions with zero unwanted resizing.
     */
    private suspend fun buildFullResolutionExportBitmap(resolution: ExportResolution): Bitmap? {
        val state = _editorState.value
        val workingSrc = state.sourceBitmap ?: return state.composedBitmap
        val workingMask = state.alphaMask ?: return state.composedBitmap
        val ctx = getApplication<Application>()

        val targetMaxDim = resolution.maxDim
        val workingLongest = maxOf(workingSrc.width, workingSrc.height)

        // If the requested resolution exceeds the interactive working buffer and we have the original source,
        // render directly against the untouched original pixels (up to 4K 4096px)
        val fullSrc: Bitmap? = if (targetMaxDim > workingLongest) {
            withContext(Dispatchers.IO) {
                state.originalSourceUri?.let { BitmapEngine.loadBitmapFromUri(ctx, it, targetMaxDim) }
                    ?: state.originalSourcePath?.let { BitmapEngine.loadBitmapFromPath(it, targetMaxDim) }
            }
        } else {
            null
        }

        if (fullSrc == null || (fullSrc.width <= workingSrc.width && fullSrc.height <= workingSrc.height)) {
            return state.composedBitmap
        }

        return withContext(Dispatchers.Default) {
            val fullMask = AlphaMattingRefiner.upscaleAndRefineMaskToFullRes(
                fullSource = fullSrc,
                workingMask = workingMask,
                workingWidth = workingSrc.width,
                workingHeight = workingSrc.height,
                preserveManualEdits = state.hasManualMaskEdits
            )
            val fullBg = if (state.bgMode == BackgroundMode.PRESET_TEMPLATE && state.selectedTemplateId != null) {
                TemplateCatalog.allTemplates.firstOrNull { it.id == state.selectedTemplateId }?.let { tpl ->
                    TemplateCatalog.renderTemplateBitmap(ctx, tpl, fullSrc.width, fullSrc.height)
                } ?: state.bgBitmap
            } else {
                state.bgBitmap
            }
            BitmapEngine.composeFinalBitmap(
                source = fullSrc,
                alphaMask = fullMask,
                bgMode = state.bgMode,
                bgBitmap = fullBg,
                solidColor = state.solidColor,
                gradientColors = state.gradientColors,
                adjustments = state.adjustments
            )
        }
    }

    fun saveExportToGallery(activity: Activity?) {
        if (_editorState.value.composedBitmap == null) return
        val exp = _exportState.value
        val curSettings = settings.value
        viewModelScope.launch {
            if (exp.resolution.isPro && !curSettings.isPremium) {
                val consumed = prefsRepo.consumeRewardedHdCredit()
                if (!consumed) {
                    _exportState.update {
                        it.copy(error = "Full HD 4K requires Pro or 1 Rewarded Credit. Watch an ad or unlock Pro.")
                    }
                    return@launch
                }
            }
            _exportState.update { it.copy(isWorking = true, error = null, message = null) }
            val exportBitmap = runCatching {
                buildFullResolutionExportBitmap(exp.resolution)
            }.getOrNull() ?: _editorState.value.composedBitmap ?: run {
                _exportState.update { it.copy(isWorking = false, error = "Unable to prepare export image.") }
                return@launch
            }
            val result = MediaExportManager.saveImageToGallery(
                context = getApplication(),
                bitmap = exportBitmap,
                format = exp.format,
                resolution = exp.resolution,
                qualityPercent = exp.qualityPercent
            )
            result.onSuccess { uri ->
                val finalOut = MediaExportManager.scaleForExport(exportBitmap, exp.resolution.maxDim)
                saveCurrentProjectInternal(autoGenerated = false)
                _exportState.update {
                    it.copy(
                        isWorking = false,
                        savedGalleryUri = uri,
                        message = "Saved ${exp.format.label} (${finalOut.width}×${finalOut.height} px) to Pictures/BG Remover"
                    )
                }
                AdManager.showInterstitialIfReady(activity, curSettings.isPremium) {}
            }.onFailure { e ->
                _exportState.update {
                    it.copy(isWorking = false, error = e.localizedMessage ?: "Failed to save to gallery.")
                }
            }
        }
    }

    fun shareExport(activity: Activity?, targetPackage: String? = null) {
        if (_editorState.value.composedBitmap == null) return
        val exp = _exportState.value
        viewModelScope.launch {
            _exportState.update { it.copy(isWorking = true, error = null) }
            runCatching {
                val exportBitmap = buildFullResolutionExportBitmap(exp.resolution)
                    ?: _editorState.value.composedBitmap
                    ?: throw IllegalStateException("No image to share")
                MediaExportManager.prepareShareIntent(
                    context = getApplication(),
                    bitmap = exportBitmap,
                    format = exp.format,
                    resolution = exp.resolution,
                    qualityPercent = exp.qualityPercent,
                    targetPackage = targetPackage
                )
            }.onSuccess { intent ->
                _exportState.update { it.copy(isWorking = false) }
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                (activity ?: getApplication<Application>()).startActivity(intent)
            }.onFailure { e ->
                _exportState.update {
                    it.copy(isWorking = false, error = e.localizedMessage ?: "Unable to share image.")
                }
            }
        }
    }

    fun saveProjectExplicitly() {
        viewModelScope.launch {
            saveCurrentProjectInternal(autoGenerated = false)
            _exportState.update { it.copy(message = "Saved to My Projects.") }
        }
    }

    private suspend fun saveCurrentProjectInternal(autoGenerated: Boolean) {
        val state = _editorState.value
        val src = state.sourceBitmap ?: return
        val composed = state.composedBitmap ?: return
        val mask = state.alphaMask ?: return
        val ctx = getApplication<Application>()
        val stamp = if (state.currentProjectId > 0L) state.currentProjectId else System.currentTimeMillis()
        val origFile = MediaExportManager.saveBitmapToAppFile(ctx, src, "orig_$stamp.png")
        val cutoutBmp = BitmapEngine.applyAlphaMask(src, mask)
        val cutoutFile = MediaExportManager.saveBitmapToAppFile(ctx, cutoutBmp, "cutout_$stamp.png")
        val editedFile = MediaExportManager.saveBitmapToAppFile(ctx, composed, "edited_$stamp.png")

        val newId = projectRepo.saveProject(
            ProjectEntity(
                id = state.currentProjectId,
                title = state.title,
                originalPath = origFile.absolutePath,
                cutoutPath = cutoutFile.absolutePath,
                editedPath = editedFile.absolutePath,
                mediaType = "IMAGE",
                subjectLabel = state.subjectAnalysis?.subjectCategory ?: if (autoGenerated) "Recent" else "Saved",
                templateId = state.selectedTemplateId,
                updatedAt = System.currentTimeMillis()
            )
        )
        _editorState.update { it.copy(currentProjectId = newId) }
    }

    fun openProjectInEditor(project: ProjectEntity, onReady: () -> Unit) {
        viewModelScope.launch {
            val orig = withContext(Dispatchers.IO) { BitmapEngine.loadBitmapFromPath(project.originalPath, BitmapEngine.EDITOR_WORKING_MAX_DIM) }
            val cutout = withContext(Dispatchers.IO) { BitmapEngine.loadBitmapFromPath(project.cutoutPath, BitmapEngine.EDITOR_WORKING_MAX_DIM) }
            val edited = withContext(Dispatchers.IO) { BitmapEngine.loadBitmapFromPath(project.editedPath, BitmapEngine.EDITOR_WORKING_MAX_DIM) }
            if (orig != null && cutout != null) {
                val mask = withContext(Dispatchers.Default) { BitmapEngine.extractAlphaMask(cutout) }
                undoStack.clear()
                redoStack.clear()
                _editorState.value = EditorUiState(
                    currentProjectId = project.id,
                    title = project.title,
                    sourceBitmap = orig,
                    originalSourcePath = project.originalPath,
                    originalWidth = orig.width,
                    originalHeight = orig.height,
                    alphaMask = mask,
                    composedBitmap = edited ?: cutout,
                    selectedTemplateId = project.templateId
                )
                onReady()
            }
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            projectRepo.deleteProject(project.id)
        }
    }

    override fun onCleared() {
        super.onCleared()
        onDeviceEngine.close()
        liveVideoSegmenter.close()
    }
}
