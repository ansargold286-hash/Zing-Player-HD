package com.example.media

import android.content.Context
import android.opengl.GLES20
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.PlaybackException
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure GPU video shader effect that smoothly blurs ONLY external corner logo / watermark areas
 * using multi-ring Gaussian sampling of the video's own pixels:
 * - Zero dark/black overlay spots or patches (pure color-preserving neighborhood blur).
 * - Zero quality loss or pixelation across the rest of the video frame (1:1 pass-through outside corners).
 * - Own Compose channel logos rendered above the video surface stay completely sharp and clear.
 */
@OptIn(UnstableApi::class)
class CornerWatermarkBlurGlEffect : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean =
        inputWidth <= 0 || inputHeight <= 0

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return CornerWatermarkBlurShaderProgram(useHdr = useHdr)
    }

    companion object {
        internal const val INNER_CORNER_X = 0.145f
        internal const val OUTER_CORNER_X = 0.215f
        internal const val INNER_CORNER_Y = 0.095f
        internal const val OUTER_CORNER_Y = 0.155f

        internal const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
              gl_Position = aFramePosition;
              vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
            }
        """

        internal const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec2 uTexelSize;
            varying vec2 vTexSamplingCoord;

            vec3 sampleClamped(vec2 uv) {
              return texture2D(uTexSampler, clamp(uv, vec2(0.002, 0.002), vec2(0.998, 0.998))).rgb;
            }

            void main() {
              vec2 uv = vTexSamplingCoord;
              vec4 baseColor = texture2D(uTexSampler, uv);

              float dx = min(uv.x, 1.0 - uv.x);
              float dy = min(uv.y, 1.0 - uv.y);

              float nx = max(0.0, (dx - 0.145) / 0.070);
              float ny = max(0.0, (dy - 0.095) / 0.060);
              float cornerDist = sqrt(nx * nx + ny * ny);
              float blurWeight = 1.0 - smoothstep(0.0, 1.0, cornerDist);

              if (blurWeight <= 0.002) {
                gl_FragColor = baseColor;
                return;
              }

              vec2 radius = vec2(
                max(uTexelSize.x * 22.0, 0.012),
                max(uTexelSize.y * 22.0, 0.016)
              );
              vec2 r1 = radius * 0.45;
              vec2 r2 = radius;

              vec3 acc = baseColor.rgb * 0.35;
              float wSum = 0.35;

              acc += sampleClamped(uv + vec2( r1.x,  0.0 )) * 0.85;
              acc += sampleClamped(uv + vec2(-r1.x,  0.0 )) * 0.85;
              acc += sampleClamped(uv + vec2( 0.0,   r1.y)) * 0.85;
              acc += sampleClamped(uv + vec2( 0.0,  -r1.y)) * 0.85;
              acc += sampleClamped(uv + vec2( r1.x * 0.707,  r1.y * 0.707)) * 0.80;
              acc += sampleClamped(uv + vec2(-r1.x * 0.707,  r1.y * 0.707)) * 0.80;
              acc += sampleClamped(uv + vec2( r1.x * 0.707, -r1.y * 0.707)) * 0.80;
              acc += sampleClamped(uv + vec2(-r1.x * 0.707, -r1.y * 0.707)) * 0.80;
              wSum += 6.60;

              acc += sampleClamped(uv + vec2( r2.x * 0.924,  r2.y * 0.383)) * 0.45;
              acc += sampleClamped(uv + vec2(-r2.x * 0.924,  r2.y * 0.383)) * 0.45;
              acc += sampleClamped(uv + vec2( r2.x * 0.924, -r2.y * 0.383)) * 0.45;
              acc += sampleClamped(uv + vec2(-r2.x * 0.924, -r2.y * 0.383)) * 0.45;
              acc += sampleClamped(uv + vec2( r2.x * 0.383,  r2.y * 0.924)) * 0.45;
              acc += sampleClamped(uv + vec2(-r2.x * 0.383,  r2.y * 0.924)) * 0.45;
              acc += sampleClamped(uv + vec2( r2.x * 0.383, -r2.y * 0.924)) * 0.45;
              acc += sampleClamped(uv + vec2(-r2.x * 0.383, -r2.y * 0.924)) * 0.45;
              wSum += 3.60;

              vec3 blurredRgb = acc / wSum;
              gl_FragColor = vec4(mix(baseColor.rgb, blurredRgb, blurWeight), baseColor.a);
            }
        """

        /**
         * Kotlin mirror of the shader corner feather weight formula for verification in unit tests.
         * Returns 1.0 inside corner logo zones, smooth 0..1 at the rounded transition, and 0.0 across center video.
         */
        fun computeCornerBlurWeight(u: Float, v: Float): Float {
            val dx = min(u, 1f - u)
            val dy = min(v, 1f - v)
            val nx = ((dx - INNER_CORNER_X) / (OUTER_CORNER_X - INNER_CORNER_X)).coerceAtLeast(0f)
            val ny = ((dy - INNER_CORNER_Y) / (OUTER_CORNER_Y - INNER_CORNER_Y)).coerceAtLeast(0f)
            val t = sqrt(nx * nx + ny * ny).coerceIn(0f, 1f)
            val smooth = t * t * (3f - 2f * t)
            return (1f - smooth).coerceIn(0f, 1f)
        }

        fun isRobolectricRuntime(): Boolean =
            Build.FINGERPRINT.equals("robolectric", ignoreCase = true)

        fun applyToPlayerIfSupported(player: ExoPlayer): Boolean {
            if (isRobolectricRuntime()) return false
            return runCatching {
                player.setVideoEffects(listOf(CornerWatermarkBlurGlEffect()))
                true
            }.getOrDefault(false)
        }

        fun isVideoFrameProcessingError(error: PlaybackException): Boolean {
            return error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
                error.cause is VideoFrameProcessingException
        }
    }
}

@OptIn(UnstableApi::class)
private class CornerWatermarkBlurShaderProgram(
    useHdr: Boolean
) : BaseGlShaderProgram(useHdr, /* texturePoolCapacity = */ 1) {

    private var glProgram: GlProgram? = null
    private var inputWidth: Int = 1
    private var inputHeight: Int = 1

    init {
        try {
            glProgram = GlProgram(
                CornerWatermarkBlurGlEffect.VERTEX_SHADER.trimIndent(),
                CornerWatermarkBlurGlEffect.FRAGMENT_SHADER.trimIndent()
            ).apply {
                setBufferAttribute(
                    "aFramePosition",
                    GlUtil.getNormalizedCoordinateBounds(),
                    GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE
                )
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    @Throws(VideoFrameProcessingException::class)
    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        this.inputWidth = inputWidth.coerceAtLeast(1)
        this.inputHeight = inputHeight.coerceAtLeast(1)
        return Size(this.inputWidth, this.inputHeight)
    }

    @Throws(VideoFrameProcessingException::class)
    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        val program = glProgram ?: return
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            program.setFloatsUniform(
                "uTexelSize",
                floatArrayOf(1f / inputWidth.toFloat(), 1f / inputHeight.toFloat())
            )
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            GlUtil.checkGlError()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    @Throws(VideoFrameProcessingException::class)
    override fun release() {
        super.release()
        try {
            glProgram?.delete()
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        } finally {
            glProgram = null
        }
    }
}
