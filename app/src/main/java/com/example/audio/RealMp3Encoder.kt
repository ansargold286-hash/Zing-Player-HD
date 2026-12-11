package com.example.audio

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import de.sciss.jump3r.mp3.BitStream
import de.sciss.jump3r.mp3.GainAnalysis
import de.sciss.jump3r.mp3.ID3Tag
import de.sciss.jump3r.mp3.Lame
import de.sciss.jump3r.mp3.LameGlobalFlags
import de.sciss.jump3r.mp3.MPEGMode
import de.sciss.jump3r.mp3.Presets
import de.sciss.jump3r.mp3.Quantize
import de.sciss.jump3r.mp3.QuantizePVT
import de.sciss.jump3r.mp3.Reservoir
import de.sciss.jump3r.mp3.Takehiro
import de.sciss.jump3r.mp3.VBRTag
import de.sciss.jump3r.mp3.Version
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure-JVM/Android LAME MP3 encoder built directly over jump3r's core `mp3` & `mpg` modules
 * (zero `javax.sound.sampled` dependency so it works cleanly across all Android API levels).
 */
class RealMp3Encoder(
    inSampleRate: Int,
    channels: Int,
    bitrateKbps: Int = 192,
    quality: Int = 2,
    private val titleMetadata: String? = null
) : Closeable {

    private val effectiveChannels = channels.coerceIn(1, 2)
    private val effectiveInRate = inSampleRate.coerceIn(8000, 96000)
    private val effectiveOutRate = chooseValidMpegSampleRate(effectiveInRate)
    private val effectiveBitrate = chooseValidBitrate(effectiveOutRate, bitrateKbps)

    private val lame = Lame()
    private val ga = GainAnalysis()
    private val bs = BitStream()
    private val presets = Presets()
    private val qupvt = QuantizePVT()
    private val qu = Quantize()
    private val vbr = VBRTag()
    private val ver = Version()
    private val id3 = ID3Tag()
    private val rv = Reservoir()
    private val tak = Takehiro()
    private val mpg = MPGLib()
    private val intf = Interface()
    private val common = Common()
    private val gfp: LameGlobalFlags

    private var headerWritten = false
    private var closed = false
    private var mp3OutBuf = ByteArray(16384)
    private var leftBuf = IntArray(8192)
    private var rightBuf = IntArray(8192)

    init {
        lame.setModules(ga, bs, presets, qupvt, qu, vbr, ver, id3, mpg)
        bs.setModules(ga, mpg, ver, vbr)
        id3.setModules(bs, ver)
        presets.setModules(lame)
        qu.setModules(bs, rv, qupvt, tak)
        qupvt.setModules(tak, rv, lame.enc.psy)
        rv.setModules(bs)
        tak.setModules(qupvt)
        vbr.setModules(lame, bs, ver)
        mpg.setModules(intf, common)
        intf.setModules(vbr, common)

        gfp = lame.lame_init()
        gfp.num_channels = effectiveChannels
        gfp.in_samplerate = effectiveInRate
        gfp.out_samplerate = effectiveOutRate
        gfp.mode = if (effectiveChannels == 1) MPEGMode.MONO else MPEGMode.JOINT_STEREO
        gfp.brate = effectiveBitrate
        gfp.quality = quality.coerceIn(0, 9)
        id3.id3tag_init(gfp)
        gfp.write_id3tag_automatic = false
        gfp.findReplayGain = false

        val rc = lame.lame_init_params(gfp)
        if (rc < 0) {
            runCatching { lame.lame_close(gfp) }
            throw IOException("Unable to initialize MP3 encoder (code=$rc, sr=$effectiveInRate, ch=$effectiveChannels)")
        }
    }

    fun encodeInterleavedPcm16(samples: ShortArray, sampleCountTotal: Int, output: OutputStream) {
        check(!closed) { "Encoder already closed" }
        ensureId3HeaderWritten(output)
        val perChannel = sampleCountTotal / effectiveChannels
        if (perChannel <= 0) return

        ensureSampleBuffers(perChannel)
        if (effectiveChannels == 1) {
            for (i in 0 until perChannel) {
                val s = samples[i].toInt() shl 16
                leftBuf[i] = s
                rightBuf[i] = s
            }
        } else {
            var idx = 0
            for (i in 0 until perChannel) {
                leftBuf[i] = samples[idx++].toInt() shl 16
                rightBuf[i] = samples[idx++].toInt() shl 16
            }
        }
        encodePlanarInt32(perChannel, output)
    }

    fun encodeInterleavedPcm16Bytes(
        pcmBytes: ByteArray,
        offset: Int,
        byteCount: Int,
        bigEndian: Boolean,
        output: OutputStream
    ) {
        check(!closed) { "Encoder already closed" }
        ensureId3HeaderWritten(output)
        val bytesPerFrame = 2 * effectiveChannels
        val frames = byteCount / bytesPerFrame
        if (frames <= 0) return

        ensureSampleBuffers(frames)
        var pos = offset
        if (effectiveChannels == 1) {
            for (i in 0 until frames) {
                val b0 = pcmBytes[pos].toInt() and 0xFF
                val b1 = pcmBytes[pos + 1].toInt() and 0xFF
                val s32 = if (bigEndian) {
                    (b1 shl 16) or (b0 shl 24)
                } else {
                    (b0 shl 16) or (b1 shl 24)
                }
                leftBuf[i] = s32
                rightBuf[i] = s32
                pos += 2
            }
        } else {
            for (i in 0 until frames) {
                val l0 = pcmBytes[pos].toInt() and 0xFF
                val l1 = pcmBytes[pos + 1].toInt() and 0xFF
                val r0 = pcmBytes[pos + 2].toInt() and 0xFF
                val r1 = pcmBytes[pos + 3].toInt() and 0xFF
                leftBuf[i] = if (bigEndian) (l1 shl 16) or (l0 shl 24) else (l0 shl 16) or (l1 shl 24)
                rightBuf[i] = if (bigEndian) (r1 shl 16) or (r0 shl 24) else (r0 shl 16) or (r1 shl 24)
                pos += 4
            }
        }
        encodePlanarInt32(frames, output)
    }

    fun encodeInterleavedPcmFloatBuffer(buffer: ByteBuffer, sampleFloatCount: Int, output: OutputStream) {
        check(!closed) { "Encoder already closed" }
        ensureId3HeaderWritten(output)
        val fb = buffer.duplicate().order(ByteOrder.nativeOrder()).asFloatBuffer()
        val frames = sampleFloatCount / effectiveChannels
        if (frames <= 0) return
        ensureSampleBuffers(frames)
        if (effectiveChannels == 1) {
            for (i in 0 until frames) {
                val f = fb.get().coerceIn(-1f, 1f)
                val s32 = (f * 2_147_483_520f).roundToInt()
                leftBuf[i] = s32
                rightBuf[i] = s32
            }
        } else {
            for (i in 0 until frames) {
                val l = (fb.get().coerceIn(-1f, 1f) * 2_147_483_520f).roundToInt()
                val r = (fb.get().coerceIn(-1f, 1f) * 2_147_483_520f).roundToInt()
                leftBuf[i] = l
                rightBuf[i] = r
            }
        }
        encodePlanarInt32(frames, output)
    }

    private fun encodePlanarInt32(frames: Int, output: OutputStream) {
        val neededOut = (1.25 * frames + 7200.0).toInt().coerceAtLeast(16384)
        if (mp3OutBuf.size < neededOut) {
            mp3OutBuf = ByteArray(neededOut)
        }
        val written = lame.lame_encode_buffer_int(
            gfp,
            leftBuf,
            rightBuf,
            frames,
            mp3OutBuf,
            0,
            mp3OutBuf.size
        )
        if (written < 0) {
            throw IOException("MP3 encode failed with LAME error code $written")
        }
        if (written > 0) {
            output.write(mp3OutBuf, 0, written)
        }
    }

    fun flush(output: OutputStream) {
        if (closed) return
        ensureId3HeaderWritten(output)
        val flushed = lame.lame_encode_flush(gfp, mp3OutBuf, 0, mp3OutBuf.size)
        if (flushed > 0) {
            output.write(mp3OutBuf, 0, flushed)
        }
        output.flush()
    }

    override fun close() {
        if (!closed) {
            closed = true
            runCatching { lame.lame_close(gfp) }
        }
    }

    private fun ensureId3HeaderWritten(output: OutputStream) {
        if (headerWritten) return
        headerWritten = true
        val tagBytes = buildId3v23Tag(title = titleMetadata)
        output.write(tagBytes)
    }

    private fun ensureSampleBuffers(frames: Int) {
        if (leftBuf.size < frames) {
            leftBuf = IntArray(frames)
            rightBuf = IntArray(frames)
        }
    }

    companion object {
        private fun chooseValidMpegSampleRate(inRate: Int): Int {
            return when {
                inRate >= 46000 -> 48000
                inRate >= 38000 -> 44100
                inRate >= 28000 -> 32000
                inRate >= 23000 -> 24000
                inRate >= 19000 -> 22050
                inRate >= 14000 -> 16000
                inRate >= 11500 -> 12000
                inRate >= 9500 -> 11025
                else -> 8000
            }
        }

        private fun chooseValidBitrate(outRate: Int, desiredKbps: Int): Int {
            return if (outRate >= 32000) {
                // MPEG-1 Layer III standard CBR rates
                val allowed = intArrayOf(96, 112, 128, 160, 192, 224, 256, 320)
                allowed.minByOrNull { abs(it - desiredKbps) } ?: 192
            } else {
                // MPEG-2 / 2.5 Layer III standard CBR rates
                val allowed = intArrayOf(48, 56, 64, 80, 96, 112, 128, 160)
                allowed.minByOrNull { abs(it - desiredKbps.coerceAtMost(160)) } ?: 128
            }
        }

        internal fun buildId3v23Tag(title: String?): ByteArray {
            val frames = ArrayList<ByteArray>()
            val cleanTitle = title?.trim()?.takeIf { it.isNotBlank() }?.take(120)
            if (cleanTitle != null) {
                frames.add(buildTextId3Frame("TIT2", cleanTitle))
            }
            frames.add(buildTextId3Frame("TSSE", "Zing Player HD LAME MP3"))

            val bodySize = frames.sumOf { it.size }
            val result = ByteArray(10 + bodySize)
            result[0] = 'I'.code.toByte()
            result[1] = 'D'.code.toByte()
            result[2] = '3'.code.toByte()
            result[3] = 3 // ID3v2.3
            result[4] = 0
            result[5] = 0
            // Synchsafe 28-bit size
            result[6] = ((bodySize shr 21) and 0x7F).toByte()
            result[7] = ((bodySize shr 14) and 0x7F).toByte()
            result[8] = ((bodySize shr 7) and 0x7F).toByte()
            result[9] = (bodySize and 0x7F).toByte()

            var pos = 10
            for (f in frames) {
                System.arraycopy(f, 0, result, pos, f.size)
                pos += f.size
            }
            return result
        }

        private fun buildTextId3Frame(frameId: String, text: String): ByteArray {
            val idBytes = frameId.toByteArray(Charsets.US_ASCII)
            val utf16Bytes = text.toByteArray(Charsets.UTF_16LE)
            // Encoding 0x01 (UTF-16 with BOM 0xFF 0xFE)
            val payloadSize = 3 + utf16Bytes.size
            val out = ByteArray(10 + payloadSize)
            System.arraycopy(idBytes, 0, out, 0, 4)
            out[4] = ((payloadSize shr 24) and 0xFF).toByte()
            out[5] = ((payloadSize shr 16) and 0xFF).toByte()
            out[6] = ((payloadSize shr 8) and 0xFF).toByte()
            out[7] = (payloadSize and 0xFF).toByte()
            out[8] = 0
            out[9] = 0
            out[10] = 0x01 // UTF-16 with BOM
            out[11] = 0xFF.toByte()
            out[12] = 0xFE.toByte()
            System.arraycopy(utf16Bytes, 0, out, 13, utf16Bytes.size)
            return out
        }
    }
}

