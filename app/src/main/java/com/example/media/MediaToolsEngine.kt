package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import com.example.model.AudioExportBitrate
import com.example.model.MediaLibraryItem
import com.example.model.MediaProcessingJobState
import com.example.model.MediaType
import com.example.model.StudioJobType
import com.example.model.UhdEnhanceConfig
import com.example.model.UhdTargetResolution
import com.example.playback.UhdEnhanceGlEffect
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class MediaToolsEngine(
    private val context: Context,
    private val onExportCompleted: suspend (MediaLibraryItem) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private val _jobState = MutableStateFlow(MediaProcessingJobState())
    val jobState: StateFlow<MediaProcessingJobState> = _jobState.asStateFlow()

    private var activeTransformer: Transformer? = null
    private var progressRunnable: Runnable? = null

    private val exportDir: File
        get() = File(context.filesDir, "studio_exports").apply {
            if (!exists()) mkdirs()
        }

    fun upscaleVideoToUhd(
        source: MediaLibraryItem,
        uhdConfig: UhdEnhanceConfig,
        targetResolution: UhdTargetResolution,
        outputTitle: String
    ) {
        if (_jobState.value.isRunning) return

        val cleanTitle = outputTitle.trim().ifBlank { "${source.title} (${targetResolution.label})" }
        val safeName = cleanTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(42)
        val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.mp4")

        val mediaItem = MediaItem.fromUri(source.uri)
        val effects = Effects(
            /* audioProcessors = */ emptyList(),
            /* videoEffects = */ UhdEnhanceGlEffect.buildUpscaleEffects(uhdConfig, targetResolution.heightPx)
        )
        val editedItem = EditedMediaItem.Builder(mediaItem)
            .setEffects(effects)
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .build()

        startTransformerJob(
            transformer = transformer,
            editedMediaItem = editedItem,
            outFile = outFile,
            jobType = StudioJobType.AI_UHD_UPSCALE,
            outputTitle = cleanTitle,
            subtitleOrArtist = "AI Enhanced • ${targetResolution.label}",
            outputType = MediaType.VIDEO,
            mimeType = "video/mp4"
        )
    }

    fun trimMedia(
        source: MediaLibraryItem,
        startMs: Long,
        endMs: Long,
        outputTitle: String
    ) {
        if (_jobState.value.isRunning) return
        val safeStart = startMs.coerceAtLeast(0L)
        val safeEnd = endMs.coerceAtLeast(safeStart + 500L)

        val isVideo = source.mediaType == MediaType.VIDEO
        val ext = if (isVideo) "mp4" else "m4a"
        val cleanTitle = outputTitle.trim().ifBlank { "${source.title} (Cut)" }
        val safeName = cleanTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(42)
        val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.$ext")

        val clipping = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(safeStart)
            .setEndPositionMs(safeEnd)
            .build()

        val mediaItem = MediaItem.Builder()
            .setUri(source.uri)
            .setClippingConfiguration(clipping)
            .build()

        val editedItem = EditedMediaItem.Builder(mediaItem).build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .build()

        val builder = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .experimentalSetTrimOptimizationEnabled(true)

        if (!isVideo) {
            builder.setAudioMimeType(MimeTypes.AUDIO_AAC)
        }

        startTransformerJob(
            transformer = builder.build(),
            editedMediaItem = editedItem,
            outFile = outFile,
            jobType = StudioJobType.MEDIA_CUTTER,
            outputTitle = cleanTitle,
            subtitleOrArtist = if (isVideo) "Trimmed Video Clip" else "Trimmed Audio Clip",
            outputType = source.mediaType,
            mimeType = if (isVideo) "video/mp4" else "audio/mp4"
        )
    }

    fun convertVideoToAudio(
        source: MediaLibraryItem,
        bitrate: AudioExportBitrate,
        trimStartMs: Long?,
        trimEndMs: Long?,
        outputTitle: String
    ) {
        if (_jobState.value.isRunning) return

        val cleanTitle = outputTitle.trim().ifBlank { "${source.title} (Audio)" }
        val safeName = cleanTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(42)
        val outFile = File(exportDir, "${safeName}_${System.currentTimeMillis()}.m4a")

        val mediaItemBuilder = MediaItem.Builder().setUri(source.uri)
        if (trimStartMs != null && trimEndMs != null && trimEndMs > trimStartMs + 500L) {
            mediaItemBuilder.setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(trimStartMs.coerceAtLeast(0L))
                    .setEndPositionMs(trimEndMs)
                    .build()
            )
        }

        val editedItem = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveVideo(true)
            .build()

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .build()

        val transformer = Transformer.Builder(context)
            .setEncoderFactory(encoderFactory)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .build()

        startTransformerJob(
            transformer = transformer,
            editedMediaItem = editedItem,
            outFile = outFile,
            jobType = StudioJobType.VIDEO_TO_AUDIO,
            outputTitle = cleanTitle,
            subtitleOrArtist = "Extracted Audio • ${bitrate.label}",
            outputType = MediaType.AUDIO,
            mimeType = "audio/mp4"
        )
    }

    fun cancelActiveJob() {
        stopProgressPolling()
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
        _jobState.value = MediaProcessingJobState(
            isRunning = false,
            statusMessage = "Export cancelled."
        )
    }

    fun clearMessages() {
        _jobState.value = _jobState.value.copy(statusMessage = null, errorMessage = null)
    }

    private fun startTransformerJob(
        transformer: Transformer,
        editedMediaItem: EditedMediaItem,
        outFile: File,
        jobType: StudioJobType,
        outputTitle: String,
        subtitleOrArtist: String,
        outputType: MediaType,
        mimeType: String
    ) {
        activeTransformer = transformer
        _jobState.value = MediaProcessingJobState(
            isRunning = true,
            jobType = jobType,
            progressPercent = 0,
            statusMessage = "${jobType.title} started…"
        )

        transformer.addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                stopProgressPolling()
                activeTransformer = null
                scope.launch {
                    val savedItem = finalizeExport(
                        outFile = outFile,
                        title = outputTitle,
                        subtitleOrArtist = subtitleOrArtist,
                        mediaType = outputType,
                        mimeType = mimeType
                    )
                    onExportCompleted(savedItem)
                    _jobState.value = MediaProcessingJobState(
                        isRunning = false,
                        jobType = jobType,
                        progressPercent = 100,
                        statusMessage = "Saved \"$outputTitle\" to Library",
                        lastOutputItem = savedItem
                    )
                }
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exception: ExportException
            ) {
                stopProgressPolling()
                activeTransformer = null
                runCatching { outFile.delete() }
                _jobState.value = MediaProcessingJobState(
                    isRunning = false,
                    jobType = jobType,
                    progressPercent = 0,
                    errorMessage = exception.localizedMessage
                        ?: "Processing failed (${exception.errorCodeName})"
                )
            }
        })

        transformer.start(editedMediaItem, outFile.absolutePath)
        startProgressPolling(transformer, jobType)
    }

    private fun startProgressPolling(transformer: Transformer, jobType: StudioJobType) {
        stopProgressPolling()
        val holder = ProgressHolder()
        val runnable = object : Runnable {
            override fun run() {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    _jobState.value = _jobState.value.copy(
                        progressPercent = holder.progress.coerceIn(0, 99),
                        statusMessage = "${jobType.title}: ${holder.progress}%"
                    )
                }
                if (_jobState.value.isRunning && state != Transformer.PROGRESS_STATE_NOT_STARTED) {
                    mainHandler.postDelayed(this, 250L)
                }
            }
        }
        progressRunnable = runnable
        mainHandler.postDelayed(runnable, 250L)
    }

    private fun stopProgressPolling() {
        progressRunnable?.let { mainHandler.removeCallbacks(it) }
        progressRunnable = null
    }

    private suspend fun finalizeExport(
        outFile: File,
        title: String,
        subtitleOrArtist: String,
        mediaType: MediaType,
        mimeType: String
    ): MediaLibraryItem = withContext(Dispatchers.IO) {
        var durationMs = 0L
        val retriever = MediaMetadataRetriever()
        runCatching {
            retriever.setDataSource(outFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        }
        runCatching { retriever.release() }

        // Also publish a copy to Scoped MediaStore (Movies/LuminaPlay or Music/LuminaPlay) on Android 10+
        val publicUri = exportToMediaStoreIfSupported(outFile, mediaType, mimeType)

        MediaLibraryItem(
            id = UUID.randomUUID().toString(),
            title = title,
            subtitleOrArtist = subtitleOrArtist,
            uri = publicUri?.toString() ?: Uri.fromFile(outFile).toString(),
            mediaType = mediaType,
            durationMs = durationMs
        )
    }

    private fun exportToMediaStoreIfSupported(
        sourceFile: File,
        mediaType: MediaType,
        mimeType: String
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching {
            val resolver = context.contentResolver
            val collection = if (mediaType == MediaType.VIDEO) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val relPath = if (mediaType == MediaType.VIDEO) {
                "${Environment.DIRECTORY_MOVIES}/LuminaPlay"
            } else {
                "${Environment.DIRECTORY_MUSIC}/LuminaPlay"
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }

            val uri = resolver.insert(collection, values) ?: return null
            resolver.openOutputStream(uri)?.use { outStream ->
                sourceFile.inputStream().use { inStream ->
                    inStream.copyTo(outStream)
                }
            }
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrNull()
    }
}
