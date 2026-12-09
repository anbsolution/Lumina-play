package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import androidx.media3.ui.compose.modifiers.resizeWithContentScale
import androidx.media3.ui.compose.state.rememberPresentationState
import com.example.R
import com.example.model.MediaTrackOption
import com.example.model.MediaLibraryItem
import com.example.model.MediaType
import com.example.model.SubtitleFileItem
import com.example.model.SubtitleStyleConfig
import com.example.model.UhdEnhanceConfig
import com.example.model.UhdPreset
import com.example.playback.PlayerUiSnapshot
import com.example.ui.components.formatDurationMs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

private enum class PlayerAdjustment {
    BRIGHTNESS,
    VOLUME
}

private enum class AspectMode(val label: String, val scale: ContentScale) {
    FIT("Fit", ContentScale.Fit),
    FILL("Fill", ContentScale.Crop),
    STRETCH("Stretch", ContentScale.FillBounds)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerScreen(
    player: Player?,
    playerState: PlayerUiSnapshot,
    audioQueue: List<MediaLibraryItem>,
    uhdConfig: UhdEnhanceConfig,
    subtitleStyle: SubtitleStyleConfig,
    savedSubtitles: List<SubtitleFileItem>,
    backgroundPlayEnabled: Boolean,
    isFullscreen: Boolean,
    isInPipMode: Boolean,
    onToggleFullscreen: () -> Unit,
    onEnterPip: () -> Unit,
    onBackToLibrary: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPlayQueueItem: (MediaLibraryItem) -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSetSpeed: (Float) -> Unit,
    onSelectUhdPreset: (UhdPreset) -> Unit,
    onToggleUhdEnabled: (Boolean) -> Unit,
    onUpdateUhdSliders: (Float, Float, Float, Float, Float, Float, Boolean) -> Unit,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onSelectSubtitleTrack: (MediaTrackOption?) -> Unit,
    onSelectAudioTrack: (MediaTrackOption?) -> Unit,
    onAttachSavedSubtitle: (SubtitleFileItem) -> Unit,
    onUpdateSubtitleOffset: (Long) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenSubtitleDownloader: () -> Unit,
    onOpenStudioUpscaler: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (playerState.currentMediaId == null) {
        EmptyPlayerView(onBackToLibrary = onBackToLibrary, modifier = modifier)
        return
    }

    var showControls by remember { mutableStateOf(true) }
    var controlsLocked by remember { mutableStateOf(false) }
    var aspectMode by remember { mutableStateOf(AspectMode.FIT) }
    var showUhdSheet by remember { mutableStateOf(false) }
    var showSubSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showPlayerOptions by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    var activeAdjustment by remember { mutableStateOf<PlayerAdjustment?>(null) }
    var adjustmentProgress by remember { mutableFloatStateOf(0f) }

    val context = LocalContext.current
    val window = remember(context) { context.findActivity()?.window }
    val initialBrightness = remember(window) { window?.attributes?.screenBrightness ?: -1f }
    var brightness by remember(window) {
        mutableFloatStateOf(initialBrightness.takeIf { it in 0f..1f } ?: 0.5f)
    }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxMusicVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    var volumeProgress by remember(audioManager, maxMusicVolume) {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxMusicVolume
        )
    }

    DisposableEffect(window, initialBrightness) {
        onDispose {
            window?.let {
                it.attributes = it.attributes.apply {
                    screenBrightness = initialBrightness
                }
            }
        }
    }

