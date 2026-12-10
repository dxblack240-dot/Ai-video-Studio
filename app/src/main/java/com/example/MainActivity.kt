package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aistudio.aivideostudio.designsystem.theme.AiVideoStudioTheme
import com.aistudio.aivideostudio.designsystem.theme.StudioColors
import com.aistudio.aivideostudio.domain.model.AiCapability
import com.aistudio.aivideostudio.domain.model.TrackType
import com.example.ai.configureAppCheck
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.auth.signOutWithCleanup
import com.example.di.AppContainer
import com.example.navigation.StudioRoute
import com.example.ui.screens.AiDirectorScreen
import com.example.ui.screens.AiVideoGeneratorScreen
import com.example.ui.screens.ExportScreen
import com.example.ui.screens.FilmStylesScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MusicStudioScreen
import com.example.ui.screens.ProjectLibraryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SoundEffectsScreen
import com.example.ui.screens.VideoEditorScreen
import com.example.ui.screens.VoiceStudioScreen
import com.example.ui.screens.VoiceboxScreen
import com.example.firebase.FirebaseAvailability
import com.example.viewmodel.StudioViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.flow.flowOf

private data class TopNavItem(
    val label: String,
    val icon: ImageVector,
    val route: StudioRoute,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    private val appContainer by lazy { AppContainer(applicationContext) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            AiVideoStudioTheme {
                val context = LocalContext.current
                val auth = remember(context) { FirebaseAvailability.authOrNull(context) }
                val isCloudAuthAvailable = remember(context) {
                    FirebaseAvailability.hasGoogleSignInConfig(context)
                }
                val currentUser by remember(auth) {
                    auth?.authStateFlow() ?: flowOf(null)
                }.collectAsStateWithLifecycle(initialValue = auth?.currentUser)
                var useLocalStudioMode by rememberSaveable { mutableStateOf(auth == null) }

                val user = currentUser
                when {
                    user != null -> {
                        val uid = user.uid
                        LaunchedEffect(uid) {
                            appContainer.cloudSyncRepository?.ensureUserProfile(user)
                        }
                        key(uid) {
                            val studioViewModel: StudioViewModel = viewModel(
                                key = uid,
                                factory = viewModelFactory {
                                    initializer { StudioViewModel(appContainer, uid) }
                                }
                            )
                            AiVideoStudioApp(
                                viewModel = studioViewModel,
                                signedInUser = user,
                                isCloudAuthAvailable = isCloudAuthAvailable,
                                onExitLocalMode = { useLocalStudioMode = false }
                            )
                        }
                    }
                    useLocalStudioMode -> {
                        key("local_studio") {
                            val studioViewModel: StudioViewModel = viewModel(
                                key = "local_studio",
                                factory = viewModelFactory {
                                    initializer { StudioViewModel(appContainer, currentUserId = "") }
                                }
                            )
                            AiVideoStudioApp(
                                viewModel = studioViewModel,
                                signedInUser = null,
                                isCloudAuthAvailable = isCloudAuthAvailable,
                                onExitLocalMode = { useLocalStudioMode = false }
                            )
                        }
                    }
                    else -> {
                        AuthScreen(
                            onAuthSuccess = { /* authStateFlow updates reactively */ },
                            onContinueOffline = { useLocalStudioMode = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiVideoStudioApp(
    viewModel: StudioViewModel,
    signedInUser: FirebaseUser?,
    isCloudAuthAvailable: Boolean,
    onExitLocalMode: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()

    val cloudProjectsState by viewModel.cloudProjectsState.collectAsStateWithLifecycle()

    val timelineProject by viewModel.timelineProject.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val filmStyles by viewModel.filmStyles.collectAsStateWithLifecycle()
    val activeStyleId by viewModel.activeStyleId.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hardwareProfile by viewModel.hardwareProfile.collectAsStateWithLifecycle()
    val playheadUs by viewModel.playheadUs.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val selectedClipId by viewModel.selectedClipId.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val storyboard by viewModel.storyboard.collectAsStateWithLifecycle()
    val isDirectorBusy by viewModel.isDirectorBusy.collectAsStateWithLifecycle()
    val directorStreamStatus by viewModel.directorStreamStatus.collectAsStateWithLifecycle()
    val directorError by viewModel.directorError.collectAsStateWithLifecycle()
    val imageGenState by viewModel.imageGenState.collectAsStateWithLifecycle()
    val voiceGenState by viewModel.voiceGenState.collectAsStateWithLifecycle()
    val voiceboxState by viewModel.voiceboxState.collectAsStateWithLifecycle()
    val videoGenState by viewModel.videoGenState.collectAsStateWithLifecycle()
    val musicGenState by viewModel.musicGenState.collectAsStateWithLifecycle()
    val sfxGenState by viewModel.sfxGenState.collectAsStateWithLifecycle()
    val playingPreviewUri by viewModel.playingPreviewUri.collectAsStateWithLifecycle()
    val providerHealth by viewModel.providerHealth.collectAsStateWithLifecycle()
    val statusToast by viewModel.statusToast.collectAsStateWithLifecycle()
    val useHardwarePreview by viewModel.useHardwarePreview.collectAsStateWithLifecycle()
    val isPreparingPreview by viewModel.isPreparingPreview.collectAsStateWithLifecycle()
    val isImportingMedia by viewModel.isImportingMedia.collectAsStateWithLifecycle()
    val exportState by viewModel.exportState.collectAsStateWithLifecycle()

    val activeStyle = remember(filmStyles, activeStyleId) {
        filmStyles.firstOrNull { it.id == activeStyleId }
    }
    val selectedClip = remember(timelineProject, selectedClipId) {
        timelineProject.tracks.flatMap { it.clips }.firstOrNull { it.id == selectedClipId }
    }

    LaunchedEffect(statusToast) {
        statusToast?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeStatusToast()
        }
    }

    val topNavItems = listOf(
        TopNavItem("Home", Icons.Filled.Home, StudioRoute.Home, "nav_home"),
        TopNavItem("Director", Icons.Filled.AutoAwesome, StudioRoute.AiDirector, "nav_director"),
        TopNavItem("Styles", Icons.Filled.Palette, StudioRoute.FilmStyles, "nav_styles"),
        TopNavItem("Editor", Icons.Filled.MovieCreation, StudioRoute.VideoEditor, "nav_editor"),
        TopNavItem("Projects", Icons.Filled.FolderOpen, StudioRoute.ProjectLibrary, "nav_projects")
    )

    val showTopLevelChrome = topNavItems.any { item ->
        backStackEntry?.destination?.hasRoute(item.route::class) == true
    }

    fun navigateTopLevel(route: StudioRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = StudioColors.ObsidianBg,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.navigationBars,
            bottomBar = {
                if (showTopLevelChrome && !useRail) {
                    NavigationBar(containerColor = StudioColors.StudioSurface) {
                        topNavItems.forEach { item ->
                            val selected = backStackEntry?.destination?.hasRoute(item.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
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
                if (showTopLevelChrome && useRail) {
                    NavigationRail(containerColor = StudioColors.StudioSurface) {
                        topNavItems.forEach { item ->
                            val selected = backStackEntry?.destination?.hasRoute(item.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute.Home
                    ) {
                        composable<StudioRoute.Home> {
                            HomeScreen(
                                activeProject = timelineProject,
                                hardwareProfile = hardwareProfile,
                                styleCount = filmStyles.size,
                                onNavigate = { navController.navigate(it) }
                            )
                        }
                        composable<StudioRoute.AiDirector> {
                            AiDirectorScreen(
                                storyboard = storyboard,
                                isBusy = isDirectorBusy,
                                streamStatus = directorStreamStatus,
                                errorMessage = directorError,
                                onGenerateStoryboard = { prompt, dur, lang, gender, mood ->
                                    viewModel.buildStoryboardDraft(prompt, dur, lang, gender, mood)
                                },
                                onUpdateScene = viewModel::updateStoryboardScene,
                                onRegenerateScene = viewModel::regenerateSingleScene,
                                onSendToTimeline = {
                                    viewModel.sendStoryboardToTimeline()
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.AiVideoGenerator> {
                            AiVideoGeneratorScreen(
                                videoProviders = viewModel.allProviders.filter { it.capability == AiCapability.VIDEO_GENERATION },
                                activeStyle = activeStyle,
                                imageGenState = imageGenState,
                                videoGenState = videoGenState,
                                onGenerateKeyframe = viewModel::generateAiKeyframeImage,
                                onAddImageToTimeline = { result, label ->
                                    viewModel.addGeneratedImageClipToTimeline(result, label)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onGenerateVideo = viewModel::generateAiVideo,
                                onCancelVideoGeneration = viewModel::cancelAiVideoGeneration,
                                onAddVideoToTimeline = { result, label ->
                                    viewModel.addGeneratedVideoClipToTimeline(result, label)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.FilmStyles> {
                            FilmStylesScreen(
                                styles = filmStyles,
                                activeStyleId = activeStyleId,
                                onApplyStyle = viewModel::applyFilmStyle,
                                onCreateCustomStyle = viewModel::saveCustomFilmStyle,
                                onImportStyleJson = viewModel::importStyleJson,
                                onShowNotice = viewModel::showNotice,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.VideoEditor> {
                            VideoEditorScreen(
                                project = timelineProject,
                                activeStyle = activeStyle,
                                playheadUs = playheadUs,
                                isPlaying = isPlaying,
                                useHardwarePreview = useHardwarePreview,
                                isPreparingPreview = isPreparingPreview,
                                isImportingMedia = isImportingMedia,
                                compositionPlayerController = viewModel.compositionPlayerController,
                                selectedClipId = selectedClipId,
                                selectedClip = selectedClip,
                                canUndo = canUndo,
                                canRedo = canRedo,
                                onTogglePlay = viewModel::togglePlayPause,
                                onToggleHardwarePreview = viewModel::toggleHardwarePreviewMode,
                                onSeekUs = viewModel::seekToUs,
                                onSelectClip = viewModel::selectClip,
                                onToggleTrackMute = viewModel::toggleTrackMute,
                                onSetTrackVolume = viewModel::setTrackVolume,
                                onUndo = viewModel::undo,
                                onRedo = viewModel::redo,
                                onSplit = viewModel::splitSelectedClip,
                                onTrimDelta = viewModel::trimSelectedClip,
                                onCopy = viewModel::copySelectedClip,
                                onPaste = viewModel::pasteClipAtPlayhead,
                                onDelete = viewModel::deleteSelectedClip,
                                onSetSpeed = viewModel::setSelectedClipSpeed,
                                onUpdateTransform = viewModel::updateSelectedTransform,
                                onUpdateColor = viewModel::updateSelectedColor,
                                onSetTransition = viewModel::setSelectedTransition,
                                onAddText = viewModel::addTextOverlay,
                                onUpdateText = viewModel::updateSelectedText,
                                onUpdateProceduralSpec = viewModel::updateSelectedProceduralSpec,
                                onImportMediaUri = viewModel::addImportedMedia,
                                onOpenExport = { navController.navigate(StudioRoute.Export) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.VoiceStudio> {
                            VoiceStudioScreen(
                                voiceGenState = voiceGenState,
                                playingPreviewUri = playingPreviewUri,
                                onTogglePreview = viewModel::toggleAudioPreview,
                                onSynthesizeVoice = viewModel::generateAndAddVoiceOver,
                                onOpenEditor = { navController.navigate(StudioRoute.VideoEditor) },
                                onBack = {
                                    viewModel.stopAudioPreview()
                                    navController.popBackStack()
                                }
                            )
                        }
                                                composable<StudioRoute.VoiceboxStudio> {
                            VoiceboxScreen(
                                uiState = voiceboxState,
                                playingPreviewUri = playingPreviewUri,
                                onSaveServerUrl = viewModel::updateVoiceboxBaseUrl,
                                onTestAndRefresh = viewModel::testAndRefreshVoicebox,
                                onSelectProfile = viewModel::selectVoiceboxProfile,
                                onCreateProfile = viewModel::createVoiceboxProfile,
                                onUploadSample = viewModel::uploadVoiceboxSample,
                                onDeleteProfile = viewModel::deleteVoiceboxProfile,
                                onGenerateSpeech = viewModel::generateVoiceboxSpeech,
                                onTogglePreview = viewModel::toggleAudioPreview,
                                onAddToTimeline = viewModel::addVoiceboxAudioToTimeline,
                                onOpenEditor = { navController.navigate(StudioRoute.VideoEditor) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.MusicStudio> {
                            MusicStudioScreen(
                                musicGenState = musicGenState,
                                playingPreviewUri = playingPreviewUri,
                                onTogglePreview = viewModel::toggleAudioPreview,
                                onGenerateMusic = viewModel::generateAiMusic,
                                onAddMusicToTimeline = { result, label ->
                                    viewModel.stopAudioPreview()
                                    viewModel.addGeneratedMusicToTimeline(result, label)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onBack = {
                                    viewModel.stopAudioPreview()
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable<StudioRoute.SoundEffects> {
                            SoundEffectsScreen(
                                sfxGenState = sfxGenState,
                                playingPreviewUri = playingPreviewUri,
                                onTogglePreview = viewModel::toggleAudioPreview,
                                onGenerateSfx = viewModel::generateAiSfx,
                                onAddSfxToTimeline = { result, label ->
                                    viewModel.stopAudioPreview()
                                    viewModel.addGeneratedSfxToTimeline(result, label)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onBack = {
                                    viewModel.stopAudioPreview()
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable<StudioRoute.ProjectLibrary> {
                            ProjectLibraryScreen(
                                projects = projects,
                                activeProjectId = timelineProject.projectId,
                                cloudProjectsState = cloudProjectsState,
                                onCreateProject = { title, aspect ->
                                    viewModel.createNewBlankProject(title, aspect)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onOpenProject = { id ->
                                    viewModel.openProject(id)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onRecoverAutosave = { id ->
                                    viewModel.recoverAutosave(id)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onDeleteProject = viewModel::deleteProject,
                                onSyncProjectToCloud = viewModel::syncProjectToCloud,
                                onRestoreCloudProject = { cloud ->
                                    viewModel.restoreCloudProjectToLocal(cloud)
                                    navController.navigate(StudioRoute.VideoEditor)
                                },
                                onDeleteCloudProject = viewModel::deleteCloudProject,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.Export> {
                            ExportScreen(
                                project = timelineProject,
                                hardwareProfile = hardwareProfile,
                                selectedResolution = settings.defaultResolution,
                                selectedFps = settings.defaultFps,
                                exportState = exportState,
                                onSelectResolution = viewModel::updateResolution,
                                onSelectFps = viewModel::updateFps,
                                onStartExport = viewModel::startMp4Export,
                                onCancelExport = viewModel::cancelMp4Export,
                                onResetExport = viewModel::resetExportState,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable<StudioRoute.Settings> {
                            SettingsScreen(
                                settings = settings,
                                providers = viewModel.allProviders,
                                healthResults = providerHealth,
                                signedInDisplayName = signedInUser?.displayName ?: "Local Studio Creator",
                                signedInEmail = signedInUser?.email,
                                isLocalMode = signedInUser == null,
                                isCloudAuthAvailable = isCloudAuthAvailable,
                                onSignOut = {
                                    viewModel.pausePlayback()
                                    if (signedInUser != null) {
                                        signOutWithCleanup(credentialManager, scope)
                                    } else {
                                        onExitLocalMode()
                                    }
                                },
                                onUpdateProxyUrl = viewModel::updateProxyBaseUrl,
                                onUpdateVoiceboxUrl = viewModel::updateVoiceboxBaseUrl,
                                onToggleAutoDuck = viewModel::toggleAutoDuck,
                                onSelectProvider = viewModel::selectProvider,
                                onTestProvider = viewModel::testProviderConnection,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
