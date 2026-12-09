package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.example.model.EqualizerConfig
import com.example.model.EqualizerHardwareInfo
import com.example.model.MediaLibraryItem
import com.example.model.MediaTrackOption
import com.example.model.MediaType
import com.example.model.UhdEnhanceConfig
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

data class PlayerUiSnapshot(
    val isConnected: Boolean = false,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentMediaId: String? = null,
    val currentTitle: String = "",
    val currentSubtitle: String = "",
    val currentMediaType: MediaType = MediaType.VIDEO,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedPositionMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val activeCueLines: List<String> = emptyList(),
    val subtitleTracks: List<MediaTrackOption> = emptyList(),
    val audioTracks: List<MediaTrackOption> = emptyList(),
    val errorMessage: String? = null
)

@OptIn(UnstableApi::class)
class PlaybackControllerManager(private val context: Context) {

    private data class PendingPlayback(
        val item: MediaLibraryItem,
        val subtitleFile: File?,
        val startPositionMs: Long,
        val queue: List<MediaLibraryItem>
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var positionTickerJob: Job? = null
    private var autoPlayEnabled = false
    private var pendingPlayback: PendingPlayback? = null
    private var playbackQueue: List<MediaLibraryItem> = emptyList()

    private val _playerState = MutableStateFlow(PlayerUiSnapshot())
    val playerState: StateFlow<PlayerUiSnapshot> = _playerState.asStateFlow()

    private val _eqHardwareInfo = MutableStateFlow(EqualizerHardwareInfo())
    val eqHardwareInfo: StateFlow<EqualizerHardwareInfo> = _eqHardwareInfo.asStateFlow()

    private val _activeController = MutableStateFlow<MediaController?>(null)
    val activeController: StateFlow<MediaController?> = _activeController.asStateFlow()

    private val _queue = MutableStateFlow<List<MediaLibraryItem>>(emptyList())
    val queue: StateFlow<List<MediaLibraryItem>> = _queue.asStateFlow()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
            if (playbackState == Player.STATE_READY) {
                refreshEqualizerInfo()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromController()
            if (
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                !autoPlayEnabled &&
                controller?.repeatMode != Player.REPEAT_MODE_ONE
            ) {
                controller?.pause()
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _playerState.value = _playerState.value.copy(repeatMode = repeatMode)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _playerState.value = _playerState.value.copy(shuffleEnabled = shuffleModeEnabled)
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            _playerState.value = _playerState.value.copy(
                videoWidth = videoSize.width,
                videoHeight = videoSize.height
            )
        }

        override fun onCues(cueGroup: CueGroup) {
            val lines = cueGroup.cues.mapNotNull { cue ->
                cue.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            }
            _playerState.value = _playerState.value.copy(activeCueLines = lines)
        }

        override fun onTracksChanged(tracks: Tracks) {
            updateTracks(tracks)
        }

        override fun onPlayerError(error: PlaybackException) {
            _playerState.value = _playerState.value.copy(
                isBuffering = false,
                isPlaying = false,
                errorMessage = error.localizedMessage ?: "Playback error (${error.errorCodeName})"
            )
        }
    }

    fun connect() {
        if (controller != null || controllerFuture != null) return
        val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future

        future.addListener({
            runCatching {
                val mc = future.get()
                controller = mc
                _activeController.value = mc
                mc.addListener(playerListener)
                syncFromController()
                updateTracks(mc.currentTracks)
                refreshEqualizerInfo()
                startPositionTicker()
                pendingPlayback?.let { pending ->
                    pendingPlayback = null
                    playMedia(pending.item, pending.subtitleFile, pending.startPositionMs, pending.queue)
                }
            }.onFailure { err ->
                controllerFuture = null
                _playerState.value = _playerState.value.copy(
                    isConnected = false,
                    errorMessage = err.localizedMessage
                )
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun disconnect() {
        positionTickerJob?.cancel()
        positionTickerJob = null
        controller?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        controller = null
        _activeController.value = null
    }

    private fun startPositionTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                controller?.let { mc ->
                    val dur = mc.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: _playerState.value.durationMs
                    _playerState.value = _playerState.value.copy(
                        currentPositionMs = mc.currentPosition.coerceAtLeast(0L),
                        durationMs = dur,
                        bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L),
                        playbackSpeed = mc.playbackParameters.speed
                    )
                }
                delay(350L)
            }
        }
    }

    private fun syncFromController() {
        val mc = controller ?: return
        val currentItem = mc.currentMediaItem
        val extras = currentItem?.mediaMetadata?.extras
        val typeName = extras?.getString("mediaType")
        val mediaType = if (typeName == MediaType.AUDIO.name) MediaType.AUDIO else MediaType.VIDEO
        val previousState = _playerState.value
        val dur = mc.duration.takeIf { it > 0L && it != C.TIME_UNSET }
            ?: previousState.durationMs.takeIf { currentItem?.mediaId == previousState.currentMediaId }
            ?: 0L

        _playerState.value = previousState.copy(
            isConnected = true,
            isPlaying = mc.isPlaying,
            isBuffering = mc.playbackState == Player.STATE_BUFFERING,
            currentMediaId = currentItem?.mediaId,
            currentTitle = currentItem?.mediaMetadata?.title?.toString() ?: _playerState.value.currentTitle,
            currentSubtitle = currentItem?.mediaMetadata?.artist?.toString() ?: _playerState.value.currentSubtitle,
            currentMediaType = mediaType,
            currentPositionMs = mc.currentPosition.coerceAtLeast(0L),
            durationMs = dur,
            bufferedPositionMs = mc.bufferedPosition.coerceAtLeast(0L),
            playbackSpeed = mc.playbackParameters.speed,
            shuffleEnabled = mc.shuffleModeEnabled,
            repeatMode = mc.repeatMode,
            errorMessage = null
        )
    }

    private fun updateTracks(tracks: Tracks) {
        val subtitleOpts = mutableListOf<MediaTrackOption>()
        val audioOpts = mutableListOf<MediaTrackOption>()

        tracks.groups.forEachIndexed { groupIdx, group ->
            for (trackIdx in 0 until group.length) {
                val format = group.getTrackFormat(trackIdx)
                val isSelected = group.isTrackSelected(trackIdx)
                val lang = format.language
                val label = format.label
                    ?: lang?.uppercase()
                    ?: "Track ${trackIdx + 1}"

                when (group.type) {
                    C.TRACK_TYPE_TEXT -> subtitleOpts.add(
                        MediaTrackOption(groupIdx, trackIdx, label, lang, isSelected)
                    )
                    C.TRACK_TYPE_AUDIO -> audioOpts.add(
                        MediaTrackOption(groupIdx, trackIdx, label, lang, isSelected)
                    )
                }
            }
        }

        _playerState.value = _playerState.value.copy(
            subtitleTracks = subtitleOpts,
            audioTracks = audioOpts
        )
    }

    fun playMedia(
        item: MediaLibraryItem,
        overrideSubtitleFile: File? = null,
        startPositionMs: Long = item.lastPositionMs,
        queue: List<MediaLibraryItem> = listOf(item)
    ) {
        val mc = controller ?: run {
            pendingPlayback = PendingPlayback(item, overrideSubtitleFile, startPositionMs, queue)
            connect()
            return
        }

        val distinctQueue = queue.distinctBy(MediaLibraryItem::id)
        val normalizedQueue = if (distinctQueue.any { it.id == item.id }) {
            distinctQueue
        } else {
            listOf(item) + distinctQueue
        }
        val mediaItems = normalizedQueue.map { queuedItem ->
            buildMediaItem(
                queuedItem,
                if (queuedItem.id == item.id) overrideSubtitleFile else null
            )
        }
        playbackQueue = normalizedQueue
        _queue.value = normalizedQueue.filter { it.mediaType == MediaType.AUDIO }
        val startIndex = normalizedQueue.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
        _playerState.value = _playerState.value.copy(
            currentMediaId = item.id,
            currentTitle = item.title,
            currentSubtitle = item.subtitleOrArtist,
            currentMediaType = item.mediaType,
            durationMs = item.durationMs,
            errorMessage = null,
            activeCueLines = emptyList()
        )
        mc.setMediaItems(mediaItems, startIndex, startPositionMs.coerceAtLeast(0L))
        mc.prepare()
        mc.playWhenReady = true
    }

    fun playNext() {
        val mc = controller ?: return
        if (mc.hasNextMediaItem()) mc.seekToNextMediaItem()
        else if (playbackQueue.size > 1) mc.seekTo(0, 0L)
    }

    fun playPrevious() {
        val mc = controller ?: return
        if (mc.currentPosition > 3_000L) {
            mc.seekTo(0L)
        } else if (mc.hasPreviousMediaItem()) {
            mc.seekToPreviousMediaItem()
        } else if (playbackQueue.size > 1) {
            mc.seekTo(playbackQueue.lastIndex, 0L)
        }
    }

    fun toggleShuffle() {
        controller?.let { it.shuffleModeEnabled = !it.shuffleModeEnabled }
    }

    fun cycleRepeatMode() {
        controller?.let { mc ->
            mc.repeatMode = when (mc.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
        }
    }

    fun setAutoPlayEnabled(enabled: Boolean) {
        autoPlayEnabled = enabled
    }

    fun reloadWithSubtitle(item: MediaLibraryItem, subtitleFile: File?) {
        val mc = controller ?: return
        val currentPos = mc.currentPosition.coerceAtLeast(0L)
        val wasPlaying = mc.playWhenReady
        val mediaItem = buildMediaItem(item, subtitleFile)
        mc.setMediaItem(mediaItem, currentPos)
        mc.prepare()
        mc.playWhenReady = wasPlaying
    }

    private fun buildMediaItem(item: MediaLibraryItem, overrideSubtitleFile: File?): MediaItem {
        val extras = Bundle().apply {
            putString("mediaType", item.mediaType.name)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(item.title)
            .setArtist(item.subtitleOrArtist)
            .setExtras(extras)
            .build()

        val builder = MediaItem.Builder()
            .setMediaId(item.id)
            .setUri(item.uri)
            .setMediaMetadata(metadata)

        val subFile = overrideSubtitleFile ?: item.attachedSubtitlePath?.let { File(it) }?.takeIf { it.exists() }
        if (subFile != null && subFile.exists()) {
            val mimeType = when (subFile.extension.lowercase()) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }
            val subConfig = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subFile))
                .setMimeType(mimeType)
                .setLanguage("en")
                .setLabel(item.attachedSubtitleLabel ?: subFile.nameWithoutExtension)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()
            builder.setSubtitleConfigurations(listOf(subConfig))
        }

        return builder.build()
    }