object AudioToMp3Converter {

    private val MPEG1_L3_BITRATES = intArrayOf(
        0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0
    )
    private val MPEG2_L3_BITRATES = intArrayOf(
        0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0
    )
    private val MPEG1_SAMPLE_RATES = intArrayOf(44100, 48000, 32000, 0)

    data class Mp3ValidationInfo(
        val isValid: Boolean,
        val frameCount: Int = 0,
        val sampleRate: Int = 0,
        val bitrateKbps: Int = 0
    )

    fun looksLikeValidMp3(file: File): Boolean = inspectMp3File(file).isValid

    fun inspectMp3File(file: File): Mp3ValidationInfo {
        if (!file.exists() || !file.isFile || file.length() < 128L) {
            return Mp3ValidationInfo(false)
        }
        val maxRead = file.length().coerceAtMost(256L * 1024L).toInt()
        val buf = ByteArray(maxRead)
        val totalRead = FileInputStream(file).use { input ->
            var off = 0
            while (off < maxRead) {
                val n = input.read(buf, off, maxRead - off)
                if (n <= 0) break
                off += n
            }
            off
        }
        if (totalRead < 64) return Mp3ValidationInfo(false)

        var startOffset = 0
        if (totalRead >= 10 &&
            buf[0] == 'I'.code.toByte() &&
            buf[1] == 'D'.code.toByte() &&
            buf[2] == '3'.code.toByte()
        ) {
            val tagSize = ((buf[6].toInt() and 0x7F) shl 21) or
                ((buf[7].toInt() and 0x7F) shl 14) or
                ((buf[8].toInt() and 0x7F) shl 7) or
                (buf[9].toInt() and 0x7F)
            val afterTag = 10 + tagSize
            if (afterTag < totalRead - 4) {
                startOffset = afterTag
            }
        }

        // Find first valid MPEG Layer III frame sync within reasonable lead-in
        val searchLimit = (startOffset + 8192).coerceAtMost(totalRead - 4)
        var pos = startOffset
        while (pos < searchLimit) {
            val frameLen = parseLayer3FrameLength(buf, pos)
            if (frameLen > 0) {
                // Verify chained Layer III frames along the stream
                var cur = pos
                var count = 0
                var firstSr = 0
                var firstBr = 0
                while (cur + 4 <= totalRead) {
                    val hdr = parseLayer3FrameHeader(buf, cur) ?: break
                    if (count == 0) {
                        firstSr = hdr.sampleRate
                        firstBr = hdr.bitrateKbps
                    }
                    count++
                    if (count >= 3 || cur + hdr.frameLength >= totalRead - 4) {
                        break
                    }
                    cur += hdr.frameLength
                }
                if (count >= 2 || (count == 1 && pos + frameLen >= totalRead - 16)) {
                    return Mp3ValidationInfo(
                        isValid = true,
                        frameCount = count,
                        sampleRate = firstSr,
                        bitrateKbps = firstBr
                    )
                }
            }
            pos++
        }
        return Mp3ValidationInfo(false)
    }

