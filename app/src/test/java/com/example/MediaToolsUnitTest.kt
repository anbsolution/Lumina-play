package com.example

import com.example.data.MediaStoreRepository
import com.example.data.mergeDeviceMedia
import com.example.model.EqPreset
import com.example.model.MediaLibraryItem
import com.example.model.MediaType
import com.example.model.UhdEnhanceConfig
import com.example.model.UhdPreset
import com.example.model.UhdTargetResolution
import com.example.playback.EqualizerEngine
import com.example.playback.UhdEnhanceGlEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaToolsUnitTest {

    @Test
    fun `uhd super resolution preset enables edge reconstruction and sharpness`() {
        val cfg = UhdEnhanceConfig.fromPreset(UhdPreset.AI_SUPER_RES)
        assertTrue(cfg.enabled)
        assertTrue(cfg.edgeReconstruction > 0.7f)
        assertTrue(cfg.sharpness > 0.7f)
        assertTrue(cfg.denoise > 0.3f)

        val effects = UhdEnhanceGlEffect.buildEffects(cfg)
        assertEquals(1, effects.size)
    }

    @Test
    fun `uhd off preset produces empty playback effects`() {
        val cfg = UhdEnhanceConfig.fromPreset(UhdPreset.OFF)
        assertFalse(cfg.enabled)
        assertTrue(UhdEnhanceGlEffect.buildEffects(cfg).isEmpty())
    }

    @Test
    fun `upscale effects include presentation scaling and AI enhancement`() {
        val cfg = UhdEnhanceConfig.fromPreset(UhdPreset.AI_SUPER_RES)
        val effects = UhdEnhanceGlEffect.buildUpscaleEffects(cfg, UhdTargetResolution.UHD_2160P.heightPx)
        assertEquals(2, effects.size)
    }

    @Test
    fun `equalizer preset generates clamped band levels`() {
        val bands = EqualizerEngine.presetBandsFor(EqPreset.BASS_BOOST, bandCount = 5, minMb = -1500, maxMb = 1500)
        assertEquals(5, bands.size)
        assertTrue(bands.first() > 500)
        assertTrue(bands.all { it in -1500..1500 })
    }

    @Test
    fun `device sync preserves playback metadata and user-added items while removing stale scans`() {
        val savedDeviceVideo = MediaLibraryItem(
            id = "${MediaStoreRepository.DEVICE_VIDEO_ID_PREFIX}1",
            title = "Renamed title",
            subtitleOrArtist = "Device video",
            uri = "content://media/video/1",
            mediaType = MediaType.VIDEO,
            lastPositionMs = 12_000L,
            attachedSubtitlePath = "/subtitle.srt",
            addedAtMs = 100L
        )
        val staleDeviceAudio = MediaLibraryItem(
            id = "${MediaStoreRepository.DEVICE_AUDIO_ID_PREFIX}2",
            title = "Removed",
            subtitleOrArtist = "Artist",
            uri = "content://media/audio/2",
            mediaType = MediaType.AUDIO
        )
        val staleDeviceVideo = MediaLibraryItem(
            id = "${MediaStoreRepository.DEVICE_VIDEO_ID_PREFIX}3",
            title = "Removed video",
            subtitleOrArtist = "Device video",
            uri = "content://media/video/3",
            mediaType = MediaType.VIDEO
        )
        val networkStream = MediaLibraryItem(
            id = "stream",
            title = "Stream",
            subtitleOrArtist = "Network Stream",
            uri = "https://example.com/stream.mp4",
            mediaType = MediaType.VIDEO
        )
        val scannedVideo = savedDeviceVideo.copy(
            title = "Original filename",
            lastPositionMs = 0L,
            attachedSubtitlePath = null,
            addedAtMs = 200L,
            folderName = "Movies",
            fileSizeBytes = 512_000L
        )

        val merged = mergeDeviceMedia(
            existing = listOf(savedDeviceVideo, staleDeviceAudio, staleDeviceVideo, networkStream),
            scanned = listOf(scannedVideo),
            scannedMediaTypes = setOf(MediaType.VIDEO)
        )

        assertEquals(3, merged.size)
        assertEquals(12_000L, merged.first { it.uri == scannedVideo.uri }.lastPositionMs)
        assertEquals("/subtitle.srt", merged.first { it.uri == scannedVideo.uri }.attachedSubtitlePath)
        assertEquals("Movies", merged.first { it.uri == scannedVideo.uri }.folderName)
        assertEquals(512_000L, merged.first { it.uri == scannedVideo.uri }.fileSizeBytes)
        assertTrue(merged.any { it.id == networkStream.id })
        assertTrue(merged.any { it.id == staleDeviceAudio.id })
        assertFalse(merged.any { it.id == staleDeviceVideo.id })
    }
}
