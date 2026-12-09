package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AudioExportBitrate
import com.example.model.MediaLibraryItem
import com.example.model.MediaProcessingJobState
import com.example.model.MediaType
import com.example.model.UhdEnhanceConfig
import com.example.model.UhdPreset
import com.example.model.UhdTargetResolution
import com.example.ui.components.formatDurationMs

enum class StudioToolTab(val label: String) {
    AI_UPSCALER("AI UHD"),
    CUTTER("Cutter"),
    CONVERTER("Video → Audio")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudioScreen(
    libraryItems: List<MediaLibraryItem>,
    uhdConfig: UhdEnhanceConfig,
    jobState: MediaProcessingJobState,
    onImportVideo: () -> Unit,
    onImportAudio: () -> Unit,
    onUpscaleVideoToUhd: (source: MediaLibraryItem, config: UhdEnhanceConfig, targetRes: UhdTargetResolution, title: String) -> Unit,
    onTrimMedia: (source: MediaLibraryItem, startMs: Long, endMs: Long, title: String) -> Unit,
    onConvertVideoToAudio: (source: MediaLibraryItem, bitrate: AudioExportBitrate, trimStartMs: Long?, trimEndMs: Long?, title: String) -> Unit,
    onPreviewClip: (item: MediaLibraryItem, startMs: Long) -> Unit,
    onPlayExportedItem: (MediaLibraryItem) -> Unit,
    onCancelJob: () -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(StudioToolTab.AI_UPSCALER) }

    val videoItems = remember(libraryItems) { libraryItems.filter { it.mediaType == MediaType.VIDEO } }
    var selectedVideoId by remember(videoItems) { mutableStateOf(videoItems.firstOrNull()?.id) }
    var selectedCutterId by remember(libraryItems) { mutableStateOf(libraryItems.firstOrNull()?.id) }