    private data class Layer3FrameHeader(
        val frameLength: Int,
        val sampleRate: Int,
        val bitrateKbps: Int
    )

    private fun parseLayer3FrameLength(buf: ByteArray, offset: Int): Int =
        parseLayer3FrameHeader(buf, offset)?.frameLength ?: -1

    private fun parseLayer3FrameHeader(buf: ByteArray, offset: Int): Layer3FrameHeader? {
        if (offset + 4 > buf.size) return null
        val b0 = buf[offset].toInt() and 0xFF
        val b1 = buf[offset + 1].toInt() and 0xFF
        val b2 = buf[offset + 2].toInt() and 0xFF
        if (b0 != 0xFF || (b1 and 0xE0) != 0xE0) return null
        val versionBits = (b1 ushr 3) and 0x03
        val layerBits = (b1 ushr 1) and 0x03
        if (versionBits == 1 || layerBits != 1) return null // must be Layer III

        val bitrateIdx = (b2 ushr 4) and 0x0F
        val srIdx = (b2 ushr 2) and 0x03
        val padding = (b2 ushr 1) and 0x01
        if (bitrateIdx <= 0 || bitrateIdx >= 15 || srIdx >= 3) return null

        val baseSr = MPEG1_SAMPLE_RATES[srIdx]
        val sampleRate = when (versionBits) {
            3 -> baseSr // MPEG-1
            2 -> baseSr / 2 // MPEG-2
            0 -> baseSr / 4 // MPEG-2.5
            else -> return null
        }
        val bitrateKbps = if (versionBits == 3) MPEG1_L3_BITRATES[bitrateIdx] else MPEG2_L3_BITRATES[bitrateIdx]
        if (bitrateKbps <= 0 || sampleRate <= 0) return null

        val coeff = if (versionBits == 3) 144 else 72
        val frameLen = (coeff * (bitrateKbps * 1000)) / sampleRate + padding
        if (frameLen < 16) return null
        return Layer3FrameHeader(
            frameLength = frameLen,
            sampleRate = sampleRate,
            bitrateKbps = bitrateKbps
        )
    }

