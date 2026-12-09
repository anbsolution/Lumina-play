package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.R
import com.example.data.MediaStoreRepository
import com.example.model.MediaType
import com.example.ui.components.MiniPlayerBar
import com.example.ui.screens.EqualizerScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.SubtitlesScreen
import com.example.viewmodel.LuminaViewModel
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data object PlayerRoute

@Serializable
data object StudioRoute

@Serializable
data object EqualizerRoute

@Serializable
data object SubtitlesRoute

private data class NavDestinationItem(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun LuminaApp(
    viewModel: LuminaViewModel,
    isInPipMode: Boolean,
    isFullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = backStackEntry?.destination

    val libraryItems by viewModel.mediaLibrary.collectAsStateWithLifecycle()
    val filter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val activeController by viewModel.playbackManager.activeController.collectAsStateWithLifecycle()
    val uhdConfig by viewModel.uhdConfig.collectAsStateWithLifecycle()
    val eqConfig by viewModel.eqConfig.collectAsStateWithLifecycle()
    val eqHardwareInfo by viewModel.eqHardwareInfo.collectAsStateWithLifecycle()
    val savedSubtitles by viewModel.savedSubtitles.collectAsStateWithLifecycle()
    val subtitleStyle by viewModel.subtitleStyle.collectAsStateWithLifecycle()
    val subtitleUiState by viewModel.subtitleUiState.collectAsStateWithLifecycle()
    val studioJobState by viewModel.studioJobState.collectAsStateWithLifecycle()
    val backgroundPlayEnabled by viewModel.backgroundPlayEnabled.collectAsStateWithLifecycle()
    val openSubtitlesApiKey by viewModel.openSubtitlesApiKey.collectAsStateWithLifecycle()
    val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()
    val mediaSyncUiState by viewModel.mediaSyncUiState.collectAsStateWithLifecycle()

    var requestedNotificationOnce by remember { mutableStateOf(false) }
    var hasMediaPermission by remember {
        mutableStateOf(MediaStoreRepository.hasAnyMediaPermission(context))
    }

    val mediaPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = {
            hasMediaPermission = MediaStoreRepository.hasAnyMediaPermission(context)
        }
    )

    LaunchedEffect(hasMediaPermission) {
        if (hasMediaPermission) viewModel.syncDeviceMedia()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMediaPermission = MediaStoreRepository.hasAnyMediaPermission(context)
                if (hasMediaPermission) viewModel.syncDeviceMedia()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { }
    )

    fun ensureNotificationPermissionForBackgroundPlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !requestedNotificationOnce) {
            requestedNotificationOnce = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            ensureNotificationPermissionForBackgroundPlay()
            viewModel.importLocalMedia(it, MediaType.VIDEO, autoPlay = true)
            navController.navigate(PlayerRoute) {
                launchSingleTop = true
            }
        }
    }

    val studioVideoImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let {
            viewModel.importLocalMedia(it, MediaType.VIDEO, autoPlay = false)
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            ensureNotificationPermissionForBackgroundPlay()
            viewModel.importLocalMedia(it, MediaType.AUDIO, autoPlay = true)
            navController.navigate(PlayerRoute) {
                launchSingleTop = true
            }
        }
    }

    val studioAudioImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importLocalMedia(it, MediaType.AUDIO, autoPlay = false)
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.importLocalSubtitle(it)
        }
    }

    val navItems = remember {
        listOf(
            NavDestinationItem(
                route = LibraryRoute,
                labelRes = R.string.nav_library,
                selectedIcon = Icons.Rounded.VideoLibrary,
                unselectedIcon = Icons.Outlined.VideoLibrary,
                testTag = "nav_library"
            ),
            NavDestinationItem(
                route = PlayerRoute,
                labelRes = R.string.nav_player,
                selectedIcon = Icons.Rounded.PlayCircle,
                unselectedIcon = Icons.Outlined.PlayCircle,
                testTag = "nav_player"
            ),
            NavDestinationItem(
                route = StudioRoute,
                labelRes = R.string.nav_studio,
                selectedIcon = Icons.Rounded.AutoFixHigh,
                unselectedIcon = Icons.Outlined.AutoFixHigh,
                testTag = "nav_studio"
            ),
            NavDestinationItem(
                route = EqualizerRoute,
                labelRes = R.string.nav_equalizer,
                selectedIcon = Icons.Rounded.GraphicEq,
                unselectedIcon = Icons.Outlined.GraphicEq,
                testTag = "nav_equalizer"
            ),
            NavDestinationItem(
                route = SubtitlesRoute,
                labelRes = R.string.nav_subtitles,
                selectedIcon = Icons.Rounded.Subtitles,
                unselectedIcon = Icons.Outlined.Subtitles,
                testTag = "nav_subtitles"
            )
        )
    }

    val isOnPlayerRoute = currentDest?.hasRoute<PlayerRoute>() == true
    val showAppChrome = !isInPipMode && !(isFullscreen && isOnPlayerRoute)

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            contentWindowInsets = if (showAppChrome) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = {
                if (showAppChrome && !useNavRail) {
                    Column {
                        MiniPlayerBar(
                            playerState = playerState,
                            uhdEnabled = uhdConfig.enabled,
                            backgroundPlayEnabled = backgroundPlayEnabled,
                            visible = !isOnPlayerRoute,
                            onOpenPlayer = { navigateToTab(PlayerRoute) },
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onSeekForward = { viewModel.playbackManager.seekBy(10_000L) }
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { item ->
                                val selected = when (item.route) {
                                    is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                    is PlayerRoute -> currentDest?.hasRoute<PlayerRoute>() == true
                                    is StudioRoute -> currentDest?.hasRoute<StudioRoute>() == true
                                    is EqualizerRoute -> currentDest?.hasRoute<EqualizerRoute>() == true
                                    is SubtitlesRoute -> currentDest?.hasRoute<SubtitlesRoute>() == true
                                    else -> false
                                }
                                val label = stringResource(item.labelRes)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateToTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = label,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag(item.testTag)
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
                if (showAppChrome && useNavRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { item ->
                            val selected = when (item.route) {
                                is LibraryRoute -> currentDest?.hasRoute<LibraryRoute>() == true
                                is PlayerRoute -> currentDest?.hasRoute<PlayerRoute>() == true
                                is StudioRoute -> currentDest?.hasRoute<StudioRoute>() == true
                                is EqualizerRoute -> currentDest?.hasRoute<EqualizerRoute>() == true
                                is SubtitlesRoute -> currentDest?.hasRoute<SubtitlesRoute>() == true
                                else -> false
                            }
                            val label = stringResource(item.labelRes)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = LibraryRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<LibraryRoute> {
                            LibraryScreen(
                                items = libraryItems,
                                filter = filter,
                                activeMediaId = playerState.currentMediaId,
                                isPlaying = playerState.isPlaying,
                                isDarkTheme = isDarkTheme,
                                hasMediaPermission = hasMediaPermission,
                                mediaSyncState = mediaSyncUiState,
                                uhdConfig = uhdConfig,
                                backgroundPlayEnabled = backgroundPlayEnabled,
                                onSelectFilter = viewModel::setLibraryFilter,
                                onSyncDeviceMedia = {
                                    if (hasMediaPermission) {
                                        viewModel.syncDeviceMedia()
                                    } else {
                                        mediaPermissionLauncher.launch(MediaStoreRepository.requestedReadPermissions())
                                    }
                                },
                                onToggleTheme = viewModel::toggleAppTheme,
                                onImportVideoClick = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onImportAudioClick = {
                                    audioPickerLauncher.launch(arrayOf("audio/*"))
                                },
                                onAddStreamUrl = { title, url, type ->
                                    ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.addStreamUrl(title, url, type, autoPlay = true)
                                    navigateToTab(PlayerRoute)
                                },
                                onLoadSampleMedia = {
                                    viewModel.loadOpenSourceSampleMedia()
                                },
                                onPlayItem = { item ->
                                    ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.playLibraryItem(item)
                                    navigateToTab(PlayerRoute)
                                },
                                onDeleteItem = viewModel::deleteLibraryItem,
                                onToggleUhdQuick = viewModel::toggleUhdEnabled,
                                onToggleBackgroundPlay = { enabled ->
                                    if (enabled) ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.toggleBackgroundPlay(enabled)
                                },
                                onOpenEqualizer = { navigateToTab(EqualizerRoute) },
                                onOpenSubtitles = { navigateToTab(SubtitlesRoute) },
                                onOpenStudio = { navigateToTab(StudioRoute) }
                            )
                        }

                        composable<PlayerRoute> {
                            PlayerScreen(
                                player = activeController,
                                playerState = playerState,
                                uhdConfig = uhdConfig,
                                subtitleStyle = subtitleStyle,
                                savedSubtitles = savedSubtitles,
                                backgroundPlayEnabled = backgroundPlayEnabled,
                                isFullscreen = isFullscreen,
                                isInPipMode = isInPipMode,
                                onToggleFullscreen = onToggleFullscreen,
                                onEnterPip = onEnterPip,
                                onBackToLibrary = {
                                    if (isFullscreen) onToggleFullscreen()
                                    navigateToTab(LibraryRoute)
                                },
                                onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                                onSeekTo = { viewModel.playbackManager.seekTo(it) },
                                onSeekBy = { viewModel.playbackManager.seekBy(it) },
                                onSetSpeed = { viewModel.playbackManager.setPlaybackSpeed(it) },
                                onSelectUhdPreset = viewModel::selectUhdPreset,
                                onToggleUhdEnabled = viewModel::toggleUhdEnabled,
                                onUpdateUhdSliders = viewModel::updateUhdSliders,
                                onToggleBackgroundPlay = { enabled ->
                                    if (enabled) ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.toggleBackgroundPlay(enabled)
                                },
                                onSelectSubtitleTrack = viewModel::selectSubtitleTrack,
                                onAttachSavedSubtitle = viewModel::attachSubtitleToCurrentMedia,
                                onUpdateSubtitleOffset = { offset ->
                                    viewModel.updateSubtitleStyle(offsetMs = offset, reloadIfOffsetChanged = true)
                                },
                                onOpenEqualizer = {
                                    if (isFullscreen) onToggleFullscreen()
                                    navigateToTab(EqualizerRoute)
                                },
                                onOpenSubtitleDownloader = {
                                    if (isFullscreen) onToggleFullscreen()
                                    navigateToTab(SubtitlesRoute)
                                },
                                onOpenStudioUpscaler = {
                                    if (isFullscreen) onToggleFullscreen()
                                    navigateToTab(StudioRoute)
                                }
                            )
                        }

                        composable<StudioRoute> {
                            StudioScreen(
                                libraryItems = libraryItems,
                                uhdConfig = uhdConfig,
                                jobState = studioJobState,
                                onImportVideo = {
                                    studioVideoImportLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onImportAudio = {
                                    studioAudioImportLauncher.launch(arrayOf("audio/*"))
                                },
                                onUpscaleVideoToUhd = viewModel::upscaleVideoToUhd,
                                onTrimMedia = viewModel::trimMedia,
                                onConvertVideoToAudio = viewModel::convertVideoToAudio,
                                onPreviewClip = { item, startMs ->
                                    ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.playLibraryItem(item, overrideStartMs = startMs)
                                    navigateToTab(PlayerRoute)
                                },
                                onPlayExportedItem = { item ->
                                    ensureNotificationPermissionForBackgroundPlay()
                                    viewModel.playLibraryItem(item, overrideStartMs = 0L)
                                    navigateToTab(PlayerRoute)
                                },
                                onCancelJob = viewModel::cancelStudioJob,
                                onClearMessages = viewModel::clearStudioMessages
                            )
                        }

                        composable<EqualizerRoute> {
                            EqualizerScreen(
                                config = eqConfig,
                                hardwareInfo = eqHardwareInfo,
                                onToggleEnabled = viewModel::toggleEqEnabled,
                                onSelectPreset = viewModel::selectEqPreset,
                                onUpdateBand = viewModel::updateEqBand,
                                onUpdateAudioFx = viewModel::updateAudioFx
                            )
                        }

                        composable<SubtitlesRoute> {
                            SubtitlesScreen(
                                uiState = subtitleUiState,
                                savedSubtitles = savedSubtitles,
                                subtitleStyle = subtitleStyle,
                                openSubtitlesApiKey = openSubtitlesApiKey,
                                activeVideoTitle = playerState.currentTitle.takeIf { it.isNotBlank() },
                                onSearchSubtitles = viewModel::searchSubtitles,
                                onDownloadResult = { result ->
                                    viewModel.downloadSubtitleResult(result, attachToActive = true)
                                },
                                onDownloadUrl = viewModel::downloadSubtitleFromUrl,
                                onImportLocalSubtitle = {
                                    subtitlePickerLauncher.launch(arrayOf("*/*"))
                                },
                                onAttachSubtitle = { sub ->
                                    viewModel.attachSubtitleToCurrentMedia(sub)
                                    navigateToTab(PlayerRoute)
                                },
                                onDeleteSubtitle = viewModel::deleteSavedSubtitle,
                                onUpdateStyle = viewModel::updateSubtitleStyle,
                                onSaveApiKey = viewModel::saveOpenSubtitlesApiKey
                            )
                        }
                    }

                    if (showAppChrome && useNavRail && !isOnPlayerRoute) {
                        MiniPlayerBar(
                            playerState = playerState,
                            uhdEnabled = uhdConfig.enabled,
                            backgroundPlayEnabled = backgroundPlayEnabled,
                            visible = true,
                            onOpenPlayer = { navigateToTab(PlayerRoute) },
                            onTogglePlayPause = { viewModel.playbackManager.togglePlayPause() },
                            onSeekForward = { viewModel.playbackManager.seekBy(10_000L) },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.BottomCenter)
                        )
                    }
                }
            }
        }
    }
}
