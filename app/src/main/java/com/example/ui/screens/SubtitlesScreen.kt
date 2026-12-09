package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SubtitleFileItem
import com.example.model.SubtitleSearchResult
import com.example.model.SubtitleStyleConfig
import com.example.viewmodel.SubtitleDownloaderUiState

private data class SubLangOption(val code: String, val label: String)

private val subtitleLanguages = listOf(
    SubLangOption("en", "English"),
    SubLangOption("hi", "Hindi"),
    SubLangOption("es", "Spanish"),
    SubLangOption("fr", "French"),
    SubLangOption("ar", "Arabic"),
    SubLangOption("all", "All")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubtitlesScreen(
    uiState: SubtitleDownloaderUiState,
    savedSubtitles: List<SubtitleFileItem>,
    subtitleStyle: SubtitleStyleConfig,
    openSubtitlesApiKey: String,
    activeVideoTitle: String?,
    onSearchSubtitles: (query: String, langCode: String) -> Unit,
    onDownloadResult: (SubtitleSearchResult) -> Unit,
    onDownloadUrl: (url: String, title: String, lang: String) -> Unit,
    onImportLocalSubtitle: () -> Unit,
    onAttachSubtitle: (SubtitleFileItem) -> Unit,
    onDeleteSubtitle: (SubtitleFileItem) -> Unit,
    onUpdateStyle: (fontSize: Float, bgAlpha: Float, colorHex: Long, offsetMs: Long, reload: Boolean) -> Unit,
    onSaveApiKey: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember(activeVideoTitle) { mutableStateOf(activeVideoTitle.orEmpty()) }
    var selectedLang by remember { mutableStateOf("en") }
    var directUrl by remember { mutableStateOf("") }
    var showApiKeyDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 112.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.subtitles_title), style = MaterialTheme.typography.headlineMedium)
                    Text(
                        text = stringResource(R.string.subtitles_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { showApiKeyDialog = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("subtitles_api_key_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Key,
                        contentDescription = "Configure OpenSubtitles API Key",
                        tint = if (openSubtitlesApiKey.isNotBlank()) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Search Online Subtitles Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Online Subtitle Search", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text(stringResource(R.string.subtitles_search_hint)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("subtitle_search_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        subtitleLanguages.forEach { lang ->
                            FilterChip(
                                selected = selectedLang == lang.code,
                                onClick = { selectedLang = lang.code },
                                label = { Text(lang.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onSearchSubtitles(searchQuery, selectedLang) },
                            enabled = searchQuery.isNotBlank() && !uiState.isSearching,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("subtitle_search_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (uiState.isSearching) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Rounded.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Search")
                            }
                        }

                        OutlinedButton(
                            onClick = onImportLocalSubtitle,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("subtitle_import_local_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(".SRT / .VTT")
                        }
                    }

                    // Direct Subtitle URL Box
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = directUrl,
                            onValueChange = { directUrl = it },
                            label = { Text(stringResource(R.string.subtitles_download_url_hint)) },
                            leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("subtitle_direct_url_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                onDownloadUrl(directUrl, searchQuery.ifBlank { "Web Subtitle" }, selectedLang.uppercase())
                                directUrl = ""
                            },
                            enabled = directUrl.trim().startsWith("http") && !uiState.isDownloading,
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("subtitle_direct_url_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Fetch")
                        }
                    }

                    uiState.statusMessage?.let { msg ->
                        Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary)
                    }
                    uiState.errorMessage?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Search Results
        if (uiState.searchResults.isNotEmpty()) {
            item {
                Text("Search Results", style = MaterialTheme.typography.titleLarge)
            }
            items(uiState.searchResults, key = { "${it.source}:${it.id}" }) { result ->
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
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(result.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${result.language} • ${result.source} • ${result.releaseInfo}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = { onDownloadResult(result) },
                            enabled = !uiState.isDownloading,
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text("Get")
                        }
                    }
                }
            }
        }

        // Subtitle Appearance & Sync Controls
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(20.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Appearance & Sync", style = MaterialTheme.typography.titleMedium)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Font Size (${subtitleStyle.fontSizeSp.toInt()}sp)", style = MaterialTheme.typography.bodyMedium)
                        Text("Preview", fontSize = androidx.compose.ui.unit.TextUnit(subtitleStyle.fontSizeSp, androidx.compose.ui.unit.TextUnitType.Sp), color = Color(subtitleStyle.textColorHex))
                    }
                    Slider(
                        value = subtitleStyle.fontSizeSp,
                        onValueChange = {
                            onUpdateStyle(it, subtitleStyle.backgroundAlpha, subtitleStyle.textColorHex, subtitleStyle.offsetMs, false)
                        },
                        valueRange = 13f..28f
                    )

                    Text("Backdrop Opacity (${(subtitleStyle.backgroundAlpha * 100).toInt()}%)", style = MaterialTheme.typography.bodyMedium)
                    Slider(
                        value = subtitleStyle.backgroundAlpha,
                        onValueChange = {
                            onUpdateStyle(subtitleStyle.fontSizeSp, it, subtitleStyle.textColorHex, subtitleStyle.offsetMs, false)
                        },
                        valueRange = 0f..0.9f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Text Color:", style = MaterialTheme.typography.bodyMedium)
                        listOf(
                            0xFFFFFFFFL to "White",
                            0xFFFACC15L to "Cinema Gold",
                            0xFF38BDF8L to "Cyan"
                        ).forEach { (hex, label) ->
                            FilterChip(
                                selected = subtitleStyle.textColorHex == hex,
                                onClick = {
                                    onUpdateStyle(subtitleStyle.fontSizeSp, subtitleStyle.backgroundAlpha, hex, subtitleStyle.offsetMs, false)
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Global Sync Offset", style = MaterialTheme.typography.bodyMedium)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                onUpdateStyle(subtitleStyle.fontSizeSp, subtitleStyle.backgroundAlpha, subtitleStyle.textColorHex, subtitleStyle.offsetMs - 250L, true)
                            }) { Text("-0.25s") }
                            Text(
                                text = "${if (subtitleStyle.offsetMs >= 0) "+" else ""}${subtitleStyle.offsetMs / 1000f}s",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                            TextButton(onClick = {
                                onUpdateStyle(subtitleStyle.fontSizeSp, subtitleStyle.backgroundAlpha, subtitleStyle.textColorHex, subtitleStyle.offsetMs + 250L, true)
                            }) { Text("+0.25s") }
                        }
                    }
                }
            }
        }

        // Saved Subtitles Library
        item {
            Text("Saved Subtitles (${savedSubtitles.size})", style = MaterialTheme.typography.titleLarge)
        }

        if (savedSubtitles.isEmpty()) {
            item {
                Text(
                    text = "Downloaded or imported .SRT / .VTT subtitles will appear here for one-tap attachment to your videos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(savedSubtitles, key = { it.id }) { sub ->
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
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sub.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${sub.language} • ${sub.format} • ${sub.source}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(
                            onClick = { onAttachSubtitle(sub) },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Attach")
                        }
                        IconButton(onClick = { onDeleteSubtitle(sub) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete subtitle")
                        }
                    }
                }
            }
        }
    }

    if (showApiKeyDialog) {
        var keyInput by remember(openSubtitlesApiKey) { mutableStateOf(openSubtitlesApiKey) }
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            title = { Text("OpenSubtitles API Key") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional: Enter your free OpenSubtitles.com API key to unlock OpenSubtitles v1 search alongside Podnapisi and direct URL fetching.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = keyInput,
                        onValueChange = { keyInput = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveApiKey(keyInput)
                    showApiKeyDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) { Text("Cancel") }
            }
        )
    }
}
