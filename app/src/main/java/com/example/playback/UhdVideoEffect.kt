package com.example.playback

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.effect.Presentation
import com.example.model.UhdEnhanceConfig
import kotlin.math.abs

@OptIn(UnstableApi::class)
class UhdEnhanceGlEffect(
    private val config: UhdEnhanceConfig
) : GlEffect {

    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return UhdEnhanceShaderProgram(useHdr = useHdr, config = config)
    }

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return !config.enabled || (
            config.sharpness <= 0.01f &&
                config.edgeReconstruction <= 0.01f &&
                config.denoise <= 0.01f &&
                abs(config.contrast) <= 0.01f &&
                abs(config.saturation) <= 0.01f &&
                abs(config.brightness) <= 0.01f
            )
    }

    companion object {
        fun buildEffects(config: UhdEnhanceConfig): List<Effect> {
            if (!config.enabled) return emptyList()
            val effect = UhdEnhanceGlEffect(config)
            return if (effect.isNoOp(1920, 1080)) emptyList() else listOf(effect)
        }

        fun buildUpscaleEffects(config: UhdEnhanceConfig, targetHeightPx: Int): List<Effect> {
            val result = mutableListOf<Effect>()
            // 1. Upscale frame dimensions first or enhance in GPU pipeline
            result.add(Presentation.createForHeight(targetHeightPx))
            val enhance = UhdEnhanceGlEffect(config.copy(enabled = true))
            if (!enhance.isNoOp(1920, 1080)) {
                result.add(enhance)
            }
            return result
        }
    }
}

