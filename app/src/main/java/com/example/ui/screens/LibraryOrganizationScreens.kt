package com.example.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.MediaLibraryItem
import com.example.model.MediaPlaylist

private enum class LibrarySort {
    NAME,
    DATE,
    SIZE
}

@Composable
fun FoldersScreen(
    items: List<MediaLibraryItem>,
    onPlayItem: (MediaLibraryItem, List<MediaLibraryItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    var sort by remember { mutableStateOf(LibrarySort.NAME) }
    var menuOpen by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    val dateSortLabel = stringResource(R.string.sort_date)
    val sizeSortLabel = stringResource(R.string.sort_size)
    val folders = remember(items, sort) {
        items.groupBy { it.folderName.ifBlank { "Imported" } }
            .entries
            .let { entries ->
                when (sort) {
                    LibrarySort.NAME -> entries.sortedBy { it.key.lowercase() }
                    LibrarySort.DATE -> entries.sortedByDescending { entry ->
                        entry.value.maxOfOrNull(MediaLibraryItem::addedAtMs) ?: 0L
                    }
                    LibrarySort.SIZE -> entries.sortedByDescending { entry ->
                        entry.value.sumOf(MediaLibraryItem::fileSizeBytes)
                    }
                }
            }
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = selectedFolder ?: stringResource(R.string.folders_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            BoxMenu(
                expanded = menuOpen,
                onExpandedChange = { menuOpen = it },
                options = listOf(
                    stringResource(R.string.sort_name),
                    stringResource(R.string.sort_date),
                    stringResource(R.string.sort_size)
                ),
                selected = when (sort) {
                    LibrarySort.NAME -> stringResource(R.string.sort_name)
                    LibrarySort.DATE -> stringResource(R.string.sort_date)
                    LibrarySort.SIZE -> stringResource(R.string.sort_size)
                },
                onSelect = { value ->
                    sort = when (value) {
                        dateSortLabel -> LibrarySort.DATE
                        sizeSortLabel -> LibrarySort.SIZE
                        else -> LibrarySort.NAME
                    }
                }
            )
        }

        if (selectedFolder != null) {
            TextButton(onClick = { selectedFolder = null }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                Text(stringResource(R.string.folders_title), modifier = Modifier.padding(start = 8.dp))
            }
        }

        val visibleFolders = folders.filter { selectedFolder == null || it.key == selectedFolder }
        if (folders.isEmpty()) {
            Text(
                stringResource(R.string.folders_empty),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp)
            )
        } else if (selectedFolder != null) {
            val folderItems = visibleFolders.firstOrNull()?.value.orEmpty()
            if (folderItems.isEmpty()) {
                Text(stringResource(R.string.folders_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(folderItems, key = { it.id }) { item ->
                        MediaEntry(item = item, onClick = {
                            onPlayItem(
                                item,
                                if (item.mediaType == com.example.model.MediaType.AUDIO) {
                                    folderItems.filter { it.mediaType == item.mediaType }
                                } else {
                                    listOf(item)
                                }
                            )
                        })
                    }
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(visibleFolders, key = { it.key }) { (name, folderItems) ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { selectedFolder = name },
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.folder_item_count, folderItems.size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                formatBytes(folderItems.sumOf(MediaLibraryItem::fileSizeBytes)),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistsScreen(
    playlists: List<MediaPlaylist>,
    mediaItems: List<MediaLibraryItem>,
    onCreatePlaylist: (String) -> Unit,
    onUpdatePlaylist: (MediaPlaylist) -> Unit,
    onDeletePlaylist: (MediaPlaylist) -> Unit,
    onPlayItem: (MediaLibraryItem, List<MediaLibraryItem>) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedPlaylist by remember { mutableStateOf<MediaPlaylist?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var playlistForEditing by remember { mutableStateOf<MediaPlaylist?>(null) }
    var newName by remember { mutableStateOf("") }
    var menuPlaylist by remember { mutableStateOf<MediaPlaylist?>(null) }
    var sort by remember { mutableStateOf(LibrarySort.NAME) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val sortNameLabel = stringResource(R.string.sort_name)
    val sortDateLabel = stringResource(R.string.sort_date)
    val sortSizeLabel = stringResource(R.string.sort_size)
    val sortedPlaylists = remember(playlists, mediaItems, sort) {
        when (sort) {
            LibrarySort.NAME -> playlists.sortedBy { it.name.lowercase() }
            LibrarySort.DATE -> playlists.sortedByDescending(MediaPlaylist::createdAtMs)
            LibrarySort.SIZE -> playlists.sortedByDescending { playlist ->
                mediaItems.filter { it.id in playlist.mediaIds }.sumOf(MediaLibraryItem::fileSizeBytes)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = selectedPlaylist?.name ?: stringResource(R.string.playlists_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.weight(1f)
            )
            if (selectedPlaylist == null) {
                BoxMenu(
                    expanded = sortMenuOpen,
                    onExpandedChange = { sortMenuOpen = it },
                    options = listOf(sortNameLabel, sortDateLabel, sortSizeLabel),
                    selected = when (sort) {
                        LibrarySort.NAME -> sortNameLabel
                        LibrarySort.DATE -> sortDateLabel
                        LibrarySort.SIZE -> sortSizeLabel
                    },
                    onSelect = { value ->
                        sort = when (value) {
                            sortDateLabel -> LibrarySort.DATE
                            sortSizeLabel -> LibrarySort.SIZE
                            else -> LibrarySort.NAME
                        }
                    }
                )
                IconButton(onClick = { newName = ""; showCreateDialog = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.create_playlist))
                }
            }
        }

        selectedPlaylist?.let { playlist ->
            TextButton(onClick = { selectedPlaylist = null }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null)
                Text(stringResource(R.string.playlists_title), modifier = Modifier.padding(start = 8.dp))
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { playlistForEditing = playlist }) {
                    Text(stringResource(R.string.edit_playlist))
                }
                TextButton(onClick = {
                    onDeletePlaylist(playlist)
                    selectedPlaylist = null
                }) {
                    Text(stringResource(R.string.remove_media_action), color = MaterialTheme.colorScheme.error)
                }
            }
            val tracks = mediaItems.filter { it.id in playlist.mediaIds }
            if (tracks.isEmpty()) {
                Text(
                    stringResource(R.string.playlist_empty),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp)
                )
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tracks, key = { it.id }) { track ->
                        MediaEntry(item = track, onClick = {
                            onPlayItem(
                                track,
                                if (track.mediaType == com.example.model.MediaType.AUDIO) {
                                    tracks.filter { it.mediaType == track.mediaType }
                                } else {
                                    listOf(track)
                                }
                            )
                        })
                    }
                }
            }
        } ?: LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (sortedPlaylists.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.playlists_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 20.dp)
                    )
                }
            } else {
                items(sortedPlaylists, key = { it.id }) { playlist ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable { selectedPlaylist = playlist },
                        color = MaterialTheme.colorScheme.surface,
                        shape = MaterialTheme.shapes.large
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.PlaylistPlay, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Column(modifier = Modifier.weight(1f).padding(start = 12.dp)) {
                                Text(playlist.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    stringResource(R.string.playlist_track_count, playlist.mediaIds.size),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            IconButton(onClick = { menuPlaylist = playlist }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.media_options))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(stringResource(R.string.create_playlist)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.playlist_name)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    enabled = newName.isNotBlank(),
                    onClick = {
                        onCreatePlaylist(newName)
                        showCreateDialog = false
                    }
                ) { Text(stringResource(R.string.create_playlist)) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    playlistForEditing?.let { playlist ->
        PlaylistItemsDialog(
            playlist = playlist,
            mediaItems = mediaItems,
            onDismiss = { playlistForEditing = null },
            onSave = {
                onUpdatePlaylist(playlist.copy(mediaIds = it))
                selectedPlaylist = playlist.copy(mediaIds = it)
                playlistForEditing = null
            }
        )
    }

    menuPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { menuPlaylist = null },
            title = { Text(playlist.name) },
            text = { Text(stringResource(R.string.playlist_menu_hint)) },
            confirmButton = {
                TextButton(onClick = {
                    menuPlaylist = null
                    selectedPlaylist = playlist
                    playlistForEditing = playlist
                }) { Text(stringResource(R.string.edit_playlist)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    onDeletePlaylist(playlist)
                    menuPlaylist = null
                }) { Text(stringResource(R.string.remove_media_action)) }
            }
        )
    }
}

@Composable
fun SettingsScreen(
    isDarkTheme: Boolean,
    autoPlayEnabled: Boolean,
    language: String,
    mediaCount: Int,
    storageBytes: Long,
    hasMediaPermission: Boolean,
    isScanning: Boolean,
    onToggleTheme: () -> Unit,
    onAutoPlayChange: (Boolean) -> Unit,
    onLanguageChange: (String) -> Unit,
    onScanStorage: () -> Unit,
    onOpenStudio: () -> Unit,
    modifier: Modifier = Modifier
) {
    var languageMenu by remember { mutableStateOf(false) }
    val languages = listOf(
        "System default" to stringResource(R.string.language_system_default),
        "English" to stringResource(R.string.language_english),
        "Hindi" to stringResource(R.string.language_hindi)
    )
    val selectedLanguageLabel = languages.firstOrNull { it.first == language }?.second ?: languages.first().second
    val storageSize = formatBytes(storageBytes)
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineMedium)
        SettingsGroup(title = stringResource(R.string.settings_appearance)) {
            SettingsToggle(
                title = stringResource(R.string.settings_dark_theme),
                subtitle = if (isDarkTheme) stringResource(R.string.settings_dark) else stringResource(R.string.settings_light),
                checked = isDarkTheme,
                onCheckedChange = { onToggleTheme() }
            )
            androidx.compose.foundation.layout.Box {
                TextButton(onClick = { languageMenu = true }) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_language))
                        Text(selectedLanguageLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.MoreVert, contentDescription = null)
                }
                DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                    languages.forEach { (value, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            onClick = {
                                onLanguageChange(value)
                                languageMenu = false
                            }
                        )
                    }
                }
            }
        }

        SettingsGroup(title = stringResource(R.string.settings_playback)) {
            SettingsToggle(
                title = stringResource(R.string.settings_auto_play),
                subtitle = stringResource(R.string.settings_auto_play_hint),
                checked = autoPlayEnabled,
                onCheckedChange = onAutoPlayChange
            )
        }

        SettingsGroup(title = stringResource(R.string.settings_storage)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_library_size, mediaCount))
                    Text(
                        if (storageSize.isBlank()) {
                            stringResource(R.string.settings_storage_unknown)
                        } else {
                            storageSize
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(onClick = onScanStorage, enabled = !isScanning) {
                    Text(
                        if (isScanning) stringResource(R.string.media_scan_scanning)
                        else if (hasMediaPermission) stringResource(R.string.media_scan_refresh)
                        else stringResource(R.string.media_scan_allow)
                    )
                }
            }
        }

        SettingsGroup(title = stringResource(R.string.settings_more)) {
            TextButton(onClick = onOpenStudio, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.studio_title), modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.PlayArrow, contentDescription = null)
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun PlaylistItemsDialog(
    playlist: MediaPlaylist,
    mediaItems: List<MediaLibraryItem>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    var selectedIds by remember(playlist) { mutableStateOf(playlist.mediaIds.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_playlist)) },
        text = {
            LazyColumn {
                items(mediaItems, key = { it.id }) { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable {
                            selectedIds = if (item.id in selectedIds) selectedIds - item.id else selectedIds + item.id
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = item.id in selectedIds,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + item.id else selectedIds - item.id
                            }
                        )
                        Column {
                            Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.subtitleOrArtist, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(mediaItems.map { it.id }.filter { it in selectedIds }) }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun MediaEntry(item: MediaLibraryItem, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.subtitleOrArtist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(formatBytes(item.fileSizeBytes), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BoxMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    options: List<String>,
    selected: String,
    onSelect: (String) -> Unit
) {
    androidx.compose.foundation.layout.Box {
        TextButton(onClick = { onExpandedChange(true) }) {
            Text(selected)
            Icon(Icons.Rounded.MoreVert, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        onExpandedChange(false)
                    }
                )
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000_000L -> "%.1f GB".format(bytes / 1_000_000_000f)
    bytes >= 1_000_000L -> "%.0f MB".format(bytes / 1_000_000f)
    bytes >= 1_000L -> "%.0f KB".format(bytes / 1_000f)
    else -> ""
}
