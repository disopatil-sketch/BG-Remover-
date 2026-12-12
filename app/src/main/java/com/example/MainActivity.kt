package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Style
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Style
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ads.AdBannerBar
import com.example.core.ProvideAppLocale
import com.example.core.configureAppCheck
import com.example.core.localizedString
import com.example.data.FavoriteBackgroundEntity
import com.example.ui.components.CloudAiConsentDialog
import com.example.ui.components.PrivacyPolicyBottomSheet
import com.example.ui.navigation.AppRoute
import com.example.ui.screens.BatchScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ImageSelectionScreen
import com.example.ui.screens.LiveVideoScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PremiumScreen
import com.example.ui.screens.ProcessingScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TemplatesScreen
import com.example.ui.theme.BgRemoverTheme
import com.example.ui.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check wiring with launch intent BEFORE Compose UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            val viewModel: MainViewModel = viewModel()
            val settings by viewModel.settings.collectAsStateWithLifecycle()

            ProvideAppLocale(language = settings.language) {
                BgRemoverTheme(themeMode = settings.themeMode) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = MaterialTheme.colorScheme.background
                    ) {
                        BgRemoverAppRoot(viewModel = viewModel)
                    }
                }
            }
        }
    }
}

private data class TopNavItem(
    val route: AppRoute,
    val labelResId: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
private fun BgRemoverAppRoot(viewModel: MainViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allProjects by viewModel.allProjects.collectAsStateWithLifecycle()
    val recentProjects by viewModel.recentProjects.collectAsStateWithLifecycle()
    val favorites by viewModel.favoriteBackgrounds.collectAsStateWithLifecycle()
    val processingState by viewModel.processingState.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    val liveVideoState by viewModel.liveVideoState.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    var showCloudConsentDialog by remember { mutableStateOf(false) }
    var showPrivacySheet by remember { mutableStateOf(false) }

    val topLevelItems = listOf(
        TopNavItem(AppRoute.Home, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
        TopNavItem(AppRoute.LiveVideo, R.string.nav_live_video, Icons.Filled.Videocam, Icons.Outlined.Videocam),
        TopNavItem(AppRoute.Templates, R.string.nav_templates, Icons.Filled.Style, Icons.Outlined.Style),
        TopNavItem(AppRoute.Projects, R.string.nav_projects, Icons.Filled.Collections, Icons.Outlined.Collections),
        TopNavItem(AppRoute.Settings, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
    )

    val showChrome = currentDest?.let { dest ->
        dest.hasRoute<AppRoute.Home>() ||
            dest.hasRoute<AppRoute.LiveVideo>() ||
            dest.hasRoute<AppRoute.Templates>() ||
            dest.hasRoute<AppRoute.Projects>() ||
            dest.hasRoute<AppRoute.Settings>() ||
            dest.hasRoute<AppRoute.ImageSelection>() ||
            dest.hasRoute<AppRoute.Batch>()
    } ?: false

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showChrome && !useNavRail) {
                    Column {
                        AdBannerBar(isPremium = settings.isPremium)
                        NavigationBar {
                            topLevelItems.forEach { item ->
                                val selected = currentDest?.hasRoute(item.route::class) == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(item.route) {
                                            popUpTo<AppRoute.Home> { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = localizedString(item.labelResId)
                                        )
                                    },
                                    label = { Text(localizedString(item.labelResId), maxLines = 1) }
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showChrome && useNavRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        topLevelItems.forEach { item ->
                            val selected = currentDest?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo<AppRoute.Home> { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = localizedString(item.labelResId)
                                    )
                                },
                                label = { Text(localizedString(item.labelResId)) }
                            )
                        }
                    }
                }

                val isFullBleedIntro = currentDest?.let {
                    it.hasRoute<AppRoute.Splash>() || it.hasRoute<AppRoute.Onboarding>()
                } ?: true
                val contentInsetsModifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(if (!isFullBleedIntro) Modifier.statusBarsPadding() else Modifier)
                    .then(if (!isFullBleedIntro && (!showChrome || useNavRail)) Modifier.navigationBarsPadding() else Modifier)

                Column(modifier = contentInsetsModifier) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Splash,
                        modifier = Modifier.weight(1f)
                    ) {
                        composable<AppRoute.Splash> {
                            SplashScreen(
                                onboardingCompleted = settings.onboardingCompleted,
                                onNavigateNext = { goToOnboarding ->
                                    val dest = if (goToOnboarding) AppRoute.Onboarding else AppRoute.Home
                                    navController.navigate(dest) {
                                        popUpTo<AppRoute.Splash> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<AppRoute.Onboarding> {
                            OnboardingScreen(
                                onFinish = {
                                    viewModel.completeOnboarding()
                                    navController.navigate(AppRoute.Home) {
                                        popUpTo<AppRoute.Onboarding> { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable<AppRoute.Home> {
                            HomeScreen(
                                isPremium = settings.isPremium,
                                recentProjects = recentProjects,
                                onOpenImageSelection = { navController.navigate(AppRoute.ImageSelection) },
                                onOpenLiveVideo = { navController.navigate(AppRoute.LiveVideo) },
                                onOpenBatch = { navController.navigate(AppRoute.Batch) },
                                onOpenTemplates = { navController.navigate(AppRoute.Templates) },
                                onOpenPremium = { navController.navigate(AppRoute.Premium) },
                                onOpenProjects = { navController.navigate(AppRoute.Projects) },
                                onOpenProject = { proj ->
                                    viewModel.openProjectInEditor(proj) {
                                        navController.navigate(AppRoute.Editor)
                                    }
                                },
                                onQuickGalleryPick = { uri ->
                                    viewModel.processUriForRemoval(uri)
                                    navController.navigate(AppRoute.Processing)
                                },
                                onQuickSample = { id, title ->
                                    viewModel.processSampleAsset(id, title)
                                    navController.navigate(AppRoute.Processing)
                                }
                            )
                        }

                        composable<AppRoute.ImageSelection> {
                            ImageSelectionScreen(
                                cloudAiConsentGranted = settings.cloudAiConsentGranted,
                                onRequestCloudConsent = { showCloudConsentDialog = true },
                                onPickImageUri = { uri, useCloud ->
                                    viewModel.processUriForRemoval(uri, useCloudAi = useCloud)
                                    navController.navigate(AppRoute.Processing)
                                },
                                onPickSample = { id, title ->
                                    viewModel.processSampleAsset(id, title)
                                    navController.navigate(AppRoute.Processing)
                                },
                                onOpenLiveVideo = { navController.navigate(AppRoute.LiveVideo) },
                                onOpenBatch = { navController.navigate(AppRoute.Batch) }
                            )
                        }

                        composable<AppRoute.LiveVideo> {
                            LiveVideoScreen(
                                uiState = liveVideoState,
                                segmenter = viewModel.liveVideoSegmenter,
                                onSelectBgType = viewModel::setLiveBgType,
                                onSelectPresetBg = viewModel::setLivePresetBackground,
                                onSelectCustomBgUri = viewModel::setLiveCustomBackground,
                                onBlurRadiusChange = viewModel::setLiveBlurRadius,
                                onFlipCamera = viewModel::toggleLiveCameraLens,
                                onToggleRecord = viewModel::toggleLiveRecording,
                                onAppendRecordedFrame = viewModel::appendLiveFrameIfRecording,
                                onCaptureSnapshotToEditor = { bmp ->
                                    viewModel.processBitmapForRemoval(bmp, title = "Live Camera Cutout")
                                    navController.navigate(AppRoute.Processing)
                                },
                                onProcessVideoUri = viewModel::processImportedVideoUri,
                                onDismissStatus = viewModel::clearLiveStatus
                            )
                        }

                        composable<AppRoute.Processing> {
                            ProcessingScreen(
                                state = processingState,
                                onDoneNavigateToEditor = {
                                    navController.navigate(AppRoute.Editor) {
                                        popUpTo<AppRoute.Processing> { inclusive = true }
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.Editor> {
                            EditorScreen(
                                uiState = editorState,
                                cloudAiConsentGranted = settings.cloudAiConsentGranted,
                                onRequestCloudConsent = { showCloudConsentDialog = true },
                                onBack = { navController.popBackStack() },
                                onNavigateExport = { navController.navigate(AppRoute.Export) },
                                onSelectTool = viewModel::selectEditorTool,
                                onBrushSizeChange = viewModel::setBrushSize,
                                onBeginBrushStroke = viewModel::beginBrushStroke,
                                onApplyBrushPoint = viewModel::applyBrushPoint,
                                onUndo = viewModel::undoBrush,
                                onRedo = viewModel::redoBrush,
                                onBgTransparent = viewModel::setBackgroundTransparent,
                                onBgSolidColor = viewModel::setBackgroundColor,
                                onBgGradient = viewModel::setBackgroundGradient,
                                onBgBlur = viewModel::setBackgroundBlur,
                                onBgCustomUri = viewModel::setCustomBackgroundUri,
                                onBgPresetDrawable = viewModel::setPresetBackgroundDrawable,
                                onToggleFavoriteBg = { label, p, s ->
                                    viewModel.toggleFavoriteBackground(label, p, s)
                                },
                                onUpdateAdjustments = viewModel::updateAdjustments,
                                onAnalyzeCloudSubject = viewModel::analyzeCurrentSubjectWithCloudAi,
                                onGenerateAiBg = viewModel::generateAiBackground
                            )
                        }

                        composable<AppRoute.Batch> {
                            BatchScreen(
                                batchState = batchState,
                                isPremium = settings.isPremium,
                                onBack = { navController.popBackStack() },
                                onPickMultipleUris = viewModel::addBatchUrisAndStart,
                                onTrySampleBatch = viewModel::loadSampleBatchAndStart,
                                onCancelProcessing = viewModel::cancelBatchProcessing,
                                onRetryFailed = { viewModel.runConcurrentBatchProcessing(retryFailedOnly = true) },
                                onRemoveItem = viewModel::removeBatchItem,
                                onClearQueue = viewModel::clearBatchQueue,
                                onToggleSelectItem = viewModel::toggleBatchItemSelection,
                                onToggleSelectAll = viewModel::setAllBatchItemsSelected,
                                onToggleOriginalPreview = viewModel::toggleBatchOriginalPreview,
                                onSelectBgPreset = viewModel::setBatchBackgroundPreset,
                                onSelectExportFormat = viewModel::setBatchExportFormat,
                                onExportAll = viewModel::exportAllBatchToGallery,
                                onOpenItemInEditor = { item ->
                                    if (viewModel.openBatchItemDirectlyInEditor(item)) {
                                        navController.navigate(AppRoute.Editor)
                                    }
                                },
                                onUpgradePro = { navController.navigate(AppRoute.Premium) }
                            )
                        }

                        composable<AppRoute.Templates> {
                            TemplatesScreen(
                                isPremium = settings.isPremium,
                                rewardedCredits = settings.rewardedHdCredits,
                                onSelectTemplate = { tpl ->
                                    viewModel.setPendingTemplate(tpl)
                                    if (editorState.sourceBitmap != null) {
                                        navController.navigate(AppRoute.Editor)
                                    } else {
                                        navController.navigate(AppRoute.ImageSelection)
                                    }
                                },
                                onGrantRewardedCredit = viewModel::grantRewardedCredit,
                                onOpenPremium = { navController.navigate(AppRoute.Premium) }
                            )
                        }

                        composable<AppRoute.Export> {
                            ExportScreen(
                                previewBitmap = editorState.composedBitmap,
                                exportState = exportState,
                                isPremium = settings.isPremium,
                                rewardedCredits = settings.rewardedHdCredits,
                                outputDimensions = editorState.maxExportDimensions,
                                onBack = { navController.popBackStack() },
                                onSelectFormat = viewModel::setExportFormat,
                                onSelectResolution = viewModel::setExportResolution,
                                onQualityChange = viewModel::setExportQuality,
                                onSaveGallery = viewModel::saveExportToGallery,
                                onSaveProject = viewModel::saveProjectExplicitly,
                                onShare = viewModel::shareExport,
                                onWatchRewardedForCredit = viewModel::grantRewardedCredit,
                                onOpenPremium = { navController.navigate(AppRoute.Premium) }
                            )
                        }

                        composable<AppRoute.Projects> {
                            ProjectsScreen(
                                projects = allProjects,
                                favorites = favorites,
                                onOpenProject = { proj ->
                                    viewModel.openProjectInEditor(proj) {
                                        navController.navigate(AppRoute.Editor)
                                    }
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onRemoveFavorite = { fav: FavoriteBackgroundEntity ->
                                    viewModel.toggleFavoriteBackground(
                                        fav.label,
                                        fav.primaryColorHex.toInt(),
                                        fav.secondaryColorHex.toInt(),
                                        fav.drawableResName
                                    )
                                },
                                onCreateNew = { navController.navigate(AppRoute.ImageSelection) }
                            )
                        }

                        composable<AppRoute.Settings> {
                            SettingsScreen(
                                settings = settings,
                                onThemeChange = viewModel::setThemeMode,
                                onLanguageChange = viewModel::setLanguage,
                                onCloudConsentChange = { granted ->
                                    if (granted) showCloudConsentDialog = true
                                    else viewModel.setCloudAiConsent(false)
                                },
                                onOpenPrivacySheet = { showPrivacySheet = true },
                                onOpenPremium = { navController.navigate(AppRoute.Premium) }
                            )
                        }

                        composable<AppRoute.Premium> {
                            PremiumScreen(
                                settings = settings,
                                onUnlockPlan = viewModel::unlockPremiumPlan,
                                onRestoreFree = viewModel::restoreFreePlan,
                                onRewardedCreditEarned = viewModel::grantRewardedCredit,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    if (showChrome && useNavRail) {
                        AdBannerBar(isPremium = settings.isPremium)
                    }
                }
            }
        }
    }

    if (showCloudConsentDialog) {
        CloudAiConsentDialog(
            onAccept = {
                viewModel.setCloudAiConsent(true)
                showCloudConsentDialog = false
            },
            onDecline = {
                viewModel.setCloudAiConsent(false)
                showCloudConsentDialog = false
            }
        )
    }

    if (showPrivacySheet) {
        PrivacyPolicyBottomSheet(onDismiss = { showPrivacySheet = false })
    }
}
