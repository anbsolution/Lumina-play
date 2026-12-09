package com.example.viewmodel

import android.app.Application
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MediaPreferencesRepository
import com.example.data.MediaStoreRepository
import com.example.data.SubtitleDownloadRepository
import com.example.media.MediaToolsEngine
import com.example.model.AudioExportBitrate
import com.example.model.EqPreset
import com.example.model.EqualizerConfig
import com.example.model.EqualizerHardwareInfo
import com.example.model.MediaLibraryItem
import com.example.model.MediaPlaylist
import com.example.model.MediaProcessingJobState
import com.example.model.MediaTrackOption
import com.example.model.MediaType
import com.example.model.SubtitleFileItem
import com.example.model.SubtitleSearchResult
import com.example.model.SubtitleStyleConfig
import com.example.model.UhdEnhanceConfig
import com.example.model.UhdPreset
import com.example.model.UhdTargetResolution
import com.example.playback.EqualizerEngine
import com.example.playback.PlaybackControllerManager
import com.example.playback.PlayerUiSnapshot
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibraryFilter {
    ALL,
    VIDEO,
    AUDIO
}

data class SubtitleDownloaderUiState(
    val isSearching: Boolean = false,
    val isDownloading: Boolean = false,
    val searchResults: List<SubtitleSearchResult> = emptyList(),
    val errorMessage: String? = null,
    val statusMessage: String? = null
)

data class MediaSyncUiState(
    val isScanning: Boolean = false,
    val syncedCount: Int? = null,
    val errorMessage: String? = null
)

class LuminaViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = MediaPreferencesRepository(application)
    private val mediaStoreRepository = MediaStoreRepository(application)
    private val subtitleRepo = SubtitleDownloadRepository(application)
    val playbackManager = PlaybackControllerManager(application)
    private val mediaToolsEngine = MediaToolsEngine(application) { exportedItem ->
        prefs.upsertMediaItem(exportedItem)
    }

    val mediaLibrary: StateFlow<List<MediaLibraryItem>> = prefs.mediaLibraryFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedSubtitles: StateFlow<List<SubtitleFileItem>> = prefs.savedSubtitlesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val uhdConfig: StateFlow<UhdEnhanceConfig> = prefs.uhdConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UhdEnhanceConfig())

    val eqConfig: StateFlow<EqualizerConfig> = prefs.eqConfigFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), EqualizerConfig())

    val subtitleStyle: StateFlow<SubtitleStyleConfig> = prefs.subtitleStyleFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SubtitleStyleConfig())

    val backgroundPlayEnabled: StateFlow<Boolean> = prefs.backgroundPlayFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val isDarkTheme: StateFlow<Boolean> = prefs.darkThemeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val autoPlayEnabled: StateFlow<Boolean> = prefs.autoPlayFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val appLanguage: StateFlow<String> = prefs.languageFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "System default")

    val playlists: StateFlow<List<MediaPlaylist>> = prefs.playlistsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val openSubtitlesApiKey: StateFlow<String> = prefs.openSubtitlesApiKeyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    val playerState: StateFlow<PlayerUiSnapshot> = playbackManager.playerState
    val playbackQueue: StateFlow<List<MediaLibraryItem>> = playbackManager.queue
    val eqHardwareInfo: StateFlow<EqualizerHardwareInfo> = playbackManager.eqHardwareInfo
    val studioJobState: StateFlow<MediaProcessingJobState> = mediaToolsEngine.jobState

    private val _libraryFilter = MutableStateFlow(LibraryFilter.VIDEO)
    val libraryFilter: StateFlow<LibraryFilter> = _libraryFilter.asStateFlow()

    private val _subtitleUiState = MutableStateFlow(SubtitleDownloaderUiState())
    val subtitleUiState: StateFlow<SubtitleDownloaderUiState> = _subtitleUiState.asStateFlow()

    private val _mediaSyncUiState = MutableStateFlow(MediaSyncUiState())
    val mediaSyncUiState: StateFlow<MediaSyncUiState> = _mediaSyncUiState.asStateFlow()

    private val _externalOpenRequest = MutableStateFlow(0)
    val externalOpenRequest: StateFlow<Int> = _externalOpenRequest.asStateFlow()

    init {
        playbackManager.connect()

        viewModelScope.launch {
            autoPlayEnabled.collect { enabled ->
                playbackManager.setAutoPlayEnabled(enabled)
            }
        }

        viewModelScope.launch {
            while (isActive) {
                delay(4000L)
                val snap = playerState.value
                val id = snap.currentMediaId
                if (!id.isNullOrBlank() && snap.isPlaying && snap.currentPositionMs > 0L) {
                    prefs.updateMediaPosition(id, snap.currentPositionMs, snap.durationMs)
                }
            }
        }
    }

    override fun onCleared() {
        playbackManager.disconnect()
        super.onCleared()
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _libraryFilter.value = filter
    }

    fun toggleAppTheme() {
        viewModelScope.launch {
            prefs.setDarkTheme(!isDarkTheme.value)
        }
    }

    fun setAutoPlay(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoPlay(enabled) }
    }

    fun setAppLanguage(language: String) {
        viewModelScope.launch { prefs.setLanguage(language) }
    }

    fun createPlaylist(name: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val current = playlists.value
            prefs.savePlaylists(
                listOf(MediaPlaylist(id = UUID.randomUUID().toString(), name = cleanName)) + current
            )
        }
    }

    fun deletePlaylist(playlist: MediaPlaylist) {
        viewModelScope.launch {
            prefs.savePlaylists(playlists.value.filterNot { it.id == playlist.id })
        }
    }

    fun updatePlaylist(playlist: MediaPlaylist) {
        viewModelScope.launch {
            prefs.savePlaylists(playlists.value.map { if (it.id == playlist.id) playlist else it })
        }
    }

    fun syncDeviceMedia() {
        if (_mediaSyncUiState.value.isScanning) return
        _mediaSyncUiState.value = MediaSyncUiState(isScanning = true)
        viewModelScope.launch {
            try {
                val scanResult = withContext(Dispatchers.IO) {
                    mediaStoreRepository.scanDeviceMedia()
                }
                prefs.syncDeviceMedia(scanResult.items, scanResult.scannedMediaTypes)
                _mediaSyncUiState.value = MediaSyncUiState(syncedCount = scanResult.items.size)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                _mediaSyncUiState.value = MediaSyncUiState(
                    errorMessage = error.message ?: "Unable to scan device media."
                )
            }
        }
    }

    fun importLocalMedia(uri: Uri, mediaType: MediaType, autoPlay: Boolean = true) {
        viewModelScope.launch {
            runCatching {
                getApplication<Application>().contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val metadata = extractUriMetadata(uri, mediaType)
            prefs.upsertMediaItem(metadata)
            if (autoPlay) {
                playLibraryItem(metadata)
            }
        }
    }

    fun openExternalMedia(uri: Uri, mediaType: MediaType) {
        setLibraryFilter(if (mediaType == MediaType.AUDIO) LibraryFilter.AUDIO else LibraryFilter.VIDEO)
        _externalOpenRequest.value += 1
        importLocalMedia(uri, mediaType, autoPlay = true)
    }

    fun consumeExternalOpenRequest(request: Int) {
        if (_externalOpenRequest.value == request) {
            _externalOpenRequest.value = 0
        }
    }

    fun addStreamUrl(title: String, url: String, mediaType: MediaType, autoPlay: Boolean = true) {
        val cleanUrl = url.trim()
        if (cleanUrl.isEmpty()) return
        val item = MediaLibraryItem(
            id = UUID.randomUUID().toString(),
            title = title.trim().ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?').ifBlank { "Network Stream" } },
            subtitleOrArtist = "Network Stream",
            uri = cleanUrl,
            mediaType = mediaType
        )
        viewModelScope.launch {
            prefs.upsertMediaItem(item)
            if (autoPlay) {
                playLibraryItem(item)
            }
        }
    }

    fun loadOpenSourceSampleMedia() {
        val samples = listOf(
            MediaLibraryItem(
                id = "sample_big_buck_bunny",
                title = "Big Buck Bunny (1080p HD)",
                subtitleOrArtist = "Blender Foundation • MP4",
                uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 596_000L,
                isSampleStream = true
            ),
            MediaLibraryItem(
                id = "sample_tears_of_steel",
                title = "Tears of Steel (Sci-Fi Short)",
                subtitleOrArtist = "Blender Institute • MP4",
                uri = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4",
                mediaType = MediaType.VIDEO,
                durationMs = 734_000L,
                isSampleStream = true
            ),
            MediaLibraryItem(
                id = "sample_audio_soundhelix",
                title = "SoundHelix Studio Session 01",
                subtitleOrArtist = "T. Schurger • Hi-Fi Audio MP3",
                uri = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
                mediaType = MediaType.AUDIO,
                durationMs = 372_000L,
                isSampleStream = true
            )
        )
        viewModelScope.launch {
            samples.reversed().forEach { prefs.upsertMediaItem(it) }
        }
    }

    fun playLibraryItem(
        item: MediaLibraryItem,
        overrideStartMs: Long? = null,
        queue: List<MediaLibraryItem>? = null
    ) {
        viewModelScope.launch {
            prefs.setLastPlayedId(item.id)
            val style = subtitleStyle.value
            val shiftedFile = item.attachedSubtitlePath?.let { path ->
                withContext(Dispatchers.IO) {
                    subtitleRepo.getShiftedSubtitleFile(path, style.offsetMs)
                }
            }
            val resolvedQueue = queue ?: if (item.mediaType == MediaType.AUDIO) {
                mediaLibrary.value.filter { it.mediaType == MediaType.AUDIO }
            } else {
                listOf(item)
            }
            playbackManager.playMedia(
                item,
                shiftedFile,
                startPositionMs = overrideStartMs ?: item.lastPositionMs,
                queue = resolvedQueue
            )
        }
    }

    fun deleteLibraryItem(item: MediaLibraryItem) {
        viewModelScope.launch {
            if (playerState.value.currentMediaId == item.id) {
                playbackManager.pause()
            }
            prefs.removeMediaItem(item.id)
        }
    }

    fun toggleBackgroundPlay(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setBackgroundPlay(enabled)
            playbackManager.sendBackgroundPlaySetting(enabled)
        }
    }

    // --- AI Video Scaling & UHD Enhance ---
    fun selectUhdPreset(preset: UhdPreset) {
        val next = UhdEnhanceConfig.fromPreset(preset)
        applyUhdConfig(next, commitToPlayer = true)
    }

    fun toggleUhdEnabled(enabled: Boolean) {
        val current = uhdConfig.value
        val next = if (enabled) {
            if (current.preset == UhdPreset.OFF) {
                UhdEnhanceConfig.fromPreset(UhdPreset.AI_SUPER_RES)
            } else {
                current.copy(enabled = true)
            }
        } else {
            current.copy(enabled = false)
        }
        applyUhdConfig(next, commitToPlayer = true)
    }

    fun updateUhdSliders(
        sharpness: Float = uhdConfig.value.sharpness,
        edgeReconstruction: Float = uhdConfig.value.edgeReconstruction,
        denoise: Float = uhdConfig.value.denoise,
        contrast: Float = uhdConfig.value.contrast,
        saturation: Float = uhdConfig.value.saturation,
        brightness: Float = uhdConfig.value.brightness,
        commitToPlayer: Boolean = false
    ) {
        val next = UhdEnhanceConfig(
            enabled = true,
            preset = UhdPreset.CUSTOM,
            sharpness = sharpness,
            edgeReconstruction = edgeReconstruction,
            denoise = denoise,
            contrast = contrast,
            saturation = saturation,
            brightness = brightness
        )
        applyUhdConfig(next, commitToPlayer = commitToPlayer)
    }

    private fun applyUhdConfig(config: UhdEnhanceConfig, commitToPlayer: Boolean) {
        viewModelScope.launch {
            prefs.saveUhdConfig(config)
            if (commitToPlayer) {
                playbackManager.sendUhdConfig(config)
            }
        }
    }

    // --- Studio Tools: AI UHD Upscaler, Cutter, Video-to-Audio Converter ---
    fun upscaleVideoToUhd(
        source: MediaLibraryItem,
        config: UhdEnhanceConfig,
        targetResolution: UhdTargetResolution,
        outputTitle: String
    ) {
        playbackManager.pause()
        mediaToolsEngine.upscaleVideoToUhd(source, config, targetResolution, outputTitle)
    }

    fun trimMedia(
        source: MediaLibraryItem,
        startMs: Long,
        endMs: Long,
        outputTitle: String
    ) {
        playbackManager.pause()
        mediaToolsEngine.trimMedia(source, startMs, endMs, outputTitle)
    }

    fun convertVideoToAudio(
        source: MediaLibraryItem,
        bitrate: AudioExportBitrate,
        trimStartMs: Long?,
        trimEndMs: Long?,
        outputTitle: String
    ) {
        playbackManager.pause()
        mediaToolsEngine.convertVideoToAudio(source, bitrate, trimStartMs, trimEndMs, outputTitle)
    }

    fun cancelStudioJob() {
        mediaToolsEngine.cancelActiveJob()
    }

    fun clearStudioMessages() {
        mediaToolsEngine.clearMessages()
    }

    // --- Studio Equalizer ---
    fun toggleEqEnabled(enabled: Boolean) {
        val next = eqConfig.value.copy(enabled = enabled)
        updateEqConfig(next)
    }

    fun selectEqPreset(preset: EqPreset) {
        val info = eqHardwareInfo.value
        val bands = EqualizerEngine.presetBandsFor(
            preset = preset,
            bandCount = info.bandCount.coerceAtLeast(5),
            minMb = info.minLevelMb,
            maxMb = info.maxLevelMb
        )
        val next = eqConfig.value.copy(
            enabled = true,
            preset = preset,
            bandLevelsMb = bands
        )
        updateEqConfig(next)
    }

    fun updateEqBand(bandIndex: Int, levelMb: Int) {
        val current = eqConfig.value
        val info = eqHardwareInfo.value
        val size = maxOf(info.bandCount, current.bandLevelsMb.size).coerceAtLeast(5)
        val mutable = MutableList(size) { idx -> current.bandLevelsMb.getOrElse(idx) { 0 } }
        if (bandIndex in mutable.indices) {
            mutable[bandIndex] = levelMb.coerceIn(info.minLevelMb, info.maxLevelMb)
        }
        updateEqConfig(
            current.copy(
                enabled = true,
                preset = EqPreset.CUSTOM,
                bandLevelsMb = mutable
            )
        )
    }

    fun updateAudioFx(
        bassBoost: Int = eqConfig.value.bassBoostStrength,
        virtualizer: Int = eqConfig.value.virtualizerStrength,
        loudnessGainMb: Int = eqConfig.value.loudnessGainMb
    ) {
        val next = eqConfig.value.copy(
            enabled = true,
            bassBoostStrength = bassBoost.coerceIn(0, 1000),
            virtualizerStrength = virtualizer.coerceIn(0, 1000),
            loudnessGainMb = loudnessGainMb.coerceIn(0, 1500)
        )
        updateEqConfig(next)
    }

    private fun updateEqConfig(config: EqualizerConfig) {
        viewModelScope.launch {
            prefs.saveEqConfig(config)
            playbackManager.sendEqConfig(config)
        }
    }

    // --- Subtitle Downloader & Styling ---
    fun searchSubtitles(query: String, languageCode: String) {
        viewModelScope.launch {
            _subtitleUiState.value = SubtitleDownloaderUiState(isSearching = true)
            val result = subtitleRepo.searchSubtitles(query, languageCode, openSubtitlesApiKey.value)
            result.fold(
                onSuccess = { list ->
                    _subtitleUiState.value = SubtitleDownloaderUiState(
                        isSearching = false,
                        searchResults = list,
                        statusMessage = if (list.isEmpty()) "No subtitles found." else "Found ${list.size} subtitle tracks"
                    )
                },
                onFailure = { err ->
                    _subtitleUiState.value = SubtitleDownloaderUiState(
                        isSearching = false,
                        errorMessage = err.message ?: "Search failed"
                    )
                }
            )
        }
    }

    fun downloadSubtitleResult(result: SubtitleSearchResult, attachToActive: Boolean = true) {
        viewModelScope.launch {
            _subtitleUiState.value = _subtitleUiState.value.copy(isDownloading = true, errorMessage = null)
            val downloaded = subtitleRepo.downloadSearchResult(result, openSubtitlesApiKey.value)
            downloaded.fold(
                onSuccess = { subItem ->
                    prefs.addSavedSubtitle(subItem)
                    if (attachToActive) {
                        attachSubtitleToCurrentMedia(subItem)
                    }
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        isDownloading = false,
                        statusMessage = "Downloaded \"${subItem.title}\" (${subItem.format})"
                    )
                },
                onFailure = { err ->
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        isDownloading = false,
                        errorMessage = err.message ?: "Failed to download subtitle"
                    )
                }
            )
        }
    }

    fun downloadSubtitleFromUrl(url: String, title: String, language: String) {
        viewModelScope.launch {
            _subtitleUiState.value = _subtitleUiState.value.copy(isDownloading = true, errorMessage = null)
            val downloaded = subtitleRepo.downloadFromUrl(url = url, title = title, language = language)
            downloaded.fold(
                onSuccess = { subItem ->
                    prefs.addSavedSubtitle(subItem)
                    attachSubtitleToCurrentMedia(subItem)
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        isDownloading = false,
                        statusMessage = "Saved & attached \"${subItem.title}\""
                    )
                },
                onFailure = { err ->
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        isDownloading = false,
                        errorMessage = err.message ?: "Invalid or unreachable subtitle URL"
                    )
                }
            )
        }
    }

    fun importLocalSubtitle(uri: Uri) {
        viewModelScope.launch {
            val name = resolveDisplayName(uri)
            val res = subtitleRepo.importLocalSubtitle(uri, name)
            res.fold(
                onSuccess = { subItem ->
                    prefs.addSavedSubtitle(subItem)
                    attachSubtitleToCurrentMedia(subItem)
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        statusMessage = "Imported \"${subItem.title}\""
                    )
                },
                onFailure = { err ->
                    _subtitleUiState.value = _subtitleUiState.value.copy(
                        errorMessage = err.message ?: "Unable to import subtitle"
                    )
                }
            )
        }
    }

    fun attachSubtitleToCurrentMedia(subtitle: SubtitleFileItem) {
        viewModelScope.launch {
            val activeId = playerState.value.currentMediaId
                ?: mediaLibrary.value.firstOrNull { it.mediaType == MediaType.VIDEO }?.id
                ?: return@launch

            prefs.attachSubtitleToMedia(activeId, subtitle.filePath, subtitle.title)
            val targetItem = mediaLibrary.value.firstOrNull { it.id == activeId }?.copy(
                attachedSubtitlePath = subtitle.filePath,
                attachedSubtitleLabel = subtitle.title
            ) ?: return@launch

            val shifted = withContext(Dispatchers.IO) {
                subtitleRepo.getShiftedSubtitleFile(subtitle.filePath, subtitleStyle.value.offsetMs)
            }
            if (playerState.value.currentMediaId == activeId) {
                playbackManager.reloadWithSubtitle(targetItem, shifted)
            }
        }
    }

    fun deleteSavedSubtitle(item: SubtitleFileItem) {
        viewModelScope.launch {
            runCatching { File(item.filePath).delete() }
            prefs.removeSavedSubtitle(item.id)
        }
    }

    fun updateSubtitleStyle(
        fontSizeSp: Float = subtitleStyle.value.fontSizeSp,
        backgroundAlpha: Float = subtitleStyle.value.backgroundAlpha,
        textColorHex: Long = subtitleStyle.value.textColorHex,
        offsetMs: Long = subtitleStyle.value.offsetMs,
        reloadIfOffsetChanged: Boolean = false
    ) {
        val oldOffset = subtitleStyle.value.offsetMs
        val next = SubtitleStyleConfig(
            fontSizeSp = fontSizeSp.coerceIn(12f, 30f),
            backgroundAlpha = backgroundAlpha.coerceIn(0f, 0.95f),
            textColorHex = textColorHex,
            offsetMs = offsetMs.coerceIn(-10_000L, 10_000L)
        )
        viewModelScope.launch {
            prefs.saveSubtitleStyle(next)
            if (reloadIfOffsetChanged && oldOffset != next.offsetMs) {
                val activeId = playerState.value.currentMediaId ?: return@launch
                val activeItem = mediaLibrary.value.firstOrNull { it.id == activeId } ?: return@launch
                val path = activeItem.attachedSubtitlePath ?: return@launch
                val shifted = withContext(Dispatchers.IO) {
                    subtitleRepo.getShiftedSubtitleFile(path, next.offsetMs)
                }
                playbackManager.reloadWithSubtitle(activeItem, shifted)
            }
        }
    }

    fun saveOpenSubtitlesApiKey(key: String) {
        viewModelScope.launch {
            prefs.setOpenSubtitlesApiKey(key)
        }
    }

    fun selectSubtitleTrack(option: MediaTrackOption?) {
        playbackManager.selectTrack(androidx.media3.common.C.TRACK_TYPE_TEXT, option)
    }

    fun selectAudioTrack(option: MediaTrackOption?) {
        playbackManager.selectTrack(androidx.media3.common.C.TRACK_TYPE_AUDIO, option)
    }

    private suspend fun extractUriMetadata(uri: Uri, mediaType: MediaType): MediaLibraryItem =
        withContext(Dispatchers.IO) {
            val context = getApplication<Application>()
            val displayName = resolveDisplayName(uri)
                ?.substringBeforeLast('.')
                ?.ifBlank { null }
                ?: if (mediaType == MediaType.VIDEO) "Imported Video" else "Imported Audio"

            var durationMs = 0L
            var artist: String? = null
            var titleFromMeta: String? = null

            val retriever = MediaMetadataRetriever()
            runCatching {
                retriever.setDataSource(context, uri)
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                titleFromMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            }
            runCatching { retriever.release() }

            MediaLibraryItem(
                id = UUID.randomUUID().toString(),
                title = titleFromMeta?.takeIf { it.isNotBlank() } ?: displayName,
                subtitleOrArtist = artist?.takeIf { it.isNotBlank() }
                    ?: if (mediaType == MediaType.VIDEO) "Local Video" else "Local Audio",
                uri = uri.toString(),
                mediaType = mediaType,
                durationMs = durationMs,
                fileSizeBytes = resolveFileSize(uri)
            )
        }

    private fun resolveFileSize(uri: Uri): Long {
        return getApplication<Application>().contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else 0L
            } else {
                0L
            }
        } ?: 0L
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            getApplication<Application>().contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
