package com.example.playback

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.example.model.EqPreset
import com.example.model.EqualizerConfig
import com.example.model.EqualizerHardwareInfo
import kotlin.math.roundToInt

class EqualizerEngine {

    private var equalizer: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedSessionId: Int = 0

    var hardwareInfo: EqualizerHardwareInfo = EqualizerHardwareInfo()
        private set

    fun attachToAudioSession(audioSessionId: Int, config: EqualizerConfig) {
        if (audioSessionId == 0) return
        if (audioSessionId == attachedSessionId && equalizer != null) {
            applyConfig(config)
            return
        }

        release()
        attachedSessionId = audioSessionId

        val eq = runCatching {
            Equalizer(0, audioSessionId)
        }.getOrNull()
        equalizer = eq

        val bb = runCatching {
            BassBoost(0, audioSessionId)
        }.getOrNull()
        bassBoost = bb

        val virt = runCatching {
            Virtualizer(0, audioSessionId)
        }.getOrNull()
        virtualizer = virt

        val loud = runCatching {
            LoudnessEnhancer(audioSessionId)
        }.getOrNull()
        loudnessEnhancer = loud

        if (eq != null) {
            val count = eq.numberOfBands.toInt().coerceAtLeast(1)
            val range = eq.bandLevelRange
            val minMb = range.getOrElse(0) { -1500 }.toInt()
            val maxMb = range.getOrElse(1) { 1500 }.toInt()
            val freqs = (0 until count).map { band ->
                runCatching { eq.getCenterFreq(band.toShort()) / 1000 }.getOrDefault(1000)
            }
            hardwareInfo = EqualizerHardwareInfo(
                supported = true,
                bandCount = count,
                minLevelMb = minMb,
                maxLevelMb = maxMb,
                centerFreqsHz = freqs,
                bassBoostSupported = bb != null,
                virtualizerSupported = virt != null,
                loudnessSupported = loud != null
            )
        } else {
            hardwareInfo = EqualizerHardwareInfo(
                supported = false,
                bassBoostSupported = bb != null,
                virtualizerSupported = virt != null,
                loudnessSupported = loud != null
            )
        }

        applyConfig(config)
    }

    fun applyConfig(config: EqualizerConfig) {
        val enabled = config.enabled

        equalizer?.let { eq ->
            runCatching {
                eq.enabled = enabled
                if (enabled) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val bandCount = eq.numberOfBands.toInt()
                    val targetLevels = if (config.preset == EqPreset.CUSTOM) {
                        config.bandLevelsMb
                    } else {
                        presetBandsFor(config.preset, bandCount, minMb, maxMb)
                    }
                    for (band in 0 until bandCount) {
                        val level = targetLevels.getOrElse(band) { 0 }
                            .coerceIn(minMb, maxMb)
                            .toShort()
                        eq.setBandLevel(band.toShort(), level)
                    }
                }
            }
        }

        bassBoost?.let { bb ->
            runCatching {
                val strength = config.bassBoostStrength.coerceIn(0, 1000).toShort()
                bb.enabled = enabled && strength > 0
                if (bb.strengthSupported && enabled) {
                    bb.setStrength(strength)
                }
            }
        }

        virtualizer?.let { virt ->
            runCatching {
                val strength = config.virtualizerStrength.coerceIn(0, 1000).toShort()
                virt.enabled = enabled && strength > 0
                if (virt.strengthSupported && enabled) {
                    virt.setStrength(strength)
                }
            }
        }

        loudnessEnhancer?.let { loud ->
            runCatching {
                val gain = config.loudnessGainMb.coerceIn(0, 1500)
                loud.enabled = enabled && gain > 0
                if (enabled) {
                    loud.setTargetGain(gain)
                }
            }
        }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudnessEnhancer?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudnessEnhancer = null
        attachedSessionId = 0
    }

    companion object {
        fun presetBandsFor(
            preset: EqPreset,
            bandCount: Int,
            minMb: Int = -1500,
            maxMb: Int = 1500
        ): List<Int> {
            val normalized5 = when (preset) {
                EqPreset.FLAT -> listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
                EqPreset.BASS_BOOST -> listOf(0.75f, 0.45f, 0.05f, -0.05f, 0.10f)
                EqPreset.CINEMA -> listOf(0.55f, 0.20f, 0.35f, 0.25f, 0.45f)
                EqPreset.VOCAL_CLARITY -> listOf(-0.30f, -0.10f, 0.55f, 0.60f, 0.20f)
                EqPreset.ROCK -> listOf(0.50f, 0.25f, -0.15f, 0.30f, 0.55f)
                EqPreset.ELECTRONIC -> listOf(0.65f, 0.40f, -0.20f, 0.35f, 0.60f)
                EqPreset.CLASSICAL -> listOf(0.35f, 0.15f, -0.05f, 0.25f, 0.45f)
                EqPreset.CUSTOM -> listOf(0.0f, 0.0f, 0.0f, 0.0f, 0.0f)
            }
            return (0 until bandCount).map { idx ->
                val mappedIdx = if (bandCount <= 1) 0 else {
                    ((idx.toFloat() / (bandCount - 1)) * (normalized5.size - 1)).roundToInt()
                }.coerceIn(0, normalized5.lastIndex)
                val factor = normalized5[mappedIdx]
                if (factor >= 0f) (factor * maxMb).roundToInt()
                else (-factor * minMb).roundToInt()
            }
        }
    }
}
