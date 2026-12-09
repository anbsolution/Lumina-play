package com.example

import com.example.model.EqPreset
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
}