    LaunchedEffect(showControls, playerState.isPlaying, controlsLocked) {
        if (showControls && playerState.isPlaying && !controlsLocked && playerState.currentMediaType == MediaType.VIDEO) {
            delay(4200L)
            showControls = false
        }
    }

    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val liveFraction = (playerState.currentPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    val sliderValue = if (isScrubbing) scrubFraction else liveFraction
    val displayPosMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else playerState.currentPositionMs

    LaunchedEffect(activeAdjustment, adjustmentProgress) {
        if (activeAdjustment != null) {
            delay(900L)
            activeAdjustment = null
        }
    }

    if (playerState.currentMediaType == MediaType.VIDEO) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(controlsLocked) {
                    detectTapGestures(
                        onTap = { showControls = !showControls },
                        onDoubleTap = { offset ->
                            if (!controlsLocked) {
                                if (offset.x < size.width / 2f) onSeekBy(-10_000L)
                                else onSeekBy(10_000L)
                            }
                        }
                    )
                }
                .pointerInput(controlsLocked, window, maxMusicVolume) {
                    var adjustBrightness = false
                    var volumeDragProgress = volumeProgress
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            adjustBrightness = offset.x < size.width / 2f
                            volumeDragProgress =
                                audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() /
                                    maxMusicVolume
                        },
                        onVerticalDrag = { change, dragAmount ->
                            if (!controlsLocked) {
                                change.consume()
                                val delta = -dragAmount / size.height * 1.5f
                                if (adjustBrightness) {
                                    val updated = (brightness + delta).coerceIn(0.01f, 1f)
                                    brightness = updated
                                    window?.let {
                                        it.attributes = it.attributes.apply {
                                            screenBrightness = updated
                                        }
                                    }
                                    adjustmentProgress = updated
                                    activeAdjustment = PlayerAdjustment.BRIGHTNESS
                                } else {
                                    volumeDragProgress = (volumeDragProgress + delta).coerceIn(0f, 1f)
                                    val volumeLevel = (volumeDragProgress * maxMusicVolume).roundToInt()
                                    audioManager.setStreamVolume(
                                        AudioManager.STREAM_MUSIC,
                                        volumeLevel,
                                        0
                                    )
                                    volumeProgress = volumeLevel.toFloat() / maxMusicVolume
                                    adjustmentProgress = volumeProgress
                                    activeAdjustment = PlayerAdjustment.VOLUME
                                }
                            }
                        }
                    )
                }
        ) {
            if (player != null) {
                val presentationState = rememberPresentationState(player)
                PlayerSurface(
                    player = player,
                    surfaceType = SURFACE_TYPE_TEXTURE_VIEW,
                    modifier = Modifier.resizeWithContentScale(
                        contentScale = aspectMode.scale,
                        sourceSizeDp = presentationState.videoSizeDp
                    )
                )
            }

            // Real-time Subtitle Cue Overlay
            if (playerState.activeCueLines.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = if (showControls && !isInPipMode) 148.dp else 32.dp
                        )
                ) {
                    Surface(
                        color = Color.Black.copy(alpha = subtitleStyle.backgroundAlpha),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = playerState.activeCueLines.joinToString("\n"),
                            color = Color(subtitleStyle.textColorHex),
                            fontSize = subtitleStyle.fontSizeSp.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            if (playerState.isBuffering && !isInPipMode) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (playerState.errorMessage != null && !isInPipMode) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp)
                ) {
                    Text(
                        text = playerState.errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }

            // Overlay Controls (hidden automatically in PiP mode)
            AnimatedVisibility(
                visible = showControls && !isInPipMode,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.fillMaxSize()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.72f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.85f)
                                )
                            )
                        )
                ) {
                    if (controlsLocked) {
                        IconButton(
                            onClick = { controlsLocked = false },
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(16.dp)
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.6f))
                                .testTag("unlock_controls_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.unlock_controls),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    } else {
                        // Top Bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onBackToLibrary,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("player_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to library",
                                    tint = Color.White
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = playerState.currentTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (playerState.videoWidth > 0 && playerState.videoHeight > 0) {
                                    Text(
                                        text = buildString {
                                            append("${playerState.videoWidth}×${playerState.videoHeight} • ${aspectMode.label}")
                                            if (uhdConfig.enabled) append(" • UHD")
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.75f)
                                    )
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { showPlayerOptions = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_options_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.MoreVert,
                                        contentDescription = stringResource(R.string.media_options),
                                        tint = Color.White
                                    )
                                }
                                DropdownMenu(
                                    expanded = showPlayerOptions,
                                    onDismissRequest = { showPlayerOptions = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                stringResource(
                                                    if (uhdConfig.enabled) {
                                                        R.string.player_uhd_enabled
                                                    } else {
                                                        R.string.player_uhd_disabled
                                                    }
                                                )
                                            )
                                        },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                        },
                                        onClick = {
                                            showPlayerOptions = false
                                            showUhdSheet = true
                                        },
                                        modifier = Modifier.testTag("player_uhd_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.pip_mode)) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null)
                                        },
                                        onClick = {
                                            showPlayerOptions = false
                                            onEnterPip()
                                        },
                                        modifier = Modifier.testTag("player_pip_button")
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.lock_controls)) },
                                        leadingIcon = {
                                            Icon(Icons.Rounded.LockOpen, contentDescription = null)
                                        },
                                        onClick = {
                                            showPlayerOptions = false
                                            controlsLocked = true
                                        },
                                        modifier = Modifier.testTag("lock_controls_button")
                                    )
                                }
                            }
                        }

                        // Center Transport Controls
                        Row(
                            modifier = Modifier.align(Alignment.Center),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            IconButton(
                                onClick = { onSeekBy(-10_000L) },
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .testTag("player_seek_back")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay10,
                                    contentDescription = "Rewind 10 seconds",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }

                            IconButton(
                                onClick = onTogglePlayPause,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .testTag("player_play_pause")
                            ) {
                                Icon(
                                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(38.dp)
                                )
                            }

                            IconButton(
                                onClick = { onSeekBy(10_000L) },
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.45f))
                                    .testTag("player_seek_forward")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward10,
                                    contentDescription = "Forward 10 seconds",
                                    tint = Color.White,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        // Bottom Scrub & Quick Tools
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = formatDurationMs(displayPosMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = formatDurationMs(playerState.durationMs),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }

                            Slider(
                                value = sliderValue,
                                onValueChange = {
                                    isScrubbing = true
                                    scrubFraction = it
                                },
                                onValueChangeFinished = {
                                    onSeekTo((scrubFraction * durationMs).toLong())
                                    isScrubbing = false
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = MaterialTheme.colorScheme.primary,
                                    activeTrackColor = MaterialTheme.colorScheme.primary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier.testTag("player_seek_slider")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { showSpeedSheet = true },
                                    modifier = Modifier.testTag("player_speed_button")
                                ) {
                                    Icon(Icons.Rounded.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("${playerState.playbackSpeed}x", color = Color.White)
                                }

                                IconButton(
                                    onClick = { showSubSheet = true },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_subtitles_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Subtitles,
                                        contentDescription = "Audio tracks, subtitles & sync",
                                        tint = Color.White
                                    )
                                }

                                IconButton(
                                    onClick = onOpenEqualizer,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_eq_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = "Studio Equalizer",
                                        tint = Color.White
                                    )
                                }

                                IconButton(
                                    onClick = { onToggleBackgroundPlay(!backgroundPlayEnabled) },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_bg_play_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Headphones,
                                        contentDescription = "Toggle Background Play",
                                        tint = if (backgroundPlayEnabled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.55f)
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val next = (aspectMode.ordinal + 1) % AspectMode.entries.size
                                        aspectMode = AspectMode.entries[next]
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AspectRatio,
                                        contentDescription = "Cycle Aspect Ratio",
                                        tint = Color.White
                                    )
                                }

                                IconButton(
                                    onClick = onToggleFullscreen,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("player_fullscreen_button")
                                ) {
                                    Icon(
                                        imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                        contentDescription = stringResource(R.string.fullscreen_toggle),
                                        tint = Color.White
                                    )
                                }
                            }

                        }
                    }
                }
            }
            if (activeAdjustment != null && !isInPipMode) {
                val isBrightness = activeAdjustment == PlayerAdjustment.BRIGHTNESS
                Surface(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.Black.copy(alpha = 0.72f),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .width(176.dp)
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isBrightness) {
                                Icons.Rounded.Brightness6
                            } else {
                                Icons.Rounded.VolumeUp
                            },
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = stringResource(
                                if (isBrightness) R.string.player_brightness else R.string.player_volume
                            ),
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.28f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(adjustmentProgress.coerceIn(0f, 1f))
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                        Text(
                            text = "${(adjustmentProgress * 100).roundToInt()}%",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
            }
        }
    } else {
        // Hi-Fi Audio Deck View
        AudioPlayerDeck(
            playerState = playerState,
            audioQueue = audioQueue,
            sliderValue = sliderValue,
            displayPosMs = displayPosMs,
            durationMs = durationMs,
            backgroundPlayEnabled = backgroundPlayEnabled,
            onBackToLibrary = onBackToLibrary,
            onTogglePlayPause = onTogglePlayPause,
            onPlayNext = onPlayNext,
            onPlayPrevious = onPlayPrevious,
            onToggleShuffle = onToggleShuffle,
            onCycleRepeatMode = onCycleRepeatMode,
            onPlayQueueItem = onPlayQueueItem,
            onScrubChange = {
                isScrubbing = true
                scrubFraction = it
            },
            onScrubFinish = {
                onSeekTo((scrubFraction * durationMs).toLong())
                isScrubbing = false
            },
            onOpenSpeed = { showSpeedSheet = true },
            onToggleBackgroundPlay = onToggleBackgroundPlay,
            onOpenEqualizer = onOpenEqualizer,
            modifier = modifier
        )
    }

    // Bottom Sheets
    if (showUhdSheet) {
        ModalBottomSheet(onDismissRequest = { showUhdSheet = false }) {
            UhdEnhanceSheetContent(
                config = uhdConfig,
                onToggleEnabled = onToggleUhdEnabled,
                onSelectPreset = onSelectUhdPreset,
                onUpdateSliders = onUpdateUhdSliders,
                onOpenStudioUpscaler = {
                    showUhdSheet = false
                    onOpenStudioUpscaler()
                }
            )
        }
    }

    if (showSubSheet) {
        ModalBottomSheet(onDismissRequest = { showSubSheet = false }) {
            PlayerSubtitlesSheetContent(
                audioTracks = playerState.audioTracks,
                subtitleTracks = playerState.subtitleTracks,
                savedSubtitles = savedSubtitles,
                offsetMs = subtitleStyle.offsetMs,
                onSelectAudioTrack = onSelectAudioTrack,
                onSelectTrack = onSelectSubtitleTrack,
                onAttachSaved = {
                    onAttachSavedSubtitle(it)
                    showSubSheet = false
                },
                onUpdateOffset = onUpdateSubtitleOffset,
                onOpenDownloader = {
                    showSubSheet = false
                    onOpenSubtitleDownloader()
                }
            )
        }
    }

    if (showSpeedSheet) {
        ModalBottomSheet(onDismissRequest = { showSpeedSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Playback Speed", style = MaterialTheme.typography.headlineSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f).forEach { speed ->
                        FilterChip(
                            selected = playerState.playbackSpeed == speed,
                            onClick = {
                                onSetSpeed(speed)
                                showSpeedSheet = false
                            },
                            label = { Text("${speed}x") }
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
@kotlin.OptIn(ExperimentalMaterial3Api::class)
private fun AudioPlayerDeck(
    playerState: PlayerUiSnapshot,
    audioQueue: List<MediaLibraryItem>,
    sliderValue: Float,
    displayPosMs: Long,
    durationMs: Long,
    backgroundPlayEnabled: Boolean,
    onBackToLibrary: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onPlayNext: () -> Unit,
    onPlayPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onPlayQueueItem: (MediaLibraryItem) -> Unit,
    onScrubChange: (Float) -> Unit,
    onScrubFinish: () -> Unit,
    onOpenSpeed: () -> Unit,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showQueue by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.surface,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = onBackToLibrary, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to library")
            }
            Text(stringResource(R.string.now_playing), style = MaterialTheme.typography.titleMedium)
            IconButton(
                onClick = onOpenEqualizer,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("audio_deck_eq_button")
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = "Open Equalizer", tint = MaterialTheme.colorScheme.primary)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(24.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_audio_deck_art),
                contentDescription = stringResource(R.string.album_art),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = playerState.currentTitle,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = playerState.currentSubtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Column(modifier = Modifier.fillMaxWidth()) {
            Slider(
                value = sliderValue,
                onValueChange = onScrubChange,
                onValueChangeFinished = onScrubFinish
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatDurationMs(displayPosMs), style = MaterialTheme.typography.labelMedium)
                Text(formatDurationMs(durationMs), style = MaterialTheme.typography.labelMedium)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(48.dp).testTag("audio_shuffle_button")
            ) {
                Icon(
                    Icons.Rounded.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    tint = if (playerState.shuffleEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onPlayPrevious, modifier = Modifier.size(52.dp).testTag("audio_previous_button")) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = stringResource(R.string.previous_track), modifier = Modifier.size(30.dp))
            }
            IconButton(
                onClick = onTogglePlayPause,
                modifier = Modifier
                    .size(68.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            ) {
                Icon(
                    imageVector = if (playerState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (playerState.isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
            IconButton(onClick = onPlayNext, modifier = Modifier.size(52.dp).testTag("audio_next_button")) {
                Icon(Icons.Rounded.SkipNext, contentDescription = stringResource(R.string.next_track), modifier = Modifier.size(30.dp))
            }
            IconButton(
                onClick = onCycleRepeatMode,
                modifier = Modifier.size(48.dp).testTag("audio_repeat_button")
            ) {
                Icon(
                    if (playerState.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    contentDescription = stringResource(R.string.repeat),
                    tint = if (playerState.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        TextButton(
            onClick = { showQueue = true },
            modifier = Modifier.fillMaxWidth().testTag("audio_queue_button")
        ) {
            Icon(Icons.Rounded.QueueMusic, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.queue_count, audioQueue.size))
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.background_play_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = stringResource(R.string.background_play_enabled),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = backgroundPlayEnabled,
                    onCheckedChange = onToggleBackgroundPlay
                )
            }
        }

        TextButton(onClick = onOpenSpeed) {
            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Playback Speed: ${playerState.playbackSpeed}x")
        }
        Spacer(Modifier.height(16.dp))
    }

    if (showQueue) {
        ModalBottomSheet(onDismissRequest = { showQueue = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(R.string.queue_title), style = MaterialTheme.typography.headlineSmall)
                HorizontalDivider()
                androidx.compose.foundation.lazy.LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 480.dp)
                ) {
                    items(audioQueue, key = { it.id }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onPlayQueueItem(item)
                                    showQueue = false
                                }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    item.title,
                                    color = if (item.id == playerState.currentMediaId) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(item.subtitleOrArtist, style = MaterialTheme.typography.bodySmall)
                            }
                            if (item.id == playerState.currentMediaId) {
                                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UhdEnhanceSheetContent(
    config: UhdEnhanceConfig,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (UhdPreset) -> Unit,
    onUpdateSliders: (Float, Float, Float, Float, Float, Float, Boolean) -> Unit,
    onOpenStudioUpscaler: () -> Unit
) {
    var sharp by remember(config) { mutableFloatStateOf(config.sharpness) }
    var edgeRecon by remember(config) { mutableFloatStateOf(config.edgeReconstruction) }
    var denoise by remember(config) { mutableFloatStateOf(config.denoise) }
    var contrast by remember(config) { mutableFloatStateOf(config.contrast) }
    var sat by remember(config) { mutableFloatStateOf(config.saturation) }
    var bright by remember(config) { mutableFloatStateOf(config.brightness) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.uhd_enhance_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    text = stringResource(R.string.uhd_enhance_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = config.enabled,
                onCheckedChange = onToggleEnabled,
                modifier = Modifier.testTag("uhd_sheet_switch")
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            UhdPreset.entries.filter { it != UhdPreset.CUSTOM }.forEach { preset ->
                FilterChip(
                    selected = config.preset == preset && (preset == UhdPreset.OFF || config.enabled),
                    onClick = { onSelectPreset(preset) },
                    label = { Text(preset.displayName) },
                    modifier = Modifier.testTag("uhd_preset_${preset.name.lowercase()}")
                )
            }
        }

        UhdSliderRow("AI Edge Reconstruction", "${(edgeRecon * 100).toInt()}%", edgeRecon, 0f..1f,
            onValueChange = { edgeRecon = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )
        UhdSliderRow("4K CAS Detail Sharpness", "${(sharp * 100).toInt()}%", sharp, 0f..1f,
            onValueChange = { sharp = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )
        UhdSliderRow("SD De-Block & Denoise", "${(denoise * 100).toInt()}%", denoise, 0f..1f,
            onValueChange = { denoise = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )
        UhdSliderRow("HDR Local Contrast", "${(contrast * 100).toInt()}%", contrast, -0.3f..0.5f,
            onValueChange = { contrast = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )
        UhdSliderRow("Color Vibrance", "${(sat * 100).toInt()}%", sat, -0.3f..0.5f,
            onValueChange = { sat = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )
        UhdSliderRow("Brightness Boost", "${(bright * 100).toInt()}%", bright, -0.2f..0.2f,
            onValueChange = { bright = it },
            onFinished = { onUpdateSliders(sharp, edgeRecon, denoise, contrast, sat, bright, true) }
        )

        Button(
            onClick = onOpenStudioUpscaler,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("open_studio_upscaler_button"),
            shape = RoundedCornerShape(12.dp)
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Export AI Upscaled UHD Video")
        }

        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun UhdSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onFinished,
            valueRange = range
        )
    }
}

@Composable
private fun PlayerSubtitlesSheetContent(
    audioTracks: List<MediaTrackOption>,
    subtitleTracks: List<MediaTrackOption>,
    savedSubtitles: List<SubtitleFileItem>,
    offsetMs: Long,
    onSelectAudioTrack: (MediaTrackOption?) -> Unit,
    onSelectTrack: (MediaTrackOption?) -> Unit,
    onAttachSaved: (SubtitleFileItem) -> Unit,
    onUpdateOffset: (Long) -> Unit,
    onOpenDownloader: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Audio & Subtitles", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onOpenDownloader) {
                Text("Download More")
            }
        }

        if (audioTracks.isNotEmpty()) {
            Text("Audio track", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            audioTracks.forEach { track ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = track.isSelected,
                        onClick = { onSelectAudioTrack(track) }
                    )
                    Text(track.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        // Subtitle Timing Offset
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Sync Offset", style = MaterialTheme.typography.titleMedium)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = { onUpdateOffset(offsetMs - 250L) }) { Text("-0.25s") }
                Text(
                    text = "${if (offsetMs >= 0) "+" else ""}${offsetMs / 1000f}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
                TextButton(onClick = { onUpdateOffset(offsetMs + 250L) }) { Text("+0.25s") }
            }
        }

        if (subtitleTracks.isNotEmpty()) {
            Text("Subtitle track", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = subtitleTracks.none { it.isSelected },
                    onClick = { onSelectTrack(null) }
                )
                Text("Off", modifier = Modifier.padding(start = 8.dp))
            }
            subtitleTracks.forEach { track ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = track.isSelected,
                        onClick = { onSelectTrack(track) }
                    )
                    Text(track.label, modifier = Modifier.padding(start = 8.dp))
                }
            }
        }

        if (savedSubtitles.isNotEmpty()) {
            Text("Downloaded & Local Subtitles", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            savedSubtitles.take(5).forEach { sub ->
                Surface(
                    onClick = { onAttachSaved(sub) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${sub.language} • ${sub.format} • ${sub.source}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("Attach", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun EmptyPlayerView(
    onBackToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = "No active media",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(56.dp)
            )
            Text(
                text = stringResource(R.string.no_media_selected),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onBackToLibrary,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Browse Library")
            }
        }
    }
}