    /**
     * Converts an audio or video file (M4A/AAC, MP4, WebM/Opus, WAV, or existing MP3)
     * into a genuine MPEG-1 Audio Layer III (`.mp3`) file.
     */
    fun convertFileToMp3(
        inputFile: File,
        outputMp3File: File,
        title: String? = null,
        bitrateKbps: Int = 192,
        onProgress: (Int) -> Unit = {}
    ): Boolean {
        if (!inputFile.exists() || inputFile.length() <= 0L) return false

        // 1. If the downloaded stream is already a genuine MP3 audio file, copy directly.
        if (looksLikeValidMp3(inputFile)) {
            BufferedInputStream(FileInputStream(inputFile), 64 * 1024).use { src ->
                BufferedOutputStream(FileOutputStream(outputMp3File), 64 * 1024).use { dst ->
                    val buf = ByteArray(64 * 1024)
                    val total = inputFile.length().coerceAtLeast(1L)
                    var copied = 0L
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        dst.write(buf, 0, read)
                        copied += read
                        onProgress(((copied * 100L) / total).toInt().coerceIn(0, 100))
                    }
                    dst.flush()
                }
            }
            return looksLikeValidMp3(outputMp3File)
        }

        // 2. If the input is RIFF/WAVE PCM audio, transcode directly without Android MediaCodec.
        if (isRiffWaveFile(inputFile)) {
            val wavOk = convertWavToMp3(
                wavFile = inputFile,
                outputMp3File = outputMp3File,
                title = title,
                bitrateKbps = bitrateKbps,
                onProgress = onProgress
            )
            if (wavOk && looksLikeValidMp3(outputMp3File)) return true
        }

