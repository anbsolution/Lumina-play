package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.EqualizerConfig
import com.example.model.MediaLibraryItem
import com.example.model.MediaPlaylist
import com.example.model.MediaType
import com.example.model.SubtitleFileItem
import com.example.model.SubtitleStyleConfig
import com.example.model.UhdEnhanceConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.luminaDataStore: DataStore<Preferences> by preferencesDataStore(name = "lumina_prefs")

class MediaPreferencesRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val MEDIA_LIBRARY = stringPreferencesKey("media_library_json")
        val SUBTITLES = stringPreferencesKey("subtitles_json")
        val UHD_CONFIG = stringPreferencesKey("uhd_config_json")
        val EQ_CONFIG = stringPreferencesKey("eq_config_json")
        val SUBTITLE_STYLE = stringPreferencesKey("subtitle_style_json")
        val BACKGROUND_PLAY = booleanPreferencesKey("background_play_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val OPENSUBTITLES_API_KEY = stringPreferencesKey("opensubtitles_api_key")
        val LAST_PLAYED_ID = stringPreferencesKey("last_played_media_id")
        val PLAYLISTS = stringPreferencesKey("playlists_json")
        val AUTO_PLAY = booleanPreferencesKey("auto_play_enabled")
        val LANGUAGE = stringPreferencesKey("app_language")
    }

    val mediaLibraryFlow: Flow<List<MediaLibraryItem>> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.MEDIA_LIBRARY]?.let { raw ->
            runCatching { json.decodeFromString<List<MediaLibraryItem>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    val savedSubtitlesFlow: Flow<List<SubtitleFileItem>> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.SUBTITLES]?.let { raw ->
            runCatching { json.decodeFromString<List<SubtitleFileItem>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    val uhdConfigFlow: Flow<UhdEnhanceConfig> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.UHD_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<UhdEnhanceConfig>(raw) }.getOrDefault(UhdEnhanceConfig())
        } ?: UhdEnhanceConfig()
    }

    val eqConfigFlow: Flow<EqualizerConfig> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.EQ_CONFIG]?.let { raw ->
            runCatching { json.decodeFromString<EqualizerConfig>(raw) }.getOrDefault(EqualizerConfig())
        } ?: EqualizerConfig()
    }

    val subtitleStyleFlow: Flow<SubtitleStyleConfig> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.SUBTITLE_STYLE]?.let { raw ->
            runCatching { json.decodeFromString<SubtitleStyleConfig>(raw) }.getOrDefault(SubtitleStyleConfig())
        } ?: SubtitleStyleConfig()
    }

    val backgroundPlayFlow: Flow<Boolean> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.BACKGROUND_PLAY] ?: true
    }

    val darkThemeFlow: Flow<Boolean> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.DARK_THEME] ?: true
    }

    val openSubtitlesApiKeyFlow: Flow<String> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.OPENSUBTITLES_API_KEY] ?: ""
    }

    val lastPlayedIdFlow: Flow<String?> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.LAST_PLAYED_ID]
    }

    val playlistsFlow: Flow<List<MediaPlaylist>> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.PLAYLISTS]?.let { raw ->
            runCatching { json.decodeFromString<List<MediaPlaylist>>(raw) }.getOrDefault(emptyList())
        } ?: emptyList()
    }

    val autoPlayFlow: Flow<Boolean> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.AUTO_PLAY] ?: false
    }

    val languageFlow: Flow<String> = context.luminaDataStore.data.map { prefs ->
        prefs[Keys.LANGUAGE] ?: "System default"
    }

    suspend fun saveMediaLibrary(items: List<MediaLibraryItem>) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(items)
        }
    }

    suspend fun syncDeviceMedia(items: List<MediaLibraryItem>, scannedMediaTypes: Set<MediaType>) {
        context.luminaDataStore.edit { prefs ->
            val existing = prefs[Keys.MEDIA_LIBRARY]?.let {
                runCatching { json.decodeFromString<List<MediaLibraryItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(
                mergeDeviceMedia(existing, items, scannedMediaTypes)
            )
        }
    }

    suspend fun upsertMediaItem(item: MediaLibraryItem) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_LIBRARY]?.let {
                runCatching { json.decodeFromString<List<MediaLibraryItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = listOf(item) + current.filterNot { it.id == item.id || it.uri == item.uri }
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(updated)
        }
    }

    suspend fun updateMediaPosition(mediaId: String, positionMs: Long, durationMs: Long) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_LIBRARY]?.let {
                runCatching { json.decodeFromString<List<MediaLibraryItem>>(it) }.getOrDefault(emptyList())
            } ?: return@edit
            val updated = current.map { item ->
                if (item.id == mediaId) {
                    item.copy(
                        lastPositionMs = positionMs,
                        durationMs = if (durationMs > 0L) durationMs else item.durationMs
                    )
                } else {
                    item
                }
            }
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(updated)
        }
    }

    suspend fun attachSubtitleToMedia(mediaId: String, filePath: String?, label: String?) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_LIBRARY]?.let {
                runCatching { json.decodeFromString<List<MediaLibraryItem>>(it) }.getOrDefault(emptyList())
            } ?: return@edit
            val updated = current.map { item ->
                if (item.id == mediaId) {
                    item.copy(attachedSubtitlePath = filePath, attachedSubtitleLabel = label)
                } else {
                    item
                }
            }
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(updated)
        }
    }

    suspend fun removeMediaItem(mediaId: String) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.MEDIA_LIBRARY]?.let {
                runCatching { json.decodeFromString<List<MediaLibraryItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[Keys.MEDIA_LIBRARY] = json.encodeToString(current.filterNot { it.id == mediaId })
        }
    }

    suspend fun addSavedSubtitle(subtitle: SubtitleFileItem) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.SUBTITLES]?.let {
                runCatching { json.decodeFromString<List<SubtitleFileItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            val updated = listOf(subtitle) + current.filterNot { it.id == subtitle.id }
            prefs[Keys.SUBTITLES] = json.encodeToString(updated)
        }
    }

    suspend fun removeSavedSubtitle(subtitleId: String) {
        context.luminaDataStore.edit { prefs ->
            val current = prefs[Keys.SUBTITLES]?.let {
                runCatching { json.decodeFromString<List<SubtitleFileItem>>(it) }.getOrDefault(emptyList())
            } ?: emptyList()
            prefs[Keys.SUBTITLES] = json.encodeToString(current.filterNot { it.id == subtitleId })
        }
    }

    suspend fun saveUhdConfig(config: UhdEnhanceConfig) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.UHD_CONFIG] = json.encodeToString(config)
        }
    }

    suspend fun saveEqConfig(config: EqualizerConfig) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.EQ_CONFIG] = json.encodeToString(config)
        }
    }

    suspend fun saveSubtitleStyle(style: SubtitleStyleConfig) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.SUBTITLE_STYLE] = json.encodeToString(style)
        }
    }

    suspend fun setBackgroundPlay(enabled: Boolean) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_PLAY] = enabled
        }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.DARK_THEME] = enabled
        }
    }

    suspend fun setOpenSubtitlesApiKey(apiKey: String) {
        context.luminaDataStore.edit { prefs ->
            prefs[Keys.OPENSUBTITLES_API_KEY] = apiKey.trim()
        }
    }

    suspend fun setLastPlayedId(mediaId: String?) {
        context.luminaDataStore.edit { prefs ->
            if (mediaId == null) prefs.remove(Keys.LAST_PLAYED_ID)
            else prefs[Keys.LAST_PLAYED_ID] = mediaId
        }

        suspend fun savePlaylists(playlists: List<MediaPlaylist>) {
            context.luminaDataStore.edit { prefs ->
                prefs[Keys.PLAYLISTS] = json.encodeToString(playlists)
            }
        }

        suspend fun setAutoPlay(enabled: Boolean) {
            context.luminaDataStore.edit { prefs -> prefs[Keys.AUTO_PLAY] = enabled }
        }

        suspend fun setLanguage(language: String) {
            context.luminaDataStore.edit { prefs -> prefs[Keys.LANGUAGE] = language }
        }
    }
}
