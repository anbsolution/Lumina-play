package com.example.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.example.model.MediaLibraryItem
import com.example.model.MediaType

data class MediaStoreScanResult(
    val items: List<MediaLibraryItem>,
    val scannedMediaTypes: Set<MediaType>
)

class MediaStoreRepository(private val context: Context) {

    fun scanDeviceMedia(): MediaStoreScanResult {
        val items = mutableListOf<MediaLibraryItem>()
        val scannedMediaTypes = mutableSetOf<MediaType>()
        if (hasVideoPermission(context)) {
            scannedMediaTypes += MediaType.VIDEO
            items += queryMedia(
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                mediaType = MediaType.VIDEO,
                idPrefix = DEVICE_VIDEO_ID_PREFIX
            )
        }

        if (hasAudioPermission(context)) {
            scannedMediaTypes += MediaType.AUDIO
            items += queryMedia(
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                mediaType = MediaType.AUDIO,
                idPrefix = DEVICE_AUDIO_ID_PREFIX
            )
        }

        if (items.isEmpty() && !hasAnyMediaPermission(context)) {
            throw SecurityException("Media access was not granted.")
        }

        return MediaStoreScanResult(
            items = items.sortedByDescending(MediaLibraryItem::addedAtMs),
            scannedMediaTypes = scannedMediaTypes
        )
    }

    private fun queryMedia(
        collection: Uri,
        mediaType: MediaType,
        idPrefix: String
    ): List<MediaLibraryItem> {
        val folderColumn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.MediaColumns.RELATIVE_PATH
        } else {
            MediaStore.MediaColumns.DATA
        }
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            folderColumn,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_ADDED,
            if (mediaType == MediaType.VIDEO) {
                MediaStore.Video.Media.DURATION
            } else {
                MediaStore.Audio.Media.DURATION
            },
            if (mediaType == MediaType.AUDIO) MediaStore.Audio.Media.ARTIST else MediaStore.MediaColumns.MIME_TYPE
        )

        val cursor = context.contentResolver.query(
            collection,
            projection,
            null,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        ) ?: throw IllegalStateException("Unable to read media storage.")

        return cursor.use {
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val pathColumn = cursor.getColumnIndexOrThrow(folderColumn)
            val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION)
            val detailColumn = cursor.getColumnIndexOrThrow(
                if (mediaType == MediaType.AUDIO) MediaStore.Audio.Media.ARTIST else MediaStore.MediaColumns.MIME_TYPE
            )
            buildList {
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val displayName = cursor.getString(nameColumn).orEmpty()
                    val title = displayName.substringBeforeLast('.', displayName).ifBlank { displayName }
                    add(
                        MediaLibraryItem(
                            id = "$idPrefix$id",
                            title = title,
                            subtitleOrArtist = cursor.getString(detailColumn).orEmpty().ifBlank {
                                if (mediaType == MediaType.VIDEO) "Device video" else "Unknown artist"
                            },
                            uri = ContentUris.withAppendedId(collection, id).toString(),
                            mediaType = mediaType,
                            durationMs = cursor.getLong(durationColumn),
                            addedAtMs = cursor.getLong(dateAddedColumn) * 1_000L,
                            folderName = resolveFolderName(cursor.getString(pathColumn)),
                            fileSizeBytes = cursor.getLong(sizeColumn)
                        )
                    )
                }

            }
        }
    }

    private fun resolveFolderName(path: String?): String {
        val normalized = path?.takeIf(String::isNotBlank) ?: return "Internal storage"
        val directory = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            normalized.trimEnd('/')
        } else {
            normalized.substringBeforeLast('/')
        }
        return directory.substringAfterLast('/').ifBlank { "Internal storage" }
    }

    companion object {
        const val DEVICE_VIDEO_ID_PREFIX = "device_video:"
        const val DEVICE_AUDIO_ID_PREFIX = "device_audio:"

        fun requestedReadPermissions(): Array<String> = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO
            )
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        fun hasAnyMediaPermission(context: Context): Boolean =
            hasVideoPermission(context) || hasAudioPermission(context)

        private fun hasVideoPermission(context: Context): Boolean = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE ->
                hasPermission(context, Manifest.permission.READ_MEDIA_VIDEO) ||
                    hasPermission(context, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                hasPermission(context, Manifest.permission.READ_MEDIA_VIDEO)
            else -> hasPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        private fun hasAudioPermission(context: Context): Boolean = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
                hasPermission(context, Manifest.permission.READ_MEDIA_AUDIO)
            else -> hasPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
        }

        private fun hasPermission(context: Context, permission: String): Boolean =
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
    }
}

internal fun mergeDeviceMedia(
    existing: List<MediaLibraryItem>,
    scanned: List<MediaLibraryItem>,
    scannedMediaTypes: Set<MediaType>
): List<MediaLibraryItem> {
    val existingById = existing.associateBy(MediaLibraryItem::id)
    val existingByUri = existing.associateBy(MediaLibraryItem::uri)
    val scannedUris = scanned.mapTo(mutableSetOf(), MediaLibraryItem::uri)

    val refreshedDeviceItems = scanned.map { item ->
        val saved = existingById[item.id] ?: existingByUri[item.uri]
        if (saved == null) {
            item
        } else {
            item.copy(
                lastPositionMs = saved.lastPositionMs,
                attachedSubtitlePath = saved.attachedSubtitlePath,
                attachedSubtitleLabel = saved.attachedSubtitleLabel,
                addedAtMs = saved.addedAtMs
            )
        }
    }

    val otherItems = existing.filter { item ->
        val isDeviceMedia = item.id.startsWith(MediaStoreRepository.DEVICE_VIDEO_ID_PREFIX) ||
            item.id.startsWith(MediaStoreRepository.DEVICE_AUDIO_ID_PREFIX)
        !isDeviceMedia || item.mediaType !in scannedMediaTypes || item.uri in scannedUris
    }

    return (refreshedDeviceItems + otherItems)
        .distinctBy(MediaLibraryItem::uri)
        .sortedByDescending(MediaLibraryItem::addedAtMs)
}
