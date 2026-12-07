package com.example.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.tanh

/**
 * Real-time Media3 PCM AudioProcessor that applies clean extra volume amplification
 * above 100% (101%..200% -> 1.0x..2.5x gain) with soft-knee limiting so dialogue is
 * noticeably louder without harsh digital clipping or distortion.
 */
@UnstableApi
class BoostAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var volumePercent: Int = 100

    fun setVolumePercent(percent: Int) {
        volumePercent = percent.coerceIn(0, 200)
    }

    fun currentGainMultiplier(): Float {
        val pct = volumePercent
        if (pct <= 100) return 1.0f
        val boostFraction = ((pct - 100).coerceIn(0, 100)) / 100f
        // Map 100%..200% smoothly to 1.0x..2.5x linear pre-limiter gain
        return 1.0f + boostFraction * 1.5f
    }

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun isActive(): Boolean {
        return super.isActive() && volumePercent > 100
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining <= 0) return

        val gain = currentGainMultiplier()
        if (gain <= 1.001f) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2) {
                    val sample = inputBuffer.short.toInt()
                    val normalized = sample / 32768f
                    val boosted = softLimitSample(normalized * gain)
                    val outSample = (boosted * 32767f).roundToInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        .toShort()
                    out.putShort(outSample)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.float
                    out.putFloat(softLimitSample(sample * gain))
                }
            }
            else -> {
                out.put(inputBuffer)
            }
        }
        // Copy any trailing leftover byte defensively
        if (inputBuffer.hasRemaining()) {
            out.put(inputBuffer)
        }
        out.flip()
    }

    companion object {
        private const val KNEE_THRESHOLD = 0.72f
        private const val KNEE_HEADROOM = 1.0f - KNEE_THRESHOLD

        /**
         * Preserves linear clarity below 0.72 and softly compresses peaks smoothly into [-1.0, 1.0]
         * using a hyperbolic tangent knee so boosted audio never clips or crackles.
         */
        fun softLimitSample(x: Float): Float {
            val mag = abs(x)
            if (mag <= KNEE_THRESHOLD) return x
            val sign = if (x >= 0f) 1f else -1f
            val excess = (mag - KNEE_THRESHOLD) / KNEE_HEADROOM
            val limited = KNEE_THRESHOLD + KNEE_HEADROOM * tanh(excess.toDouble()).toFloat()
            return (sign * limited).coerceIn(-1.0f, 1.0f)
        }
    }
}