    val selectedVideo = videoItems.firstOrNull { it.id == selectedVideoId } ?: videoItems.firstOrNull()
    val selectedCutterItem = libraryItems.firstOrNull { it.id == selectedCutterId } ?: libraryItems.firstOrNull()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 116.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column {
                Text(stringResource(R.string.studio_title), style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = stringResource(R.string.studio_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Segmented Tool Switcher
        item {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                StudioToolTab.entries.forEachIndexed { idx, tab ->
                    SegmentedButton(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = StudioToolTab.entries.size),
                        modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        // Active Export Progress Banner
        if (jobState.isRunning || jobState.statusMessage != null || jobState.errorMessage != null) {
            item {
                StudioProgressCard(
                    jobState = jobState,
                    onPlayOutput = onPlayExportedItem,
                    onCancel = onCancelJob,
                    onDismiss = onClearMessages
                )
            }
        }

        when (activeTab) {
            StudioToolTab.AI_UPSCALER -> {
                item {
                    MediaSelectorStrip(
                        title = "Select Source Video",
                        items = videoItems,
                        selectedId = selectedVideo?.id,
                        onSelect = { selectedVideoId = it.id },
                        onImportVideo = onImportVideo,
                        onImportAudio = null
                    )
                }

                if (selectedVideo != null) {
                    item {
                        AiUpscalerWorkspace(
                            source = selectedVideo,
                            initialConfig = uhdConfig,
                            isBusy = jobState.isRunning,
                            onStartUpscale = { config, res, outTitle ->
                                onUpscaleVideoToUhd(selectedVideo, config, res, outTitle)
                            }
                        )
                    }
                }
            }

            StudioToolTab.CUTTER -> {
                item {
                    MediaSelectorStrip(
                        title = "Select Video or Audio to Cut",
                        items = libraryItems,
                        selectedId = selectedCutterItem?.id,
                        onSelect = { selectedCutterId = it.id },
                        onImportVideo = onImportVideo,
                        onImportAudio = onImportAudio
                    )
                }

                if (selectedCutterItem != null) {
                    item {
                        MediaCutterWorkspace(
                            source = selectedCutterItem,
                            isBusy = jobState.isRunning,
                            onPreview = { startMs -> onPreviewClip(selectedCutterItem, startMs) },
                            onExportCut = { startMs, endMs, title ->
                                onTrimMedia(selectedCutterItem, startMs, endMs, title)
                            }
                        )
                    }
                }
            }

            StudioToolTab.CONVERTER -> {
                item {
                    MediaSelectorStrip(
                        title = "Select Video to Extract Audio",
                        items = videoItems,
                        selectedId = selectedVideo?.id,
                        onSelect = { selectedVideoId = it.id },
                        onImportVideo = onImportVideo,
                        onImportAudio = null
                    )
                }

                if (selectedVideo != null) {
                    item {
                        VideoToAudioWorkspace(
                            source = selectedVideo,
                            isBusy = jobState.isRunning,
                            onConvert = { bitrate, startMs, endMs, title ->
                                onConvertVideoToAudio(selectedVideo, bitrate, startMs, endMs, title)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MediaSelectorStrip(
    title: String,
    items: List<MediaLibraryItem>,
    selectedId: String?,
    onSelect: (MediaLibraryItem) -> Unit,
    onImportVideo: () -> Unit,
    onImportAudio: (() -> Unit)?
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = onImportVideo,
                        modifier = Modifier.height(40.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Video")
                    }
                    if (onImportAudio != null) {
                        OutlinedButton(
                            onClick = onImportAudio,
                            modifier = Modifier.height(40.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Icon(Icons.Rounded.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Audio")
                        }
                    }
                }
            }

            if (items.isEmpty()) {
                Text(
                    text = "No matching media in Library yet. Import a file or load sample media from Library.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.id }) { item ->
                        val isSelected = item.id == selectedId
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .border(
                                    1.dp,
                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onSelect(item) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (item.mediaType == MediaType.VIDEO) Icons.Rounded.Movie else Icons.Rounded.Headphones,
                                    contentDescription = null,
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (item.durationMs > 0L) {
                                        Text(
                                            text = formatDurationMs(item.durationMs),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiUpscalerWorkspace(
    source: MediaLibraryItem,
    initialConfig: UhdEnhanceConfig,
    isBusy: Boolean,
    onStartUpscale: (config: UhdEnhanceConfig, targetRes: UhdTargetResolution, outTitle: String) -> Unit
) {
    var preset by remember {
        mutableStateOf(
            if (initialConfig.preset == UhdPreset.OFF) UhdPreset.AI_SUPER_RES else initialConfig.preset
        )
    }
    var sharpness by remember { mutableFloatStateOf(0.82f) }
    var edgeRecon by remember { mutableFloatStateOf(0.88f) }
    var denoise by remember { mutableFloatStateOf(0.45f) }
    var contrast by remember { mutableFloatStateOf(0.24f) }
    var saturation by remember { mutableFloatStateOf(0.20f) }
    var targetRes by remember { mutableStateOf(UhdTargetResolution.UHD_2160P) }
    var outputTitle by remember(source.id) { mutableStateOf("${source.title} - UHD") }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                Column {
                    Text("AI Super-Resolution UHD Upscaler", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Multi-stage bilateral denoise, edge-directed AI interpolation, CAS detail & HDR tone curve",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text("Target Output Resolution", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                UhdTargetResolution.entries.forEach { res ->
                    FilterChip(
                        selected = targetRes == res,
                        onClick = { targetRes = res },
                        label = { Text(res.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.testTag("upscale_res_${res.heightPx}")
                    )
                }
            }

            Text("AI Scaling Profile", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    UhdPreset.AI_SUPER_RES,
                    UhdPreset.CINEMA_HDR,
                    UhdPreset.CRYSTAL_UHD,
                    UhdPreset.VIVID_SHARP
                ).forEach { p ->
                    FilterChip(
                        selected = preset == p,
                        onClick = {
                            preset = p
                            val cfg = UhdEnhanceConfig.fromPreset(p)
                            sharpness = cfg.sharpness
                            edgeRecon = cfg.edgeReconstruction
                            denoise = cfg.denoise
                            contrast = cfg.contrast
                            saturation = cfg.saturation
                        },
                        label = { Text(p.displayName) }
                    )
                }
            }

            StudioParamSlider("AI Edge Reconstruction", "${(edgeRecon * 100).toInt()}%", edgeRecon, 0f..1f) {
                preset = UhdPreset.CUSTOM
                edgeRecon = it
            }
            StudioParamSlider("CAS Micro-Detail Sharpness", "${(sharpness * 100).toInt()}%", sharpness, 0f..1f) {
                preset = UhdPreset.CUSTOM
                sharpness = it
            }
            StudioParamSlider("SD De-Block & Denoise", "${(denoise * 100).toInt()}%", denoise, 0f..1f) {
                preset = UhdPreset.CUSTOM
                denoise = it
            }
            StudioParamSlider("HDR Contrast Curve", "${(contrast * 100).toInt()}%", contrast, -0.2f..0.5f) {
                preset = UhdPreset.CUSTOM
                contrast = it
            }
            StudioParamSlider("Perceptual Color Vibrance", "${(saturation * 100).toInt()}%", saturation, -0.2f..0.5f) {
                preset = UhdPreset.CUSTOM
                saturation = it
            }

            OutlinedTextField(
                value = outputTitle,
                onValueChange = { outputTitle = it },
                label = { Text("Exported UHD Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    val cfg = UhdEnhanceConfig(
                        enabled = true,
                        preset = preset,
                        sharpness = sharpness,
                        edgeReconstruction = edgeRecon,
                        denoise = denoise,
                        contrast = contrast,
                        saturation = saturation,
                        brightness = 0.03f
                    )
                    onStartUpscale(cfg, targetRes, outputTitle)
                },
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("start_ai_upscale_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Upscale & Export ${targetRes.label}")
            }
        }
    }
}

@Composable
private fun MediaCutterWorkspace(
    source: MediaLibraryItem,
    isBusy: Boolean,
    onPreview: (startMs: Long) -> Unit,
    onExportCut: (startMs: Long, endMs: Long, title: String) -> Unit
) {
    val totalMs = source.durationMs.coerceAtLeast(10_000L)
    var startMs by remember(source.id) { mutableLongStateOf(0L) }
    var endMs by remember(source.id) { mutableLongStateOf(totalMs) }
    var outputTitle by remember(source.id) { mutableStateOf("${source.title} (Trim)") }

    LaunchedEffect(source.id, totalMs) {
        startMs = 0L
        endMs = totalMs
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        text = if (source.mediaType == MediaType.VIDEO) "Precision Video Cutter" else "Precision Audio Cutter",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Select exact start and end timestamps to trim ${source.title}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Start", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDurationMs(startMs), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Clip Length", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDurationMs((endMs - startMs).coerceAtLeast(0L)), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("End", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(formatDurationMs(endMs), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            RangeSlider(
                value = (startMs.toFloat() / totalMs.toFloat())..(endMs.toFloat() / totalMs.toFloat()),
                onValueChange = { range ->
                    val nextStart = (range.start * totalMs).toLong()
                    val nextEnd = (range.endInclusive * totalMs).toLong()
                    if (nextEnd - nextStart >= 1000L) {
                        startMs = nextStart
                        endMs = nextEnd
                    }
                },
                modifier = Modifier.testTag("cutter_range_slider")
            )

            // Fine-tune nudge buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        onClick = { startMs = (startMs - 1000L).coerceAtLeast(0L) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("Start -1s") }
                    FilledTonalButton(
                        onClick = { startMs = (startMs + 1000L).coerceAtMost(endMs - 1000L) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("Start +1s") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilledTonalButton(
                        onClick = { endMs = (endMs - 1000L).coerceAtLeast(startMs + 1000L) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("End -1s") }
                    FilledTonalButton(
                        onClick = { endMs = (endMs + 1000L).coerceAtMost(totalMs) },
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.height(40.dp)
                    ) { Text("End +1s") }
                }
            }

            OutlinedTextField(
                value = outputTitle,
                onValueChange = { outputTitle = it },
                label = { Text("Trimmed Clip Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onPreview(startMs) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("cutter_preview_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Preview")
                }

                Button(
                    onClick = { onExportCut(startMs, endMs, outputTitle) },
                    enabled = !isBusy && endMs > startMs + 500L,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp)
                        .testTag("cutter_export_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Cut & Save")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VideoToAudioWorkspace(
    source: MediaLibraryItem,
    isBusy: Boolean,
    onConvert: (bitrate: AudioExportBitrate, trimStartMs: Long?, trimEndMs: Long?, title: String) -> Unit
) {
    val totalMs = source.durationMs.coerceAtLeast(10_000L)
    var selectedBitrate by remember { mutableStateOf(AudioExportBitrate.AAC_320) }
    var useCustomRange by remember { mutableStateOf(false) }
    var startMs by remember(source.id) { mutableLongStateOf(0L) }
    var endMs by remember(source.id) { mutableLongStateOf(totalMs) }
    var outputTitle by remember(source.id) { mutableStateOf("${source.title} (Audio)") }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text("Video to Audio Converter", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Extract crisp studio audio (.M4A / AAC) for your Equalizer & Background Play deck",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text("Audio Output Quality", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AudioExportBitrate.entries.forEach { br ->
                    FilterChip(
                        selected = selectedBitrate == br,
                        onClick = { selectedBitrate = br },
                        label = { Text(br.label) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Extract Custom Time Segment", style = MaterialTheme.typography.titleMedium)
                Switch(
                    checked = useCustomRange,
                    onCheckedChange = { useCustomRange = it }
                )
            }

            if (useCustomRange) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("From ${formatDurationMs(startMs)}", style = MaterialTheme.typography.labelMedium)
                    Text("To ${formatDurationMs(endMs)}", style = MaterialTheme.typography.labelMedium)
                }
                RangeSlider(
                    value = (startMs.toFloat() / totalMs.toFloat())..(endMs.toFloat() / totalMs.toFloat()),
                    onValueChange = { range ->
                        val nextStart = (range.start * totalMs).toLong()
                        val nextEnd = (range.endInclusive * totalMs).toLong()
                        if (nextEnd - nextStart >= 1000L) {
                            startMs = nextStart
                            endMs = nextEnd
                        }
                    }
                )
            }

            OutlinedTextField(
                value = outputTitle,
                onValueChange = { outputTitle = it },
                label = { Text("Output Audio Track Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    onConvert(
                        selectedBitrate,
                        if (useCustomRange) startMs else null,
                        if (useCustomRange) endMs else null,
                        outputTitle
                    )
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("convert_video_to_audio_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Convert Video to Audio (.M4A)")
            }
        }
    }
}

@Composable
private fun StudioParamSlider(
    label: String,
    valueLabel: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = range
        )
    }
}

@Composable
private fun StudioProgressCard(
    jobState: MediaProcessingJobState,
    onPlayOutput: (MediaLibraryItem) -> Unit,
    onCancel: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = jobState.statusMessage ?: jobState.errorMessage ?: "Studio Export",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (jobState.errorMessage != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (jobState.isRunning) {
                    TextButton(onClick = onCancel) { Text("Cancel") }
                } else {
                    IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss")
                    }
                }
            }

            if (jobState.isRunning) {
                LinearProgressIndicator(
                    progress = { (jobState.progressPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp),
                    color = MaterialTheme.colorScheme.secondary
                )
            }

            jobState.lastOutputItem?.let { out ->
                if (!jobState.isRunning && jobState.errorMessage == null) {
                    Button(
                        onClick = { onPlayOutput(out) },
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play \"${out.title}\"")
                    }
                }
            }
        }
    }
}