        // 3. Extract & decode audio track from M4A / MP4 / WebM / MKV / TS via MediaExtractor + MediaCodec.
        return transcodeContainerAudioViaMediaCodec(
            inputFile = inputFile,
            outputMp3File = outputMp3File,
            title = title,
            bitrateKbps = bitrateKbps,
            onProgress = onProgress
        )
    }

    private fun isRiffWaveFile(file: File): Boolean {
        if (file.length() < 44L) return false
        val hdr = ByteArray(12)
        val n = FileInputStream(file).use { it.read(hdr) }
        if (n < 12) return false
        return hdr[0] == 'R'.code.toByte() &&
            hdr[1] == 'I'.code.toByte() &&
            hdr[2] == 'F'.code.toByte() &&
            hdr[3] == 'F'.code.toByte() &&
            hdr[8] == 'W'.code.toByte() &&
            hdr[9] == 'A'.code.toByte() &&
            hdr[10] == 'V'.code.toByte() &&
            hdr[11] == 'E'.code.toByte()
    }

    internal fun convertWavToMp3(
        wavFile: File,
        outputMp3File: File,
        title: String? = null,
        bitrateKbps: Int = 192,
        onProgress: (Int) -> Unit = {}
    ): Boolean {
        return runCatching {
            BufferedInputStream(FileInputStream(wavFile), 64 * 1024).use { input ->
                val riffHdr = ByteArray(12)
                if (input.read(riffHdr) != 12) return@runCatching false

                var audioFormat = 1
                var channels = 2
                var sampleRate = 44100
                var bitsPerSample = 16
                var foundFmt = false
                var dataSize = 0L

                val chunkHdr = ByteArray(8)
                while (readFully(input, chunkHdr, 8)) {
                    val id = String(chunkHdr, 0, 4, Charsets.US_ASCII)
                    val chunkLen = leInt32(chunkHdr, 4).toLong() and 0xFFFFFFFFL
                    if (id == "fmt ") {
                        val fmtBytes = ByteArray(chunkLen.toInt().coerceAtLeast(16))
                        if (!readFully(input, fmtBytes, fmtBytes.size)) return@runCatching false
                        audioFormat = leUInt16(fmtBytes, 0)
                        channels = leUInt16(fmtBytes, 2).coerceIn(1, 2)
                        sampleRate = leInt32(fmtBytes, 4).coerceIn(8000, 96000)
                        bitsPerSample = leUInt16(fmtBytes, 14)
                        foundFmt = true
                        if ((chunkLen and 1L) != 0L) skipFully(input, 1L)
                    } else if (id == "data") {
                        dataSize = chunkLen
                        break
                    } else {
                        skipFully(input, chunkLen + (chunkLen and 1L))
                    }
                }
                if (!foundFmt || (audioFormat != 1 && audioFormat != 3) || dataSize <= 0L) {
                    return@runCatching false
                }

                BufferedOutputStream(FileOutputStream(outputMp3File), 64 * 1024).use { out ->
                    RealMp3Encoder(
                        inSampleRate = sampleRate,
                        channels = channels,
                        bitrateKbps = bitrateKbps,
                        titleMetadata = title
                    ).use { encoder ->
                        val bytesPerSample = (bitsPerSample / 8).coerceAtLeast(1)
                        val frameAlign = (bytesPerSample * channels).coerceAtLeast(1)
                        val readChunk = ((16384 / frameAlign) * frameAlign).coerceAtLeast(frameAlign)
                        val rawBuf = ByteArray(readChunk)
                        var processed = 0L
                        while (processed < dataSize) {
                            val toRead = (dataSize - processed).coerceAtMost(rawBuf.size.toLong()).toInt()
                            val n = input.read(rawBuf, 0, toRead)
                            if (n <= 0) break
                            val aligned = (n / frameAlign) * frameAlign
                            if (aligned > 0) {
                                when {
                                    audioFormat == 1 && bitsPerSample == 16 -> {
                                        encoder.encodeInterleavedPcm16Bytes(
                                            pcmBytes = rawBuf,
                                            offset = 0,
                                            byteCount = aligned,
                                            bigEndian = false,
                                            output = out
                                        )
                                    }
                                    audioFormat == 1 && bitsPerSample == 8 -> {
                                        val count = aligned
                                        val shorts = ShortArray(count)
                                        for (i in 0 until count) {
                                            shorts[i] = (((rawBuf[i].toInt() and 0xFF) - 128) shl 8).toShort()
                                        }
                                        encoder.encodeInterleavedPcm16(shorts, count, out)
                                    }
                                    audioFormat == 3 && bitsPerSample == 32 -> {
                                        val count = aligned / 4
                                        val shorts = ShortArray(count)
                                        val bb = ByteBuffer.wrap(rawBuf, 0, aligned).order(ByteOrder.LITTLE_ENDIAN)
                                        for (i in 0 until count) {
                                            val f = bb.float.coerceIn(-1f, 1f)
                                            shorts[i] = (f * 32767f).roundToInt().toShort()
                                        }
                                        encoder.encodeInterleavedPcm16(shorts, count, out)
                                    }
                                    else -> return@runCatching false
                                }
                            }
                            processed += n
                            onProgress(((processed * 100L) / dataSize).toInt().coerceIn(0, 99))
                        }
                        encoder.flush(out)
                        onProgress(100)
                    }
                }
                looksLikeValidMp3(outputMp3File)
            }
        }.onFailure {
            runCatching { outputMp3File.delete() }
        }.getOrDefault(false)
    }

    private fun transcodeContainerAudioViaMediaCodec(
        inputFile: File,
        outputMp3File: File,
        title: String?,
        bitrateKbps: Int,
        onProgress: (Int) -> Unit
    ): Boolean {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var encoder: RealMp3Encoder? = null
        var outStream: BufferedOutputStream? = null

        return try {
            extractor.setDataSource(inputFile.absolutePath)
            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/", ignoreCase = true)) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return false

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return false
            extractor.selectTrack(audioTrackIndex)

            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION).coerceAtLeast(1L)
            } else {
                0L
            }
            var sampleRate = audioFormat.getIntegerSafe(MediaFormat.KEY_SAMPLE_RATE, 44100)
            var channels = audioFormat.getIntegerSafe(MediaFormat.KEY_CHANNEL_COUNT, 2).coerceIn(1, 2)
            var pcmEncoding = audioFormat.getIntegerSafe(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)

            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(audioFormat, null, null, 0)
                start()
            }

            outStream = BufferedOutputStream(FileOutputStream(outputMp3File), 64 * 1024)
            val bufInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var rawCopyBuf = ByteArray(16384)
            var lastReportedPct = -1

            while (!outputDone) {
                if (Thread.currentThread().isInterrupted) {
                    throw InterruptedException("MP3 conversion cancelled")
                }

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            inBuf.clear()
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx,
                                    0,
                                    0,
                                    0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        sampleRate = outFmt.getIntegerSafe(MediaFormat.KEY_SAMPLE_RATE, sampleRate)
                        channels = outFmt.getIntegerSafe(MediaFormat.KEY_CHANNEL_COUNT, channels).coerceIn(1, 2)
                        pcmEncoding = outFmt.getIntegerSafe(MediaFormat.KEY_PCM_ENCODING, pcmEncoding)
                    }
                    outIdx >= 0 -> {
                        if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufInfo.size > 0) {
                            val activeEncoder = encoder ?: RealMp3Encoder(
                                inSampleRate = sampleRate,
                                channels = channels,
                                bitrateKbps = bitrateKbps,
                                titleMetadata = title
                            ).also { encoder = it }

                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null) {
                                outBuf.position(bufInfo.offset)
                                outBuf.limit(bufInfo.offset + bufInfo.size)
                                if (pcmEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                    activeEncoder.encodeInterleavedPcmFloatBuffer(
                                        buffer = outBuf,
                                        sampleFloatCount = bufInfo.size / 4,
                                        output = outStream
                                    )
                                } else {
                                    if (rawCopyBuf.size < bufInfo.size) {
                                        rawCopyBuf = ByteArray(bufInfo.size)
                                    }
                                    outBuf.get(rawCopyBuf, 0, bufInfo.size)
                                    val isBigEndian = outBuf.order() == ByteOrder.BIG_ENDIAN
                                    if (pcmEncoding == AudioFormat.ENCODING_PCM_8BIT) {
                                        val shorts = ShortArray(bufInfo.size)
                                        for (i in 0 until bufInfo.size) {
                                            shorts[i] = (((rawCopyBuf[i].toInt() and 0xFF) - 128) shl 8).toShort()
                                        }
                                        activeEncoder.encodeInterleavedPcm16(shorts, bufInfo.size, outStream)
                                    } else {
                                        activeEncoder.encodeInterleavedPcm16Bytes(
                                            pcmBytes = rawCopyBuf,
                                            offset = 0,
                                            byteCount = bufInfo.size,
                                            bigEndian = isBigEndian,
                                            output = outStream
                                        )
                                    }
                                }
                            }
                        }

                        codec.releaseOutputBuffer(outIdx, false)
                        if (durationUs > 0L && bufInfo.presentationTimeUs > 0L) {
                            val pct = ((bufInfo.presentationTimeUs * 100L) / durationUs).toInt().coerceIn(0, 99)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                        if ((bufInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            val finalEncoder = encoder ?: return false
            finalEncoder.flush(outStream)
            outStream.flush()
            onProgress(100)
            looksLikeValidMp3(outputMp3File)
        } catch (t: Throwable) {
            if (t is InterruptedException) throw t
            runCatching { outputMp3File.delete() }
            false
        } finally {
            runCatching { outStream?.close() }
            runCatching { encoder?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun MediaFormat.getIntegerSafe(key: String, fallback: Int): Int {
        return runCatching {
            if (containsKey(key)) getInteger(key) else fallback
        }.getOrDefault(fallback)
    }

    private fun readFully(input: BufferedInputStream, target: ByteArray, len: Int): Boolean {
        var off = 0
        while (off < len) {
            val n = input.read(target, off, len - off)
            if (n <= 0) return false
            off += n
        }
        return true
    }

    private fun skipFully(input: BufferedInputStream, count: Long) {
        var rem = count
        val scratch = ByteArray(1024)
        while (rem > 0L) {
            val chunk = rem.coerceAtMost(scratch.size.toLong()).toInt()
            val n = input.read(scratch, 0, chunk)
            if (n <= 0) break
            rem -= n
        }
    }

    private fun leUInt16(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or ((buf[off + 1].toInt() and 0xFF) shl 8)

    private fun leInt32(buf: ByteArray, off: Int): Int =
        (buf[off].toInt() and 0xFF) or
            ((buf[off + 1].toInt() and 0xFF) shl 8) or
            ((buf[off + 2].toInt() and 0xFF) shl 16) or
            ((buf[off + 3].toInt() and 0xFF) shl 24)
}
