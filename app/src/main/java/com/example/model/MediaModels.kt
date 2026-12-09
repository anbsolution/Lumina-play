package com.example.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    VIDEO,
    AUDIO
}

@Serializable
data class MediaLibraryItem(
    val id: String,
    val title: String,
    val subtitleOrArtist: String,
    val uri: String,
    val mediaType: MediaType,
    val durationMs: Long = 0L,
    val lastPositionMs: Long = 0L,
    val attachedSubtitlePath: String? = null,
    val attachedSubtitleLabel: String? = null,
    val isSampleStream: Boolean = false,
    val addedAtMs: Long = System.currentTimeMillis(),
    val folderName: String = "Imported",
    val fileSizeBytes: Long = 0L
)

@Serializable
data class MediaPlaylist(
    val id: String,
    val name: String,
    val mediaIds: List<String> = emptyList(),
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
enum class UhdPreset(val displayName: String) {
    OFF("Standard"),
    AI_SUPER_RES("AI Super-Res 4K"),
    CINEMA_HDR("Cinema HDR"),
    CRYSTAL_UHD("Crystal UHD"),
    VIVID_SHARP("Vivid AI-Sharp"),
    CUSTOM("Custom")
}

@Serializable
data class UhdEnhanceConfig(
    val enabled: Boolean = false,
    val preset: UhdPreset = UhdPreset.OFF,
    val sharpness: Float = 0.0f,            // 0.0f .. 1.0f (CAS micro-detail)
    val edgeReconstruction: Float = 0.0f,   // 0.0f .. 1.0f (Edge-directed AI scaling)
    val denoise: Float = 0.0f,              // 0.0f .. 1.0f (Bilateral de-block/denoise)
    val contrast: Float = 0.0f,             // -0.5f .. 0.6f
    val saturation: Float = 0.0f,           // -0.5f .. 0.6f
    val brightness: Float = 0.0f            // -0.25f .. 0.25f
) {
    companion object {
        fun fromPreset(preset: UhdPreset): UhdEnhanceConfig = when (preset) {
            UhdPreset.OFF -> UhdEnhanceConfig(
                enabled = false,
                preset = UhdPreset.OFF
            )
            UhdPreset.AI_SUPER_RES -> UhdEnhanceConfig(
                enabled = true,
                preset = UhdPreset.AI_SUPER_RES,
                sharpness = 0.82f,
                edgeReconstruction = 0.88f,
                denoise = 0.45f,
                contrast = 0.24f,
                saturation = 0.20f,
                brightness = 0.03f
            )
            UhdPreset.CINEMA_HDR -> UhdEnhanceConfig(
                enabled = true,
                preset = UhdPreset.CINEMA_HDR,
                sharpness = 0.40f,
                edgeReconstruction = 0.55f,
                denoise = 0.25f,
                contrast = 0.26f,
                saturation = 0.16f,
                brightness = 0.02f
            )
            UhdPreset.CRYSTAL_UHD -> UhdEnhanceConfig(
                enabled = true,
                preset = UhdPreset.CRYSTAL_UHD,
                sharpness = 0.72f,
                edgeReconstruction = 0.75f,
                denoise = 0.35f,
                contrast = 0.18f,
                saturation = 0.12f,
                brightness = 0.04f
            )
            UhdPreset.VIVID_SHARP -> UhdEnhanceConfig(
                enabled = true,
                preset = UhdPreset.VIVID_SHARP,
                sharpness = 0.90f,
                edgeReconstruction = 0.80f,
                denoise = 0.20f,
                contrast = 0.30f,
                saturation = 0.34f,
                brightness = 0.05f
            )
            UhdPreset.CUSTOM -> UhdEnhanceConfig(
                enabled = true,
                preset = UhdPreset.CUSTOM,
                sharpness = 0.60f,
                edgeReconstruction = 0.65f,
                denoise = 0.30f,
                contrast = 0.15f,
                saturation = 0.15f,
                brightness = 0.0f
            )
        }
    }
}

@Serializable
enum class UhdTargetResolution(val label: String, val heightPx: Int) {
    FHD_1080P("1080p Full HD", 1080),
    QHD_1440P("1440p 2K QHD", 1440),
    UHD_2160P("2160p 4K UHD", 2160)
}

@Serializable
enum class AudioExportBitrate(val label: String, val bitrateBps: Int) {
    AAC_128("128 kbps AAC", 128_000),
    AAC_192("192 kbps AAC", 192_000),
    AAC_320("320 kbps Studio", 320_000)
}

enum class StudioJobType(val title: String) {
    AI_UHD_UPSCALE("AI UHD Upscaling"),
    MEDIA_CUTTER("Trimming Media"),
    VIDEO_TO_AUDIO("Extracting Audio")
}

data class MediaProcessingJobState(
    val isRunning: Boolean = false,
    val jobType: StudioJobType? = null,
    val progressPercent: Int = 0,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val lastOutputItem: MediaLibraryItem? = null
)

@Serializable
enum class EqPreset(val displayName: String) {
    FLAT("Flat"),
    BASS_BOOST("Bass Boost"),
    CINEMA("Cinema"),
    VOCAL_CLARITY("Vocal Clarity"),
    ROCK("Rock"),
    ELECTRONIC("Electronic"),
    CLASSICAL("Classical"),
    CUSTOM("Custom")
}

@Serializable
data class EqualizerConfig(
    val enabled: Boolean = true,
    val preset: EqPreset = EqPreset.FLAT,
    val bandLevelsMb: List<Int> = listOf(0, 0, 0, 0, 0),
    val bassBoostStrength: Int = 0,
    val virtualizerStrength: Int = 0,
    val loudnessGainMb: Int = 0
)

@Serializable
data class EqualizerHardwareInfo(
    val supported: Boolean = false,
    val bandCount: Int = 5,
    val minLevelMb: Int = -1500,
    val maxLevelMb: Int = 1500,
    val centerFreqsHz: List<Int> = listOf(60, 230, 910, 3600, 14000),
    val bassBoostSupported: Boolean = false,
    val virtualizerSupported: Boolean = false,
    val loudnessSupported: Boolean = false
)

@Serializable
data class SubtitleFileItem(
    val id: String,
    val title: String,
    val language: String,
    val filePath: String,
    val format: String,
    val source: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Serializable
data class SubtitleSearchResult(
    val id: String,
    val title: String,
    val language: String,
    val releaseInfo: String,
    val downloadUrl: String,
    val source: String,
    val format: String = "SRT",
    val fileIdForOpenSubtitles: Long? = null
)

@Serializable
data class SubtitleStyleConfig(
    val fontSizeSp: Float = 18f,
    val backgroundAlpha: Float = 0.62f,
    val textColorHex: Long = 0xFFFFFFFF,
    val offsetMs: Long = 0L
)

data class MediaTrackOption(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)
