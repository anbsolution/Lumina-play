package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddLink
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleFilled
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MediaLibraryItem
import com.example.model.MediaType
import com.example.ui.components.formatDurationMs
import com.example.viewmodel.LibraryFilter
import com.example.viewmodel.MediaSyncUiState

@Composable
fun LibraryScreen(
    items: List<MediaLibraryItem>,
    filter: LibraryFilter,
    activeMediaId: String?,
    isPlaying: Boolean,
    isDarkTheme: Boolean,
    hasMediaPermission: Boolean,
    mediaSyncState: MediaSyncUiState,
    onSelectFilter: (LibraryFilter) -> Unit,
    onSyncDeviceMedia: () -> Unit,
    onToggleTheme: () -> Unit,
    onImportVideoClick: () -> Unit,
    onImportAudioClick: () -> Unit,
    onAddStreamUrl: (title: String, url: String, type: MediaType) -> Unit,
    onLoadSampleMedia: () -> Unit,
    onPlayItem: (MediaLibraryItem) -> Unit,
    onDeleteItem: (MediaLibraryItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var showStreamDialog by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<MediaLibraryItem?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    val filteredItems = remember(items, filter) {
        items.filter { item ->
            when (filter) {
                LibraryFilter.ALL, LibraryFilter.VIDEO -> item.mediaType == MediaType.VIDEO
                LibraryFilter.AUDIO -> item.mediaType == MediaType.AUDIO
            }
        }
    }
    val searchFilteredItems = remember(filteredItems, searchQuery) {
        val query = searchQuery.trim()
        if (query.isBlank()) filteredItems else filteredItems.filter { item ->
            item.title.contains(query, ignoreCase = true) ||
                item.subtitleOrArtist.contains(query, ignoreCase = true) ||
                item.folderName.contains(query, ignoreCase = true)
        }
    }
    val recentItems = remember(searchFilteredItems) { searchFilteredItems.take(5) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.library_header_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = stringResource(R.string.library_media_count, filteredItems.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("toggle_theme_button")
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                        contentDescription = stringResource(
                            if (isDarkTheme) R.string.theme_switch_to_light else R.string.theme_switch_to_dark
                        )
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalButton(
                        onClick = onSyncDeviceMedia,
                        enabled = !mediaSyncState.isScanning,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("sync_device_media_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (mediaSyncState.isScanning) {
                                stringResource(R.string.media_scan_scanning)
                            } else if (hasMediaPermission) {
                                stringResource(R.string.media_scan_refresh)
                            } else {
                                stringResource(R.string.media_scan_allow)
                            }
                        )
                    }
                }

                val scanMessage = when {
                    mediaSyncState.isScanning -> stringResource(R.string.media_scan_scanning_detail)
                    mediaSyncState.errorMessage != null -> mediaSyncState.errorMessage
                    !hasMediaPermission -> stringResource(R.string.media_scan_permission_hint)
                    mediaSyncState.syncedCount != null ->
                        stringResource(R.string.media_scan_complete, mediaSyncState.syncedCount)
                    else -> null
                }
                if (scanMessage != null) {
                    Text(
                        text = scanMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (mediaSyncState.errorMessage != null) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
                if (mediaSyncState.isScanning) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("library_search"),
                placeholder = { Text(stringResource(R.string.library_search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
        }

        // Quick Media Import & Stream Actions
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Button(
                        onClick = onImportVideoClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_video_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_import_video))
                    }
                }
                item {
                    FilledTonalButton(
                        onClick = onImportAudioClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("import_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AudioFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_import_audio))
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { showStreamDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("add_stream_url_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddLink,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_add_stream))
                    }
                }
            }
        }

        item {
            TabRow(selectedTabIndex = if (filter == LibraryFilter.AUDIO) 1 else 0) {
                Tab(
                    selected = filter != LibraryFilter.AUDIO,
                    onClick = { onSelectFilter(LibraryFilter.VIDEO) },
                    text = { Text(stringResource(R.string.library_videos)) },
                    modifier = Modifier.testTag("library_tab_video")
                )
                Tab(
                    selected = filter == LibraryFilter.AUDIO,
                    onClick = { onSelectFilter(LibraryFilter.AUDIO) },
                    text = { Text(stringResource(R.string.library_audio)) },
                    modifier = Modifier.testTag("library_tab_audio")
                )
            }
        }

        if (searchFilteredItems.isNotEmpty() && searchQuery.isBlank()) {
            item {
                Text(stringResource(R.string.library_recent), style = MaterialTheme.typography.titleLarge)
            }
            items(recentItems, key = { "recent:${it.id}" }) { item ->
                MediaLibraryCard(
                    item = item,
                    isActive = item.id == activeMediaId,
                    isPlaying = item.id == activeMediaId && isPlaying,
                    onClick = { onPlayItem(item) },
                    onDelete = { pendingRemoval = item }
                )
            }
            item {
                Text(
                    if (filter == LibraryFilter.AUDIO) stringResource(R.string.library_audio)
                    else stringResource(R.string.library_videos),
                    style = MaterialTheme.typography.titleLarge
                )
            }
        }

        // Empty State or Media List
        if (searchFilteredItems.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleFilled,
                            contentDescription = "Empty media deck",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(52.dp)
                        )
                        Text(
                            text = stringResource(
                                if (items.isEmpty()) R.string.empty_library_title else R.string.empty_library_search_title
                            ),
                            style = MaterialTheme.typography.headlineSmall
                        )
                        Text(
                            text = stringResource(
                                if (items.isEmpty()) R.string.empty_library_body else R.string.empty_library_search_body
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        if (items.isEmpty()) {
                            Button(
                                onClick = onLoadSampleMedia,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.secondary,
                                    contentColor = MaterialTheme.colorScheme.onSecondary
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("load_samples_button")
                            ) {
                                Text(stringResource(R.string.action_load_samples))
                            }
                        }
                    }
                }
            }
        } else {
            items(searchFilteredItems, key = { it.id }) { item ->
                MediaLibraryCard(
                    item = item,
                    isActive = item.id == activeMediaId,
                    isPlaying = item.id == activeMediaId && isPlaying,
                    onClick = { onPlayItem(item) },
                    onDelete = { pendingRemoval = item }
                )
            }
        }
    }

    if (showStreamDialog) {
        AddStreamUrlDialog(
            onDismiss = { showStreamDialog = false },
            onConfirm = { title, url, type ->
                showStreamDialog = false
                onAddStreamUrl(title, url, type)
            }
        )
    }

    pendingRemoval?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { Text(stringResource(R.string.remove_media_title)) },
            text = { Text(stringResource(R.string.remove_media_message, item.title)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRemoval = null
                        onDeleteItem(item)
                    }
                ) {
                    Text(stringResource(R.string.remove_media_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemoval = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun MediaLibraryCard(
    item: MediaLibraryItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    var showOptions by remember { mutableStateOf(false) }
    val borderColor = if (isActive) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    val resumeProgress = if (item.durationMs > 0L && item.lastPositionMs > 0L) {
        (item.lastPositionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isActive) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, borderColor.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("media_card_${item.id}")
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (item.mediaType == MediaType.VIDEO) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (item.mediaType == MediaType.VIDEO) {
                            Icons.Rounded.Movie
                        } else {
                            Icons.Rounded.Headphones
                        },
                        contentDescription = if (item.mediaType == MediaType.VIDEO) "Video item" else "Audio item",
                        tint = if (item.mediaType == MediaType.VIDEO) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }

                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.subtitleOrArtist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.durationMs > 0L) {
                            Text(
                                text = formatDurationMs(item.durationMs),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!item.attachedSubtitleLabel.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "SUB: ${item.attachedSubtitleLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = "Currently playing",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${item.title}",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box {
                    IconButton(
                        onClick = { showOptions = true },
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.media_options),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DropdownMenu(
                        expanded = showOptions,
                        onDismissRequest = { showOptions = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.remove_media_action)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                showOptions = false
                                onDelete()
                            }
                        )
                    }
                }
            }

            if (resumeProgress > 0.01f) {
                LinearProgressIndicator(
                    progress = { resumeProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
    }
}

@Composable
private fun AddStreamUrlDialog(
    onDismiss: () -> Unit,
    onConfirm: (title: String, url: String, type: MediaType) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(MediaType.VIDEO) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Stream URL") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("MP4 / HLS (.m3u8) / MP3 URL") },
                    placeholder = { Text("https://...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedType == MediaType.VIDEO,
                        onClick = { selectedType = MediaType.VIDEO },
                        label = { Text("Video") }
                    )
                    FilterChip(
                        selected = selectedType == MediaType.AUDIO,
                        onClick = { selectedType = MediaType.AUDIO },
                        label = { Text("Audio") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, url, selectedType) },
                enabled = url.trim().startsWith("http")
            ) {
                Text("Play & Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