@OptIn(UnstableApi::class)
private class UhdEnhanceShaderProgram(
    useHdr: Boolean,
    private val config: UhdEnhanceConfig
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity= */ 1) {

    private var glProgram: GlProgram? = null
    private var texelWidth = 1f / 1920f
    private var texelHeight = 1f / 1080f

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        texelWidth = if (inputWidth > 0) 1f / inputWidth else 1f / 1920f
        texelHeight = if (inputHeight > 0) 1f / inputHeight else 1f / 1080f

        if (glProgram == null) {
            glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER).apply {
                setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
            }
        }
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        program.use()
        program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
        program.setFloatsUniform("uTexelSize", floatArrayOf(texelWidth, texelHeight))
        program.setFloatUniform("uSharpness", config.sharpness.coerceIn(0f, 1.2f))
        program.setFloatUniform("uEdgeBoost", config.edgeReconstruction.coerceIn(0f, 1.2f))
        program.setFloatUniform("uDenoise", config.denoise.coerceIn(0f, 1.0f))
        program.setFloatUniform("uContrast", (1f + config.contrast).coerceIn(0.4f, 1.8f))
        program.setFloatUniform("uSaturation", (1f + config.saturation).coerceIn(0.4f, 1.8f))
        program.setFloatUniform("uBrightness", config.brightness.coerceIn(-0.35f, 0.35f))
        program.bindAttributesAndUniforms()

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GlUtil.checkGlError()
    }

    override fun release() {
        super.release()
        glProgram?.delete()
        glProgram = null
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = vec2(
                    aFramePosition.x * 0.5 + 0.5,
                    aFramePosition.y * 0.5 + 0.5
                );
            }
        """

        // Multi-Stage GPU AI-Inspired Super-Resolution & UHD Enhancement Shader:
        // 1. Bilateral Deblocking/Denoise for SD low-bitrate compression artifacts
        // 2. Edge-Directed Gradient Reconstruction (horizontal, vertical, diagonal Sobel weights)
        // 3. Contrast-Adaptive Super-Resolution Sharpening (CAS) with local min/max envelope
        // 4. ACES-inspired HDR tonal S-curve & skin-safe perceptual vibrance
        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            uniform float uSharpness;
            uniform float uEdgeBoost;
            uniform float uDenoise;
            uniform float uContrast;
            uniform float uSaturation;
            uniform float uBrightness;
            varying vec2 vTexSamplingCoord;

            float luminance(vec3 c) {
                return dot(c, vec3(0.2126, 0.7152, 0.0722));
            }

            void main() {
                vec2 uv = vTexSamplingCoord;
                vec2 dx = vec2(uTexelSize.x, 0.0);
                vec2 dy = vec2(0.0, uTexelSize.y);

                vec4 centerTex = texture2D(uTexSampler, uv);
                vec3 c = centerTex.rgb;

                // 3x3 neighborhood sampling
                vec3 n  = texture2D(uTexSampler, uv + dy).rgb;
                vec3 s  = texture2D(uTexSampler, uv - dy).rgb;
                vec3 e  = texture2D(uTexSampler, uv + dx).rgb;
                vec3 w  = texture2D(uTexSampler, uv - dx).rgb;
                vec3 ne = texture2D(uTexSampler, uv + dx + dy).rgb;
                vec3 nw = texture2D(uTexSampler, uv - dx + dy).rgb;
                vec3 se = texture2D(uTexSampler, uv + dx - dy).rgb;
                vec3 sw = texture2D(uTexSampler, uv - dx - dy).rgb;

                float lc  = luminance(c);
                float ln  = luminance(n);
                float ls  = luminance(s);
                float le  = luminance(e);
                float lw  = luminance(w);
                float lne = luminance(ne);
                float lnw = luminance(nw);
                float lse = luminance(se);
                float lsw = luminance(sw);

                // Stage 1: Bilateral edge-preserving denoise / deblocking
                if (uDenoise > 0.01) {
                    float wn  = exp(-abs(ln - lc) * 18.0);
                    float ws  = exp(-abs(ls - lc) * 18.0);
                    float we  = exp(-abs(le - lc) * 18.0);
                    float ww  = exp(-abs(lw - lc) * 18.0);
                    float wSum = 1.0 + wn + ws + we + ww;
                    vec3 smoothRgb = (c + n * wn + s * ws + e * we + w * ww) / wSum;
                    c = mix(c, smoothRgb, uDenoise * 0.65);
                }

                // Stage 2: Edge-Directed Gradient Interpolation / Contour Reconstruction
                if (uEdgeBoost > 0.01) {
                    float gradH = abs(lw - le);
                    float gradV = abs(ln - ls);
                    float gradD1 = abs(lnw - lse);
                    float gradD2 = abs(lne - lsw);

                    // Interpolate along lowest-gradient (true edge) axis to eliminate jaggedness
                    vec3 edgeAligned = c;
                    if (gradH < gradV && gradH < gradD1 && gradH < gradD2) {
                        edgeAligned = (w + c * 2.0 + e) * 0.25;
                    } else if (gradV < gradH && gradV < gradD1 && gradV < gradD2) {
                        edgeAligned = (n + c * 2.0 + s) * 0.25;
                    } else if (gradD1 < gradD2) {
                        edgeAligned = (nw + c * 2.0 + se) * 0.25;
                    } else {
                        edgeAligned = (ne + c * 2.0 + sw) * 0.25;
                    }
                    // High-frequency contour boost perpendicular to edge
                    vec3 crossBlur = (n + s + e + w + ne + nw + se + sw) * 0.125;
                    vec3 reconstructed = clamp(edgeAligned + (edgeAligned - crossBlur) * (uEdgeBoost * 0.85), 0.0, 1.0);
                    c = mix(c, reconstructed, clamp(uEdgeBoost, 0.0, 1.0));
                }

                // Stage 3: Contrast-Adaptive Super-Resolution Sharpening (CAS)
                if (uSharpness > 0.01) {
                    vec3 minRgb = min(c, min(min(n, s), min(e, w)));
                    vec3 maxRgb = max(c, max(max(n, s), max(e, w)));
                    vec3 amp = clamp(min(minRgb, 1.0 - maxRgb) / max(maxRgb, vec3(0.001)), 0.0, 1.0);
                    vec3 casWeight = -sqrt(amp) * (0.12 + 0.16 * uSharpness);
                    vec3 casOut = (c + (n + s + e + w) * casWeight) / (1.0 + 4.0 * casWeight);
                    c = clamp(mix(c, casOut, clamp(uSharpness, 0.0, 1.0)), 0.0, 1.0);
                }

                // Stage 4: HDR S-curve Contrast, Shadow Lift & Brightness
                c = clamp((c - 0.5) * uContrast + 0.5 + uBrightness, 0.0, 1.0);
                // Subtle S-curve micro-contrast for cinema depth
                vec3 sCurve = c * c * (3.0 - 2.0 * c);
                c = mix(c, sCurve, clamp((uContrast - 1.0) * 0.45, 0.0, 0.35));

                // Perceptual vibrance boost (protects already-saturated skin/neon tones)
                float luma = luminance(c);
                float maxChannel = max(c.r, max(c.g, c.b));
                float minChannel = min(c.r, min(c.g, c.b));
                float sat = maxChannel - minChannel;
                float vibranceFactor = mix(uSaturation, 1.0 + (uSaturation - 1.0) * 0.45, sat);
                c = mix(vec3(luma), c, vibranceFactor);

                gl_FragColor = vec4(clamp(c, 0.0, 1.0), centerTex.a);
            }
        """
    }
}
