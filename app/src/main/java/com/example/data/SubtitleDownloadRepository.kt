package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Xml
import com.example.model.SubtitleFileItem
import com.example.model.SubtitleSearchResult
import java.io.ByteArrayInputStream
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser

class SubtitleDownloadRepository(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val subtitleDir: File
        get() = File(context.filesDir, "subtitles").apply {
            if (!exists()) mkdirs()
        }

    suspend fun searchSubtitles(
        query: String,
        languageCode: String,
        openSubtitlesApiKey: String
    ): Result<List<SubtitleSearchResult>> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Enter a movie, show, or video title to search."))
        }

        val aggregated = mutableListOf<SubtitleSearchResult>()
        var lastError: Throwable? = null

        // 1. If user configured an OpenSubtitles API key, query OpenSubtitles REST API v1 first
        if (openSubtitlesApiKey.isNotBlank()) {
            runCatching {
                searchOpenSubtitlesV1(cleanQuery, languageCode, openSubtitlesApiKey)
            }.onSuccess { list ->
                aggregated.addAll(list)
            }.onFailure { err ->
                lastError = err
            }
        }

        // 2. Also query Podnapisi public XML search endpoint (no API key required)
        runCatching {
            searchPodnapisiXml(cleanQuery, languageCode)
        }.onSuccess { list ->
            aggregated.addAll(list)
        }.onFailure { err ->
            if (lastError == null) lastError = err
        }

        if (aggregated.isNotEmpty()) {
            Result.success(aggregated.distinctBy { "${it.source}:${it.id}" })
        } else {
            val message = lastError?.message
                ?: "No subtitles matched \"$cleanQuery\". You can also download directly via an .srt/.vtt URL or import a local subtitle file."
            Result.failure(Exception(message))
        }
    }

    private fun searchOpenSubtitlesV1(
        query: String,
        languageCode: String,
        apiKey: String
    ): List<SubtitleSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val langParam = if (languageCode.isNotBlank() && languageCode != "all") "&languages=$languageCode" else ""
        val url = "https://api.opensubtitles.com/api/v1/subtitles?query=$encoded$langParam"

        val request = Request.Builder()
            .url(url)
            .header("Api-Key", apiKey.trim())
            .header("User-Agent", "LuminaPlay v1.0")
            .header("Accept", "application/json")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("OpenSubtitles HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            val root = JSONObject(body)
            val data = root.optJSONArray("data") ?: return emptyList()
            val results = mutableListOf<SubtitleSearchResult>()
            for (i in 0 until data.length()) {
                val item = data.optJSONObject(i) ?: continue
                val attrs = item.optJSONObject("attributes") ?: continue
                val files = attrs.optJSONArray("files") ?: continue
                val firstFile = files.optJSONObject(0) ?: continue
                val fileId = firstFile.optLong("file_id", -1L)
                if (fileId <= 0L) continue

                val featureDetails = attrs.optJSONObject("feature_details")
                val title = featureDetails?.optString("movie_name")?.takeIf { it.isNotBlank() }
                    ?: attrs.optString("release").takeIf { it.isNotBlank() }
                    ?: query
                val release = attrs.optString("release").ifBlank { "OpenSubtitles Release" }
                val lang = attrs.optString("language").ifBlank { languageCode }

                results.add(
                    SubtitleSearchResult(
                        id = item.optString("id", fileId.toString()),
                        title = title,
                        language = lang.uppercase(Locale.US),
                        releaseInfo = release,
                        downloadUrl = "https://api.opensubtitles.com/api/v1/download",
                        source = "OpenSubtitles",
                        format = "SRT",
                        fileIdForOpenSubtitles = fileId
                    )
                )
            }
            return results
        }
    }

    private fun searchPodnapisiXml(query: String, languageCode: String): List<SubtitleSearchResult> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val langParam = if (languageCode.isNotBlank() && languageCode != "all") "&sL=$languageCode" else ""
        val url = "https://www.podnapisi.net/subtitles/search/old?sXML=1&sK=$encoded$langParam"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Android; LuminaPlay/1.0)")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("Subtitle search returned HTTP ${response.code}")
            }
            val xmlString = response.body?.string().orEmpty()
            if (!xmlString.contains("<subtitle")) {
                return emptyList()
            }
            return parsePodnapisiXml(xmlString)
        }
    }

    private fun parsePodnapisiXml(xmlContent: String): List<SubtitleSearchResult> {
        val results = mutableListOf<SubtitleSearchResult>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlContent.toByteArray(StandardCharsets.UTF_8)), "UTF-8")

        var eventType = parser.eventType
        var currentTag: String? = null
        var id = ""
        var title = ""
        var language = ""
        var release = ""
        var url = ""
        var pid = ""
        var insideSubtitle = false

        while (eventType != XmlPullParser.END_DOCUMENT) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name
                    if (currentTag == "subtitle") {
                        insideSubtitle = true
                        id = ""
                        title = ""
                        language = ""
                        release = ""
                        url = ""
                        pid = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideSubtitle && currentTag != null) {
                        val text = parser.text?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            when (currentTag) {
                                "id" -> id = text
                                "pid" -> pid = text
                                "title" -> title = text
                                "languageName" -> if (language.isEmpty()) language = text
                                "language" -> if (language.isEmpty()) language = text
                                "release" -> release = text
                                "url" -> url = text
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "subtitle" && insideSubtitle) {
                        insideSubtitle = false
                        val resolvedUrl = when {
                            url.isNotBlank() && url.endsWith("/download") -> url
                            url.isNotBlank() -> "$url/download"
                            pid.isNotBlank() -> "https://www.podnapisi.net/subtitles/$pid/download"
                            else -> ""
                        }
                        if (resolvedUrl.isNotBlank() && title.isNotBlank()) {
                            results.add(
                                SubtitleSearchResult(
                                    id = id.ifBlank { pid.ifBlank { UUID.randomUUID().toString() } },
                                    title = title,
                                    language = language.ifBlank { "EN" },
                                    releaseInfo = release.ifBlank { "Standard Release" },
                                    downloadUrl = resolvedUrl,
                                    source = "Podnapisi",
                                    format = "SRT"
                                )
                            )
                        }
                    }
                    currentTag = null
                }
            }
            eventType = parser.next()
        }
        return results
    }

    suspend fun downloadSearchResult(
        result: SubtitleSearchResult,
        openSubtitlesApiKey: String
    ): Result<SubtitleFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val actualUrl = if (result.fileIdForOpenSubtitles != null && openSubtitlesApiKey.isNotBlank()) {
                fetchOpenSubtitlesDownloadLink(result.fileIdForOpenSubtitles, openSubtitlesApiKey)
            } else {
                result.downloadUrl
            }

            downloadFromUrl(
                url = actualUrl,
                title = result.title,
                language = result.language,
                source = result.source
            ).getOrThrow()
        }
    }

    private fun fetchOpenSubtitlesDownloadLink(fileId: Long, apiKey: String): String {
        val jsonBody = JSONObject().put("file_id", fileId).toString()
        val request = Request.Builder()
            .url("https://api.opensubtitles.com/api/v1/download")
            .header("Api-Key", apiKey.trim())
            .header("User-Agent", "LuminaPlay v1.0")
            .header("Content-Type", "application/json")
            .post(jsonBody.toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("OpenSubtitles download HTTP ${response.code}")
            }
            val root = JSONObject(response.body?.string().orEmpty())
            return root.optString("link").takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("Missing download link in OpenSubtitles response")
        }
    }

    suspend fun downloadFromUrl(
        url: String,
        title: String = "",
        language: String = "EN",
        source: String = "Direct URL"
    ): Result<SubtitleFileItem> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanUrl = url.trim()
            require(cleanUrl.startsWith("http://") || cleanUrl.startsWith("https://")) {
                "Subtitle URL must start with http:// or https://"
            }

            val request = Request.Builder()
                .url(cleanUrl)
                .header("User-Agent", "Mozilla/5.0 (Android; LuminaPlay/1.0)")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("Download failed (HTTP ${response.code})")
                }
                val bytes = response.body?.bytes()
                    ?: throw IllegalStateException("Empty subtitle response")

                val contentType = response.header("Content-Type").orEmpty().lowercase(Locale.US)
                val isZip = contentType.contains("zip") ||
                    cleanUrl.lowercase(Locale.US).endsWith(".zip") ||
                    (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())

                val (extractedBytes, ext) = if (isZip) {
                    extractSubtitleFromZip(bytes)
                } else {
                    val guessedExt = when {
                        cleanUrl.lowercase(Locale.US).contains(".vtt") -> "vtt"
                        cleanUrl.lowercase(Locale.US).contains(".ass") -> "ass"
                        else -> {
                            val textPreview = String(bytes.take(64).toByteArray(), StandardCharsets.UTF_8)
                            if (textPreview.trimStart().startsWith("WEBVTT")) "vtt" else "srt"
                        }
                    }
                    bytes to guessedExt
                }

                val textCheck = String(extractedBytes.take(512).toByteArray(), StandardCharsets.UTF_8)
                if (textCheck.contains("<html", ignoreCase = true) && !textCheck.contains("-->")) {
                    throw IllegalStateException("Downloaded link returned a web page instead of a subtitle file.")
                }

                val safeName = (title.ifBlank { cleanUrl.substringAfterLast('/').substringBefore('?') })
                    .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    .take(48)
                    .ifBlank { "subtitle_${System.currentTimeMillis()}" }

                val outFile = File(subtitleDir, "${safeName}_${UUID.randomUUID().toString().take(6)}.$ext")
                outFile.writeBytes(extractedBytes)

                SubtitleFileItem(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { safeName },
                    language = language,
                    filePath = outFile.absolutePath,
                    format = ext.uppercase(Locale.US),
                    source = source
                )
            }
        }
    }

    private fun extractSubtitleFromZip(zipBytes: ByteArray): Pair<ByteArray, String> {
        ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase(Locale.US)
                if (!entry.isDirectory && (name.endsWith(".srt") || name.endsWith(".vtt") || name.endsWith(".ass"))) {
                    val ext = name.substringAfterLast('.', "srt")
                    return zis.readBytes() to ext
                }
                entry = zis.nextEntry
            }
        }
        throw IllegalStateException("No .srt or .vtt file found inside downloaded zip archive.")
    }

    suspend fun importLocalSubtitle(uri: Uri, displayName: String?): Result<SubtitleFileItem> =
        withContext(Dispatchers.IO) {
            runCatching {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Unable to read selected subtitle file.")
                val bytes = inputStream.use { it.readBytes() }
                val rawName = displayName?.takeIf { it.isNotBlank() } ?: "local_subtitle.srt"
                val ext = rawName.substringAfterLast('.', "srt").lowercase(Locale.US)
                    .let { if (it in listOf("srt", "vtt", "ass", "ssa")) it else "srt" }
                val cleanBase = rawName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val outFile = File(subtitleDir, "${cleanBase}_${UUID.randomUUID().toString().take(6)}.$ext")
                outFile.writeBytes(bytes)

                SubtitleFileItem(
                    id = UUID.randomUUID().toString(),
                    title = rawName.substringBeforeLast('.'),
                    language = "Local",
                    filePath = outFile.absolutePath,
                    format = ext.uppercase(Locale.US),
                    source = "Device"
                )
            }
        }

    fun getShiftedSubtitleFile(originalPath: String, offsetMs: Long): File {
        val original = File(originalPath)
        if (offsetMs == 0L || !original.exists()) return original

        val ext = original.extension.lowercase(Locale.US)
        if (ext != "srt" && ext != "vtt") return original

        val shiftedFile = File(subtitleDir, "shifted_${original.nameWithoutExtension}_${offsetMs}.$ext")
        val content = original.readText(StandardCharsets.UTF_8)
        val regex = if (ext == "vtt") {
            Regex("""(\d{2}:)?(\d{2}):(\d{2})\.(\d{3})\s*-->\s*(\d{2}:)?(\d{2}):(\d{2})\.(\d{3})""")
        } else {
            Regex("""(\d{2}):(\d{2}):(\d{2})[,.](\d{3})\s*-->\s*(\d{2}):(\d{2}):(\d{2})[,.](\d{3})""")
        }

        val shiftedContent = regex.replace(content) { match ->
            if (ext == "srt") {
                val startMs = toMillis(match.groupValues[1], match.groupValues[2], match.groupValues[3], match.groupValues[4])
                val endMs = toMillis(match.groupValues[5], match.groupValues[6], match.groupValues[7], match.groupValues[8])
                "${formatSrtTime(maxOf(0L, startMs + offsetMs))} --> ${formatSrtTime(maxOf(0L, endMs + offsetMs))}"
            } else {
                val h1 = match.groupValues[1].removeSuffix(":").ifBlank { "00" }
                val startMs = toMillis(h1, match.groupValues[2], match.groupValues[3], match.groupValues[4])
                val h2 = match.groupValues[5].removeSuffix(":").ifBlank { "00" }
                val endMs = toMillis(h2, match.groupValues[6], match.groupValues[7], match.groupValues[8])
                "${formatVttTime(maxOf(0L, startMs + offsetMs))} --> ${formatVttTime(maxOf(0L, endMs + offsetMs))}"
            }
        }
        shiftedFile.writeText(shiftedContent, StandardCharsets.UTF_8)
        return shiftedFile
    }

    private fun toMillis(h: String, m: String, s: String, ms: String): Long {
        return (h.toLongOrNull() ?: 0L) * 3_600_000L +
            (m.toLongOrNull() ?: 0L) * 60_000L +
            (s.toLongOrNull() ?: 0L) * 1_000L +
            (ms.toLongOrNull() ?: 0L)
    }

    private fun formatSrtTime(totalMs: Long): String {
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, mins, secs, ms)
    }

    private fun formatVttTime(totalMs: Long): String {
        val hours = totalMs / 3_600_000L
        val mins = (totalMs % 3_600_000L) / 60_000L
        val secs = (totalMs % 60_000L) / 1_000L
        val ms = totalMs % 1_000L
        return String.format(Locale.US, "%02d:%02d:%02d.%03d", hours, mins, secs, ms)
    }
}