    fun togglePlayPause() {
        val mc = controller ?: return
        if (mc.isPlaying) mc.pause() else mc.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun seekBy(deltaMs: Long) {
        val mc = controller ?: return
        val dur = mc.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val target = (mc.currentPosition + deltaMs).coerceIn(0L, dur)
        mc.seekTo(target)
    }

    fun setPlaybackSpeed(speed: Float) {
        val normalizedSpeed = speed.coerceIn(0.25f, 3.0f)
        controller?.setPlaybackSpeed(normalizedSpeed)
        _playerState.value = _playerState.value.copy(playbackSpeed = normalizedSpeed)
    }

    fun selectTrack(trackType: Int, option: MediaTrackOption?) {
        val mc = controller ?: return
        val builder = mc.trackSelectionParameters.buildUpon()
        if (option == null) {
            builder.setTrackTypeDisabled(trackType, true)
        } else {
            builder.setTrackTypeDisabled(trackType, false)
            val groups = mc.currentTracks.groups
            val group = groups.getOrNull(option.groupIndex)?.mediaTrackGroup
            if (group != null) {
                builder.setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
            }
        }
        mc.trackSelectionParameters = builder.build()
    }

    fun sendUhdConfig(config: UhdEnhanceConfig) {
        val mc = controller ?: return
        val args = Bundle().apply {
            putString(PlaybackService.EXTRA_JSON, json.encodeToString(config))
        }
        mc.sendCustomCommand(SessionCommand(PlaybackService.CMD_SET_UHD_ENHANCE, Bundle.EMPTY), args)
    }

    fun sendEqConfig(config: EqualizerConfig) {
        val mc = controller ?: return
        val args = Bundle().apply {
            putString(PlaybackService.EXTRA_JSON, json.encodeToString(config))
        }
        mc.sendCustomCommand(SessionCommand(PlaybackService.CMD_SET_EQ_CONFIG, Bundle.EMPTY), args)
    }

    fun sendBackgroundPlaySetting(enabled: Boolean) {
        val mc = controller ?: return
        val args = Bundle().apply {
            putBoolean(PlaybackService.EXTRA_BOOL, enabled)
        }
        mc.sendCustomCommand(SessionCommand(PlaybackService.CMD_SET_BACKGROUND_PLAY, Bundle.EMPTY), args)
    }

    fun refreshEqualizerInfo() {
        val mc = controller ?: return
        val future = mc.sendCustomCommand(SessionCommand(PlaybackService.CMD_GET_EQ_INFO, Bundle.EMPTY), Bundle.EMPTY)
        future.addListener({
            runCatching {
                val res = future.get()
                val raw = res.extras.getString(PlaybackService.EXTRA_JSON)
                if (!raw.isNullOrBlank()) {
                    _eqHardwareInfo.value = json.decodeFromString<EqualizerHardwareInfo>(raw)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }
}
