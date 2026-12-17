package com.example

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.audio.AudioToMp3Converter
import com.example.audio.BoostAudioProcessor
import com.example.audio.RealMp3Encoder
import com.example.data.DownloadProgressInfo
import com.example.data.GitHubUpdateChecker
import com.example.data.VideoDownloadManager
import com.example.media.CornerWatermarkBlurGlEffect
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.data.FallbackZingKidsAiRepository
import com.example.model.ZingKidsBlockSchedule
import com.example.model.ZingKidsPlaylistSchedule
import com.example.model.ZingKidsScheduler
import com.example.model.ZingTvBroadcastSnapshot
import com.example.model.ZingTvBreakPromoCampaign
import com.example.model.ZingTvContentType
import com.example.model.ZingTvScheduler
import com.example.model.classifyHomeVideoCategory
import com.example.model.formatDurationClock
import com.example.model.nextNonRepeatingShortIndex
import kotlinx.coroutines.runBlocking
import java.util.Calendar
import java.util.TimeZone
import de.sciss.jump3r.mpg.Common
import de.sciss.jump3r.mpg.Interface
import de.sciss.jump3r.mpg.MPGLib
import de.sciss.jump3r.mp3.MP3Data
import de.sciss.jump3r.mp3.VBRTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

class ExampleUnitTest {

    @Test
    fun aspectModeCyclesThroughAllModes() {
        assertEquals(AspectMode.LANDSCAPE_16_9, AspectMode.AUTO.next())
        assertEquals(AspectMode.PORTRAIT_9_16, AspectMode.LANDSCAPE_16_9.next())
        assertEquals(AspectMode.FILL, AspectMode.PORTRAIT_9_16.next())
        assertEquals(AspectMode.AUTO, AspectMode.FILL.next())
    }

    @Test
    fun formatDurationClockFormatsMinutesAndHours() {
        assertEquals("00:12", formatDurationClock(12L))
        assertEquals("12:45", formatDurationClock(765L))
        assertEquals("1:01:05", formatDurationClock(3665L))
    }

    @Test
    fun bottomNavigationTabsContainHomeShortsVideosFoldersOnly() {
        val labels = BottomNavTab.entries.map { it.label }
        assertEquals(listOf("Home", "Shorts", "Videos", "Folders"), labels)
        assertFalse(labels.contains("Settings"))
    }

    @Test
    fun durationSensorClassifiesShortTvShowsAndMoviesAccurately() {
        assertNull(classifyHomeVideoCategory(0L, hasKnownDuration = true))
        assertNull(classifyHomeVideoCategory(30L, hasKnownDuration = false))

        assertEquals(HomeVideoCategory.SHORT_VIDEOS, classifyHomeVideoCategory(1L))
        assertEquals(HomeVideoCategory.SHORT_VIDEOS, classifyHomeVideoCategory(45L))
        assertEquals(HomeVideoCategory.SHORT_VIDEOS, classifyHomeVideoCategory(59L))

        assertNull(classifyHomeVideoCategory(60L))
        assertNull(classifyHomeVideoCategory(300L))
        assertNull(classifyHomeVideoCategory(899L))

        assertEquals(HomeVideoCategory.TV_SHOWS, classifyHomeVideoCategory(900L))
        assertEquals(HomeVideoCategory.TV_SHOWS, classifyHomeVideoCategory(1350L))
        assertEquals(HomeVideoCategory.TV_SHOWS, classifyHomeVideoCategory(1800L))

        assertNull(classifyHomeVideoCategory(1801L))
        assertNull(classifyHomeVideoCategory(3599L))

        assertEquals(HomeVideoCategory.MOVIES, classifyHomeVideoCategory(3600L))
        assertEquals(HomeVideoCategory.MOVIES, classifyHomeVideoCategory(5400L))
    }

    @Test
    fun nextNonRepeatingShortIndexPlaysEveryVideoOnceBeforeRestarting() {
        fun short(id: String) = VideoItem(
            id = id,
            title = id,
            folderName = "Shorts",
            isRecent = true,
            durationSec = 25L,
            durationText = "00:25",
            aspectHintPortrait = true,
            mediaUrl = "content://media/$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = id,
            isDeviceVideo = true,
            hasKnownDuration = true
        )

        val shorts = listOf(short("s1"), short("s2"), short("s3"))

        val step1 = nextNonRepeatingShortIndex(shorts, currentIndex = 0, playedInCycleIds = emptySet())!!
        assertEquals(1, step1.nextIndex)
        assertFalse(step1.restartedCycle)
        assertEquals(setOf("s1"), step1.updatedPlayedIds)

        val step2 = nextNonRepeatingShortIndex(shorts, currentIndex = 1, playedInCycleIds = step1.updatedPlayedIds)!!
        assertEquals(2, step2.nextIndex)
        assertFalse(step2.restartedCycle)
        assertEquals(setOf("s1", "s2"), step2.updatedPlayedIds)

        val step3 = nextNonRepeatingShortIndex(shorts, currentIndex = 2, playedInCycleIds = step2.updatedPlayedIds)!!
        assertEquals(0, step3.nextIndex)
        assertTrue(step3.restartedCycle)
        assertEquals(emptySet<String>(), step3.updatedPlayedIds)

        // Starting from last item plays 0 then 1 before restarting back to 0
        val midStep1 = nextNonRepeatingShortIndex(shorts, currentIndex = 2, playedInCycleIds = setOf("s3"))!!
        assertEquals(0, midStep1.nextIndex)
        assertFalse(midStep1.restartedCycle)

        // Single-item short list stays on index 0 cleanly
        val singleStep = nextNonRepeatingShortIndex(listOf(short("only")), currentIndex = 0, playedInCycleIds = setOf("only"))!!
        assertEquals(0, singleStep.nextIndex)
        assertTrue(singleStep.restartedCycle)
    }

    @Test
    fun videoDownloaderUrlValidationAndHtmlExtractorWork() {
        assertEquals("Zing Player HD", VideoDownloadManager.PUBLIC_FOLDER_NAME)
        assertEquals("Zinc Player HD YouTube Video", VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME)
        assertTrue(VideoDownloadManager.isValidHttpUrl("https://example.com/video.mp4"))
        assertTrue(VideoDownloadManager.isValidHttpUrl("http://cdn.example.org/watch?v=1"))
        assertFalse(VideoDownloadManager.isValidHttpUrl(""))
        assertFalse(VideoDownloadManager.isValidHttpUrl("ftp://example.com/a.mp4"))
        assertFalse(VideoDownloadManager.isValidHttpUrl("not a url"))

        assertEquals(
            "https://cdn.example.com/clip.mp4",
            VideoDownloadManager.extractFirstUrl("Watch this video https://cdn.example.com/clip.mp4)")
        )

        val htmlWithOgVideo = """
            <html><head>
            <meta property="og:video:secure_url" content="https://cdn.example.com/clip.mp4?hd=1"/>
            </head></html>
        """.trimIndent()
        assertEquals(
            "https://cdn.example.com/clip.mp4?hd=1",
            VideoDownloadManager.extractVideoUrlFromHtml(htmlWithOgVideo)
        )

        val htmlWithSocialStreams = """
            {"sd_src":"https:\/\/cdn.example.net\/sd.mp4","hd_src":"https:\/\/cdn.example.net\/hd.mp4"}
        """.trimIndent()
        assertEquals(
            "https://cdn.example.net/hd.mp4",
            VideoDownloadManager.extractVideoUrlFromHtml(htmlWithSocialStreams, "720p")
        )
        assertEquals(
            "https://cdn.example.net/sd.mp4",
            VideoDownloadManager.extractVideoUrlFromHtml(htmlWithSocialStreams, "360p")
        )

        val htmlWithJsonPlayAddr = """{"playAddr":"https:\/\/media.example.net\/stream\/short.mp4"}"""
        assertEquals(
            "https://media.example.net/stream/short.mp4",
            VideoDownloadManager.extractVideoUrlFromHtml(htmlWithJsonPlayAddr)
        )
    }

    @Test
    fun youtubeAndTikTokUrlDetectionAndHtmlExtractionWork() {
        assertEquals(
            "dQw4w9WgXcQ",
            VideoDownloadManager.extractYouTubeVideoId("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=5s")
        )
        assertEquals(
            "AbCdEfGhIjK",
            VideoDownloadManager.extractYouTubeVideoId("https://youtube.com/shorts/AbCdEfGhIjK?si=xyz")
        )
        assertEquals(
            "dQw4w9WgXcQ",
            VideoDownloadManager.extractYouTubeVideoId("https://youtu.be/dQw4w9WgXcQ")
        )
        assertNull(VideoDownloadManager.extractYouTubeVideoId("https://vt.tiktok.com/ZSsvgCS3M/"))

        assertTrue(VideoDownloadManager.isYouTubeUrl("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertTrue(VideoDownloadManager.isYouTubeUrl("https://youtu.be/dQw4w9WgXcQ"))
        assertFalse(VideoDownloadManager.isYouTubeUrl("https://vt.tiktok.com/ZSsvgCS3M/"))

        assertTrue(VideoDownloadManager.isTikTokUrl("https://vt.tiktok.com/ZSsvgCS3M/"))
        assertTrue(VideoDownloadManager.isTikTokUrl("https://www.tiktok.com/@user/video/123456"))
        assertFalse(VideoDownloadManager.isTikTokUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))

        val tikHtml = """{"downloadAddr":"https:\/\/v16.tiktokcdn.com\/hd_video.mp4","playAddr":"https:\/\/v16.tiktokcdn.com\/sd_video.mp4"}"""
        assertEquals(
            "https://v16.tiktokcdn.com/hd_video.mp4",
            VideoDownloadManager.extractTikTokStreamFromHtml(tikHtml, "720p")
        )
        assertEquals(
            "https://v16.tiktokcdn.com/sd_video.mp4",
            VideoDownloadManager.extractTikTokStreamFromHtml(tikHtml, "360p")
        )
    }

    @Test
    fun youtubeCipherDecipherHlsParsingAndCapturedStreamSelectionWork() {
        val sampleJs = """
            var xy={aB:function(a){a.reverse()},cD:function(a,b){a.splice(0,b)},eF:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c}};
            zz=function(a){a=a.split("");xy.cD(a,1);xy.aB(a);xy.eF(a,2);return a.join("")};
        """.trimIndent()
        // "abcdef": splice(0,1) -> "bcdef"; reverse -> "fedcb"; swap(0,2) -> "defcb"
        assertEquals("defcb", VideoDownloadManager.decipherSignatureWithJs(sampleJs, "abcdef"))

        val resolvedCipher = VideoDownloadManager.resolveSignatureCipherUrl(
            cipherText = "s=abcdef&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fitag%3D18",
            signatureDecipher = { VideoDownloadManager.decipherSignatureWithJs(sampleJs, it) }
        )
        assertEquals(
            "https://rr1.googlevideo.com/videoplayback?itag=18&sig=defcb",
            resolvedCipher
        )

        val masterPlaylist = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="aud_mp4",NAME="English",URI="audio_128.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=1200000,RESOLUTION=1280x720,CODECS="avc1.4d401f",AUDIO="aud_mp4"
            video_720.m3u8
            #EXT-X-STREAM-INF:BANDWIDTH=3000000,RESOLUTION=1920x1080,CODECS="avc1.640028",AUDIO="aud_mp4"
            video_1080.m3u8
        """.trimIndent()
        val (vid720, aud720) = VideoDownloadManager.selectHlsPlaylistVariants(
            masterUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
            masterPlaylist = masterPlaylist,
            targetHeight = 720
        )
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/video_720.m3u8", vid720)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/audio_128.m3u8", aud720)

        val (vid1080, _) = VideoDownloadManager.selectHlsPlaylistVariants(
            masterUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/master.m3u8",
            masterPlaylist = masterPlaylist,
            targetHeight = 1080
        )
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/video_1080.m3u8", vid1080)

        val mediaPlaylist = """
            #EXTM3U
            #EXT-X-MAP:URI="init.mp4"
            #EXTINF:5.0,
            seg_001.m4s
            #EXTINF:5.0,
            seg_002.m4s
        """.trimIndent()
        val segments = VideoDownloadManager.parseHlsMediaSegments(
            playlistUrl = "https://manifest.googlevideo.com/hls/video_720.m3u8",
            playlistText = mediaPlaylist
        )
        assertEquals("https://manifest.googlevideo.com/hls/init.mp4", segments.initMapUrl)
        assertEquals(
            listOf(
                "https://manifest.googlevideo.com/hls/seg_001.m4s",
                "https://manifest.googlevideo.com/hls/seg_002.m4s"
            ),
            segments.segmentUrls
        )

        val normalizedVid = VideoDownloadManager.normalizeCapturedPlaybackUrl(
            "https://rr2---sn.googlevideo.com/videoplayback?itag=136&mime=video%2Fmp4&range=0-65535&rn=1&rbuf=0&ump=1"
        )
        assertNotNull(normalizedVid)
        assertEquals(136, normalizedVid!!.itag)
        assertEquals(720, normalizedVid.height)
        assertFalse(normalizedVid.isAudio)
        assertFalse(normalizedVid.url.contains("range="))
        assertFalse(normalizedVid.url.contains("rn="))

        val normalizedAud = VideoDownloadManager.normalizeCapturedPlaybackUrl(
            "https://rr2---sn.googlevideo.com/videoplayback?itag=140&mime=audio%2Fmp4&range=0-1000"
        )!!
        assertTrue(normalizedAud.isAudio)

        val picked = VideoDownloadManager.selectFromCapturedYouTubeStreams(
            capturedStreams = listOf(normalizedVid, normalizedAud),
            qualityLabel = "720p",
            headers = mapOf("User-Agent" to "Chrome"),
            titleHint = "Live Video"
        )
        assertNotNull(picked)
        assertEquals(normalizedVid.url, picked!!.primaryVideoUrl)
        assertEquals(normalizedAud.url, picked.adaptiveAudioUrl)
    }

    @Test
    fun boostAudioProcessorAppliesCleanGainUpTo200PercentWithoutClipping() {
        val processor = BoostAudioProcessor()
        assertEquals(1.0f, processor.currentGainMultiplier(), 0.001f)

        val format16 = AudioProcessor.AudioFormat(44100, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format16)
        processor.setVolumePercent(100)
        processor.flush()
        assertFalse(processor.isActive())

        processor.setVolumePercent(200)
        processor.flush()
        assertTrue(processor.isActive())
        assertEquals(2.5f, processor.currentGainMultiplier(), 0.001f)

        // Quiet sample (4000 -> ~10000 after 2.5x) & hot peak (28000 -> soft-limited cleanly inside [-32767, 32767])
        val pcm16In = ByteBuffer.allocate(6).order(ByteOrder.nativeOrder()).apply {
            putShort(4000)
            putShort(28000)
            putShort(-28000)
            flip()
        }
        processor.queueInput(pcm16In)
        val pcm16Out = processor.output.order(ByteOrder.nativeOrder())
        assertEquals(6, pcm16Out.remaining())
        val sQuiet = pcm16Out.short.toInt()
        val sPosPeak = pcm16Out.short.toInt()
        val sNegPeak = pcm16Out.short.toInt()
        assertTrue("Quiet sample should amplify ~2.5x: was $sQuiet", sQuiet in 9500..10500)
        assertTrue("Positive peak must soft-limit below clip: was $sPosPeak", sPosPeak in 24000..32767)
        assertTrue("Negative peak must soft-limit without sign wraparound: was $sNegPeak", sNegPeak in -32767..-24000)

        // Float PCM encoding test
        val formatFloat = AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT)
        processor.configure(formatFloat)
        processor.setVolumePercent(200)
        processor.flush()
        val floatIn = ByteBuffer.allocate(8).order(ByteOrder.nativeOrder()).apply {
            putFloat(0.10f)
            putFloat(0.95f)
            flip()
        }
        processor.queueInput(floatIn)
        val floatOut = processor.output.order(ByteOrder.nativeOrder())
        val fQuiet = floatOut.float
        val fPeak = floatOut.float
        assertEquals(0.25f, fQuiet, 0.01f)
        assertTrue("Float peak must stay in (0.85, 1.0]: was $fPeak", fPeak in 0.85f..1.0f)
    }

    @Test
    fun githubVersionAndFallbackParsersWorkCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.2.0", "1.1"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v2.0", "1.9.9"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.2", "1.2"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.1.0", "1.2"))

        assertEquals(
            "v1.2.0",
            GitHubUpdateChecker.parseTagFromRedirectUrl("https://github.com/owner/repo/releases/tag/v1.2.0")
        )
        assertEquals(
            "https://github.com/owner/repo/releases/download/v1.2.0/zing-player-release.apk",
            GitHubUpdateChecker.parseApkUrlFromExpandedAssets(
                """<a href="/owner/repo/releases/download/v1.2.0/zing-player-release.apk">APK</a>""",
                "owner/repo"
            )
        )
        assertEquals(
            "v1.3.0",
            GitHubUpdateChecker.parseLatestTagFromAtom(
                """<feed><entry><link href="https://github.com/owner/repo/releases/tag/v1.3.0"/></entry></feed>"""
            )
        )
    }

    @Test
    fun downloadProgressFormattingWorks() {
        assertEquals("1 KB", VideoDownloadManager.formatBytes(512L))
        assertEquals("500 KB", VideoDownloadManager.formatBytes(500L * 1024L))
        assertEquals("14.8 MB", VideoDownloadManager.formatBytes((14.8 * 1024.0 * 1024.0).toLong()))
        assertEquals("2.4 MB/s", VideoDownloadManager.formatSpeed((2.4 * 1024.0 * 1024.0).toLong()))

        val summary = VideoDownloadManager.formatProgressSummary(
            qualityLabel = "720p",
            info = DownloadProgressInfo(
                percent = 45,
                downloadedBytes = (6.2 * 1024.0 * 1024.0).toLong(),
                totalBytes = (14.8 * 1024.0 * 1024.0).toLong(),
                speedBytesPerSec = (2.1 * 1024.0 * 1024.0).toLong()
            )
        )
        assertTrue(summary.contains("720p"))
        assertTrue(summary.contains("45%"))
        assertTrue(summary.contains("6.2 MB / 14.8 MB"))
        assertTrue(summary.contains("2.1 MB/s"))
    }

    @Test
    fun normalizeHttpYouTubeUrlAndExtractIdWork() {
        assertEquals(
            "https://www.youtube.com/watch?v=LWMMdSk6_s0",
            VideoDownloadManager.normalizeYouTubeUrl("http://www.youtube.com/watch?v=LWMMdSk6_s0")
        )
        assertEquals(
            "LWMMdSk6_s0",
            VideoDownloadManager.extractYouTubeVideoId("http://www.youtube.com/watch?v=LWMMdSk6_s0")
        )
    }

    @Test
    fun buildInterleavedTrackScheduleMaintainsChronologicalOrderAcrossMultiHourCounts() {
        VideoDownloadManager.clearInternalCachesForTest()
        // Simulate ~4-hour stream cadence: 3000 video samples (~33.3ms step) + 4700 audio samples (~21.3ms step)
        val videoPts = (0 until 3000).map { it * 33_333L }
        val audioPts = (0 until 4700).map { it * 21_333L }

        val schedule = VideoDownloadManager.buildInterleavedTrackSchedule(videoPts, audioPts)
        assertEquals(videoPts.size + audioPts.size, schedule.size)

        var prevPts = -1L
        var videoSwitches = 0
        var prevIsVideo: Boolean? = null
        for ((isVideo, pts) in schedule) {
            assertTrue("Timestamps must remain chronologically non-decreasing ($prevPts -> $pts)", pts >= prevPts)
            if (prevIsVideo != null && prevIsVideo != isVideo) {
                videoSwitches++
            }
            prevPts = pts
            prevIsVideo = isVideo
        }
        // Chronological interleaving must continually alternate between video and audio tracks
        assertTrue("Expected frequent track interleaving, got $videoSwitches switches", videoSwitches > 2500)
    }

    @Test
    fun realMp3EncoderProducesValidMpegLayer3StreamAndRoundTripDecodesSignal() {
        val sampleRate = 44100
        val channels = 2
        val totalFrames = sampleRate // 1.0 second of 440 Hz stereo audio
        val pcmSamples = ShortArray(totalFrames * channels)
        for (i in 0 until totalFrames) {
            val sample = (sin(2.0 * PI * 440.0 * i / sampleRate) * 18000.0).roundToInt().toShort()
            pcmSamples[i * 2] = sample
            pcmSamples[i * 2 + 1] = sample
        }

        val mp3Out = ByteArrayOutputStream()
        RealMp3Encoder(
            inSampleRate = sampleRate,
            channels = channels,
            bitrateKbps = 192,
            titleMetadata = "Test Tone 440"
        ).use { encoder ->
            encoder.encodeInterleavedPcm16(pcmSamples, pcmSamples.size, mp3Out)
            encoder.flush(mp3Out)
        }
        val mp3Bytes = mp3Out.toByteArray()
        assertTrue("Expected valid non-trivial MP3 output (> 12KB), got ${mp3Bytes.size}", mp3Bytes.size > 12_000)

        val tempMp3 = kotlin.io.path.createTempFile("real_lame_", ".mp3").toFile()
        try {
            tempMp3.writeBytes(mp3Bytes)
            val info = AudioToMp3Converter.inspectMp3File(tempMp3)
            assertTrue("Encoded output must validate as genuine MPEG Layer III frames", info.isValid)
            assertEquals(44100, info.sampleRate)
            assertEquals(192, info.bitrateKbps)

            // Round-trip decode with jump3r MPGLib decoder to verify real audio waveform recovery
            val mpg = MPGLib()
            val intf = Interface()
            val common = Common()
            val vbr = VBRTag()
            mpg.setModules(intf, common)
            intf.setModules(vbr, common)
            val str = mpg.hip_decode_init()
            assertNotNull(str)
            try {
                // Skip ID3v2 header so MPGLib starts at MPEG sync frames
                val tagSize = if (mp3Bytes.size >= 10 &&
                    mp3Bytes[0] == 'I'.code.toByte() &&
                    mp3Bytes[1] == 'D'.code.toByte() &&
                    mp3Bytes[2] == '3'.code.toByte()
                ) {
                    10 + (((mp3Bytes[6].toInt() and 0x7F) shl 21) or
                        ((mp3Bytes[7].toInt() and 0x7F) shl 14) or
                        ((mp3Bytes[8].toInt() and 0x7F) shl 7) or
                        (mp3Bytes[9].toInt() and 0x7F))
                } else {
                    0
                }
                val leftOut = ShortArray(4096)
                val rightOut = ShortArray(4096)
                val mp3Data = MP3Data()
                var decodedSamples = 0
                var sumSquares = 0.0

                val frameChunk = ByteArray(1024)
                var pos = tagSize
                while (pos < mp3Bytes.size) {
                    val len = minOf(frameChunk.size, mp3Bytes.size - pos)
                    System.arraycopy(mp3Bytes, pos, frameChunk, 0, len)
                    pos += len
                    var outCount = mpg.hip_decode1_headers(str, frameChunk, len, leftOut, rightOut, mp3Data)
                    if (outCount > 0) {
                        for (s in 0 until outCount) {
                            val v = leftOut[s].toDouble()
                            sumSquares += v * v
                            decodedSamples++
                        }
                        while (true) {
                            outCount = mpg.hip_decode1_headers(str, frameChunk, 0, leftOut, rightOut, mp3Data)
                            if (outCount <= 0) break
                            for (s in 0 until outCount) {
                                val v = leftOut[s].toDouble()
                                sumSquares += v * v
                                decodedSamples++
                            }
                        }
                    }
                }
                val rms = if (decodedSamples > 0) sqrt(sumSquares / decodedSamples) else 0.0
                assertTrue("Expected > 30,000 decoded PCM samples from 1s MP3, got $decodedSamples", decodedSamples > 30_000)
                assertTrue("Expected strong audio waveform energy (RMS > 4000), got $rms", rms > 4000.0)
            } finally {
                mpg.hip_decode_exit(str)
            }
        } finally {
            tempMp3.delete()
        }
    }

    @Test
    fun audioToMp3ConverterConvertsRealWavAndRejectsBogusBytes() {
        val tempDir = kotlin.io.path.createTempDirectory("mp3_conv_unit_").toFile()
        try {
            val wavFile = File(tempDir, "sample.wav")
            val mp3Out = File(tempDir, "sample.mp3")
            writeSyntheticSineWav(wavFile, durationMs = 600)

            val ok = AudioToMp3Converter.convertFileToMp3(
                inputFile = wavFile,
                outputMp3File = mp3Out,
                title = "Unit WAV Song",
                bitrateKbps = 192
            )
            assertTrue("Expected WAV -> MP3 conversion to succeed", ok)
            val info = AudioToMp3Converter.inspectMp3File(mp3Out)
            assertTrue("Converted MP3 must pass Layer III inspection", info.isValid)

            // Reject non-MP3 MP4 bytes
            val fakeMp4 = File(tempDir, "fake_video.mp4").apply {
                writeBytes(byteArrayOf(0x00, 0x00, 0x00, 0x18, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte()) + ByteArray(512) { 0x11 })
            }
            assertFalse("Bogus MP4 header must never validate as MP3", AudioToMp3Converter.looksLikeValidMp3(fakeMp4))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    private fun writeSyntheticSineWav(dest: File, durationMs: Int, sampleRate: Int = 44100, channels: Int = 2) {
        val frames = (sampleRate * durationMs) / 1000
        val dataBytes = frames * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + dataBytes)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16)
            putShort(1) // PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(sampleRate * channels * 2)
            putShort((channels * 2).toShort())
            putShort(16)
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(dataBytes)
        }.array()
        val body = ByteBuffer.allocate(dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until frames) {
            val s = (sin(2.0 * PI * 440.0 * i / sampleRate) * 16000.0).roundToInt().toShort()
            repeat(channels) { body.putShort(s) }
        }
        FileOutputStream(dest).use { out ->
            out.write(header)
            out.write(body.array())
        }
    }

    @Test
    fun zingTvAutoSensingAndScheduleSeparatesTvShowsDaily8PmMovieAndBreaks() {
        fun vid(
            id: String,
            title: String,
            folder: String,
            durSec: Long,
            relPath: String? = null
        ) = VideoItem(
            id = id,
            title = title,
            folderName = folder,
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "content://media/$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = true,
            hasKnownDuration = durSec > 0L,
            relativePath = relPath
        )

        val shortClip = vid("short1", "Funny Clip S01E01", "TV Shows", 45L)
        val tv1 = vid("tv1", "Pilot S01E01", "TV Shows", 1800L) // 30-min show -> 2 breaks (600, 1200) -> slot 2040s
        val tv2 = vid("tv2", "Deep Mystery Episode 2", "Downloads", 1920L) // 32-min show -> 3 breaks (480, 960, 1440) -> slot 2280s
        val tvCueShort = vid("tv3", "Mini Anime Ep 04", "Anime", 480L) // folder+ep cue -> 1 break (240)
        val movie1 = vid("m1", "Galaxy Odyssey", "Movies", 5400L) // 90-min movie -> 9 breaks -> slot 6480s

        assertNull("Short <60s clips must be excluded from Zing TV", ZingTvScheduler.classifyChannelContent(shortClip))
        assertEquals(ZingTvContentType.TV_SHOW, ZingTvScheduler.classifyChannelContent(tv1))
        assertEquals(ZingTvContentType.TV_SHOW, ZingTvScheduler.classifyChannelContent(tv2))
        assertEquals(ZingTvContentType.TV_SHOW, ZingTvScheduler.classifyChannelContent(tvCueShort))
        assertEquals(ZingTvContentType.MOVIE, ZingTvScheduler.classifyChannelContent(movie1))

        // Verify break counts (~2-3 breaks per ~30-min show, proportional for 90-min movie)
        assertEquals(listOf(600L, 1200L), ZingTvScheduler.computeBreakPointsSec(1800L))
        assertEquals(listOf(480L, 960L, 1440L), ZingTvScheduler.computeBreakPointsSec(1920L))
        assertEquals(9, ZingTvScheduler.computeBreakPointsSec(5400L).size)

        val lib = ZingTvScheduler.extractChannelLibrary(listOf(shortClip, tv1, tv2, movie1))
        assertEquals(listOf("tv2", "tv1"), lib.tvShows.map { it.id }) // sorted by title
        assertEquals(listOf("m1"), lib.movies.map { it.id })

        val tz = TimeZone.getTimeZone("UTC")
        fun utcAt(hour: Int, minute: Int = 0, second: Int = 0, day: Int = 11): Long {
            return Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, day, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        // 1. Daytime (14:00:00) broadcasts ONLY TV shows, never movies
        val daySnap = ZingTvScheduler.resolveAt(utcAt(14, 0, 0), lib, tz)
        assertTrue(daySnap is ZingTvBroadcastSnapshot.Playing || daySnap is ZingTvBroadcastSnapshot.CommercialBreak)
        assertFalse("Daytime schedule must never enter movie slot", daySnap.isMovieSlot)
        val dayProg = when (daySnap) {
            is ZingTvBroadcastSnapshot.Playing -> daySnap.program
            is ZingTvBroadcastSnapshot.CommercialBreak -> daySnap.program
            else -> error("Unexpected empty state")
        }
        assertTrue(dayProg.id == "tv1" || dayProg.id == "tv2")

        // 2. Just before 8:00 PM (19:59:59): still playing a TV show
        val preMovieSnap = ZingTvScheduler.resolveAt(utcAt(19, 59, 59), lib, tz)
        assertFalse(preMovieSnap.isMovieSlot)

        // 3. Exactly 8:00 PM (20:00:00): switches immediately to daily movie at 00:00
        val eightPmStart = ZingTvScheduler.resolveAt(utcAt(20, 0, 0), lib, tz)
        assertTrue(eightPmStart is ZingTvBroadcastSnapshot.Playing)
        eightPmStart as ZingTvBroadcastSnapshot.Playing
        assertTrue(eightPmStart.isMovieSlot)
        assertEquals("m1", eightPmStart.program.id)
        assertEquals(0L, eightPmStart.contentPositionMs)

        // 4. First commercial break in the 8:00 PM movie at 20:09:00 (540s in): 2-min countdown "02:00"
        val breakStart = ZingTvScheduler.resolveAt(utcAt(20, 9, 0), lib, tz)
        assertTrue(breakStart is ZingTvBroadcastSnapshot.CommercialBreak)
        breakStart as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals("m1", breakStart.program.id)
        assertEquals(540_000L, breakStart.pausedContentPositionMs)
        assertEquals(120_000L, breakStart.remainingBreakMs)
        assertEquals("02:00", ZingTvScheduler.formatBreakCountdown(breakStart.remainingBreakMs))

        // Mid-break at 20:10:00 -> "01:00"
        val breakMid = ZingTvScheduler.resolveAt(utcAt(20, 10, 0), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals("01:00", ZingTvScheduler.formatBreakCountdown(breakMid.remainingBreakMs))

        // Break finishes at 20:11:00 -> resumes EXACT paused movie timestamp (540_000ms)
        val resumeAfterBreak = ZingTvScheduler.resolveAt(utcAt(20, 11, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("m1", resumeAfterBreak.program.id)
        assertEquals(540_000L, resumeAfterBreak.contentPositionMs)

        // 5. Movie (5400s + 9*120s = 6480s) occupies clean 2-hour clock-aligned window (20:00–22:00):
        //    21:48:00–22:00:00 is the closing commercial interlude up to 22:00:00, then tv2 starts right on 22:00:00!
        val movieClosingBreak = ZingTvScheduler.resolveAt(utcAt(21, 48, 0), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertTrue(movieClosingBreak.isMovieSlot)
        assertTrue(movieClosingBreak.isClosingInterlude)
        assertEquals("12:00", ZingTvScheduler.formatBreakCountdown(movieClosingBreak.remainingBreakMs))

        val afterMovie = ZingTvScheduler.resolveAt(utcAt(22, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertFalse("Must return to TV show loop cleanly on the :00 boundary when 8 PM movie ends", afterMovie.isMovieSlot)
        assertEquals("tv2", afterMovie.program.id)
        assertEquals(0L, afterMovie.contentPositionMs)

        // 6. Real-time progression advances seamlessly from Show 1 (tv2 1h aligned slot 22:00–23:00) to Show 2 (tv1) at 23:00:00
        val secondShow = ZingTvScheduler.resolveAt(utcAt(23, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertFalse(secondShow.isMovieSlot)
        assertEquals("tv1", secondShow.program.id)
        assertEquals(0L, secondShow.contentPositionMs)

        // 7. Movies must NEVER air during daytime even if there are zero TV shows
        val moviesOnlyLib = ZingTvScheduler.extractChannelLibrary(listOf(movie1))
        val noTvDay = ZingTvScheduler.resolveAt(utcAt(15, 0, 0), moviesOnlyLib, tz)
        assertTrue(noTvDay is ZingTvBroadcastSnapshot.NoTvShows)
    }

    @Test
    fun zingKidsSchedulerSwitchesCartoonEveryThreeHoursAndBuildsNineItemScheduleBar() = runBlocking {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcAt(hour: Int, minute: Int = 0, second: Int = 0, day: Int = 11): Long {
            return Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, day, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun ep(id: String, title: String, durSec: Long) = VideoItem(
            id = id,
            title = title,
            folderName = "Cartoons",
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "https://www.youtube.com/watch?v=$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = false,
            hasKnownDuration = true,
            relativePath = "YouTube / Cartoons"
        )

        // 1. Verify exact 3-hour block alignment (00:00..03:00, 12:00..15:00, 15:00..18:00)
        val b13 = ZingKidsScheduler.blockBoundsAt(utcAt(13, 42, 15), tz)
        assertEquals(utcAt(12, 0, 0), b13.startEpochMs)
        assertEquals(utcAt(15, 0, 0), b13.endEpochMs)
        val bNext = ZingKidsScheduler.adjacentBlockBounds(utcAt(13, 42, 15), +1, tz)
        assertEquals(b13.blockIndex + 1L, bNext.blockIndex)
        assertEquals(utcAt(15, 0, 0), bNext.startEpochMs)
        assertEquals(utcAt(18, 0, 0), bNext.endEpochMs)
        val bPrev = ZingKidsScheduler.adjacentBlockBounds(utcAt(13, 42, 15), -1, tz)
        assertEquals(b13.blockIndex - 1L, bPrev.blockIndex)
        assertEquals(utcAt(9, 0, 0), bPrev.startEpochMs)
        assertEquals(utcAt(12, 0, 0), bPrev.endEpochMs)

        // 2. Fallback AI repository switches to a distinct cartoon series across every 3-hour block
        val aiRepo = FallbackZingKidsAiRepository()
        val planPrev = aiRepo.planThreeHourBlock(bPrev.blockIndex, emptyList())
        val planCurr = aiRepo.planThreeHourBlock(b13.blockIndex, listOf(planPrev.seriesName))
        val planNext = aiRepo.planThreeHourBlock(bNext.blockIndex, listOf(planPrev.seriesName, planCurr.seriesName))
        assertTrue(planCurr.seriesName != planPrev.seriesName)
        assertTrue(planNext.seriesName != planCurr.seriesName)
        assertTrue(planCurr.isAiPlaceholder)

        // 3. Build blocks with distinct 1200s (20-min) cartoon episodes
        val prevEpisodes = listOf(ep("p1", "${planPrev.seriesName} Ep 1", 1200L), ep("p2", "${planPrev.seriesName} Ep 2", 1200L))
        val currEpisodes = listOf(ep("c1", "${planCurr.seriesName} Ep 1", 1200L), ep("c2", "${planCurr.seriesName} Ep 2", 1200L))
        val nextEpisodes = listOf(ep("n1", "${planNext.seriesName} Ep 1", 1200L), ep("n2", "${planNext.seriesName} Ep 2", 1200L))
        val blocks = mapOf(
            bPrev.blockIndex to ZingKidsBlockSchedule(bPrev.blockIndex, bPrev.startEpochMs, bPrev.endEpochMs, planPrev.seriesName, prevEpisodes),
            b13.blockIndex to ZingKidsBlockSchedule(b13.blockIndex, b13.startEpochMs, b13.endEpochMs, planCurr.seriesName, currEpisodes),
            bNext.blockIndex to ZingKidsBlockSchedule(bNext.blockIndex, bNext.startEpochMs, bNext.endEpochMs, planNext.seriesName, nextEpisodes)
        )

        // At 12:00:00 -> Block 1 starts at Ep 1 contentPosition 0ms
        val startSnap = ZingKidsScheduler.resolveAt(utcAt(12, 0, 0), blocks, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("c1", startSnap.program.id)
        assertEquals(0L, startSnap.contentPositionMs)
        assertFalse(startSnap.isMovieSlot)

        // For 1200s show -> break point at 400s (12:06:40). Pre-break bumper active 10s prior (12:06:30)
        val preBreakSnap = ZingKidsScheduler.resolveAt(utcAt(12, 6, 30), blocks, tz) as ZingTvBroadcastSnapshot.Playing
        assertTrue(preBreakSnap.isPreBreakBumperActive)
        assertEquals(10_000L, preBreakSnap.msUntilNextBreak)

        // At 12:06:40 -> Commercial break begins cleanly
        val breakSnap = ZingKidsScheduler.resolveAt(utcAt(12, 6, 40), blocks, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals("c1", breakSnap.program.id)
        assertEquals(400_000L, breakSnap.pausedContentPositionMs)

        // At 15:00:00 -> Automatic 3-hour switch to next cartoon series!
        val nextBlockSnap = ZingKidsScheduler.resolveAt(utcAt(15, 0, 0), blocks, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("n1", nextBlockSnap.program.id)
        assertEquals(0L, nextBlockSnap.contentPositionMs)

        // 4. 9-item schedule bar at 14:50:00 (final 14:48..15:00 slot before block transition) spans 4 past + 1 LIVE + 4 upcoming seamlessly
        val guideNearBoundary = ZingKidsScheduler.buildNineItemScheduleBar(utcAt(14, 50, 0), blocks, tz)
        assertEquals(9, guideNearBoundary.size)
        assertEquals(4, guideNearBoundary.count { it.isPast })
        assertEquals(1, guideNearBoundary.count { it.isLiveNow })
        assertEquals(4, guideNearBoundary.count { !it.isPast && !it.isLiveNow })
        assertEquals("c2", guideNearBoundary.first { it.isLiveNow }.program.id)
        assertEquals("n1", guideNearBoundary.first { !it.isPast && !it.isLiveNow }.program.id)
    }

    @Test
    fun parseDurationClockToSecondsParsesValidClocks() {
        assertEquals(45L, VideoDownloadManager.parseDurationClockToSeconds("0:45"))
        assertEquals(1530L, VideoDownloadManager.parseDurationClockToSeconds("25:30"))
        assertEquals(3915L, VideoDownloadManager.parseDurationClockToSeconds("1:05:15"))
        assertEquals(0L, VideoDownloadManager.parseDurationClockToSeconds("LIVE"))
    }

    @Test
    fun zingTvClockAlignedHalfHourSlotsAlignShowsAndThreeHourMovies() {
        fun vid(id: String, title: String, folder: String, durSec: Long) = VideoItem(
            id = id,
            title = title,
            folderName = folder,
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "content://media/external/video/media/$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = true,
            hasKnownDuration = true
        )

        val show20 = vid("s20", "Alpha Show Ep 1", "TV Shows", 1200L) // 20 min + 2*2m = 24m -> 30m (:00 / :30)
        val show25 = vid("s25", "Beta Drama Ep 2", "TV Shows", 1500L)  // 25 min + 2*2m = 29m -> 30m (:00 / :30)
        val movie150 = vid("m150", "Epic Saga", "Movies", 9000L)       // 2h30m + capped breaks -> 3h00m (20:00–23:00)
        val movie175 = vid("m175", "Grand Finale", "Movies", 10500L)   // 2h55m + 2*2m breaks -> 3h00m

        assertEquals(1_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(show20, ZingTvContentType.TV_SHOW))
        assertEquals(1_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(show25, ZingTvContentType.TV_SHOW))
        assertEquals(10_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(movie150, ZingTvContentType.MOVIE))
        assertEquals(10_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(movie175, ZingTvContentType.MOVIE))

        val tz = TimeZone.getTimeZone("UTC")
        fun utcAt(hour: Int, minute: Int = 0, second: Int = 0): Long {
            return Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 11, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val lib = ZingTvScheduler.extractChannelLibrary(listOf(show20, show25, movie150))
        // TV shows switch cleanly at 12:00:00, 12:30:00, 13:00:00
        val at1200 = ZingTvScheduler.resolveAt(utcAt(12, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s20", at1200.program.id)
        assertEquals(0L, at1200.contentPositionMs)

        // Inside show20's 2nd evenly-distributed break (12:18:20–12:23:20): totalBreaks == 2, 05:00 each
        val at1220 = ZingTvScheduler.resolveAt(utcAt(12, 20, 0), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals("s20", at1220.program.id)
        assertFalse(at1220.isClosingInterlude)
        assertEquals(2, at1220.breakNumber)
        assertEquals(2, at1220.totalBreaksInProgram)
        assertEquals(300_000L, at1220.totalBreakDurationMs)
        assertEquals("03:20", ZingTvScheduler.formatBreakCountdown(at1220.remainingBreakMs))

        // Final part of show20 (12:23:20–12:30:00) plays cleanly up to 12:30:00 with NO 3rd closing break
        val at1225 = ZingTvScheduler.resolveAt(utcAt(12, 25, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s20", at1225.program.id)
        assertNull(at1225.msUntilNextBreak)
        assertFalse(at1225.isPreBreakBumperActive)
        assertEquals(2, at1225.totalBreaksInProgram)
        assertEquals(900_000L, at1225.contentPositionMs)

        val at1230 = ZingTvScheduler.resolveAt(utcAt(12, 30, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s25", at1230.program.id)
        assertEquals(0L, at1230.contentPositionMs)

        val at1300 = ZingTvScheduler.resolveAt(utcAt(13, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s20", at1300.program.id)

        // Daily 8 PM 2.5-hour movie fits inside 20:00–23:00 and returns to TV show cleanly on 23:00:00
        val at2000 = ZingTvScheduler.resolveAt(utcAt(20, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("m150", at2000.program.id)
        assertTrue(at2000.isMovieSlot)

        val at2300 = ZingTvScheduler.resolveAt(utcAt(23, 0, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertFalse(at2300.isMovieSlot)
        assertEquals("s20", at2300.program.id)
    }

    @Test
    fun zingTvBreakPromoCampaignRoundTripExpirationAndBreakTimerDeduction() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcDayHour(day: Int, hour: Int, minute: Int = 0, second: Int = 0): Long {
            return Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, day, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        val show = VideoItem(
            id = "show1",
            title = "Daily Show Ep 1",
            folderName = "TV Shows",
            isRecent = true,
            durationSec = 1200L, // breaks at 400s and 800s -> 1st break starts 12:06:40
            durationText = "20:00",
            aspectHintPortrait = false,
            mediaUrl = "content://media/external/video/media/show1",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = "Daily Show Ep 1",
            isDeviceVideo = true,
            hasKnownDuration = true
        )
        val promo = VideoItem(
            id = "promo_ad_1",
            title = "Holiday Movie Promo",
            folderName = "Promos",
            isRecent = true,
            durationSec = 30L,
            durationText = "00:30",
            aspectHintPortrait = false,
            mediaUrl = "content://media/external/video/media/promo_ad_1",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = "Holiday Movie Promo",
            isDeviceVideo = true,
            hasKnownDuration = true
        )

        val startMs = utcDayHour(11, 12, 0, 0)
        val campaign = ZingTvBreakPromoCampaign(
            id = "camp_3d",
            video = promo,
            promoDurationMs = 30_000L,
            startedAtEpochMs = startMs,
            durationDays = 3,
            expiresAtEpochMs = startMs + 3L * ZingTvScheduler.DAY_MILLIS
        )

        // Campaign active during days 1..3, auto-expires at +3 days
        assertTrue(campaign.isActiveAt(startMs))
        assertTrue(campaign.isActiveAt(utcDayHour(13, 23, 59, 59)))
        assertFalse(campaign.isActiveAt(utcDayHour(14, 12, 0, 0)))

        val lib = ZingTvScheduler.extractChannelLibrary(listOf(show))
        val break1StartMs = utcDayHour(11, 12, 6, 40)

        // At 0:00 into the 5:00 distributed break -> Promo plays with background timer at 05:00
        val atBreak0 = ZingTvScheduler.resolveAt(
            nowEpochMs = break1StartMs,
            library = lib,
            timeZone = tz,
            activeBreakPromo = campaign
        ) as ZingTvBroadcastSnapshot.CommercialBreak
        assertTrue(atBreak0.isBreakPromoPlaying)
        assertEquals("promo_ad_1", atBreak0.activeBreakPromo?.id)
        assertEquals(0L, atBreak0.breakPromoPositionMs)
        assertEquals(300_000L, atBreak0.remainingBreakMs)

        // At 0:15 into break -> Promo continues at 15s; background timer is already at 04:45
        val atBreak15 = ZingTvScheduler.resolveAt(
            nowEpochMs = break1StartMs + 15_000L,
            library = lib,
            timeZone = tz,
            activeBreakPromo = campaign
        ) as ZingTvBroadcastSnapshot.CommercialBreak
        assertTrue(atBreak15.isBreakPromoPlaying)
        assertEquals(15_000L, atBreak15.breakPromoPositionMs)
        assertEquals(285_000L, atBreak15.remainingBreakMs)

        // At 0:30 into break -> Promo ended; bumper screen shows remaining 04:30 countdown!
        val atBreak30 = ZingTvScheduler.resolveAt(
            nowEpochMs = break1StartMs + 30_000L,
            library = lib,
            timeZone = tz,
            activeBreakPromo = campaign
        ) as ZingTvBroadcastSnapshot.CommercialBreak
        assertFalse(atBreak30.isBreakPromoPlaying)
        assertEquals(270_000L, atBreak30.remainingBreakMs)
        assertEquals("04:30", ZingTvScheduler.formatBreakCountdown(atBreak30.remainingBreakMs))

        // At 5:00 (break ends) -> Show resumes at exact paused timestamp (400_000ms)
        val afterBreak = ZingTvScheduler.resolveAt(
            nowEpochMs = break1StartMs + 300_000L,
            library = lib,
            timeZone = tz,
            activeBreakPromo = campaign
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("show1", afterBreak.program.id)
        assertEquals(400_000L, afterBreak.contentPositionMs)

        // After 3-day campaign expires -> break goes directly to countdown screen (no promo)
        val expiredBreakMs = utcDayHour(14, 12, 6, 40)
        val afterExpiry = ZingTvScheduler.resolveAt(
            nowEpochMs = expiredBreakMs,
            library = lib,
            timeZone = tz,
            activeBreakPromo = campaign
        ) as ZingTvBroadcastSnapshot.CommercialBreak
        assertFalse(afterExpiry.isBreakPromoPlaying)
        assertNull(afterExpiry.activeBreakPromo)
        assertEquals(300_000L, afterExpiry.remainingBreakMs)
    }

    @Test
    fun zingKidsCustomPlaylistLoopsContinuouslyAcrossCyclesAndGeneratesNineItemSchedule() {
        fun plVideo(id: String, title: String, durSec: Long) = VideoItem(
            id = id,
            title = title,
            folderName = "Kids Playlist",
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "https://www.youtube.com/watch?v=$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = false,
            hasKnownDuration = true
        )

        val v0 = plVideo("yt0", "Cartoon Ep 1", 600L) // 10 min uninterrupted slot
        val v1 = plVideo("yt1", "Cartoon Ep 2", 300L) // 5 min uninterrupted slot
        val v2 = plVideo("yt2", "Cartoon Ep 3", 180L) // 3 min uninterrupted slot

        val startEpoch = 1_765_454_400_000L // exact clean timestamp
        val schedule = ZingKidsPlaylistSchedule(
            playlistUrl = "https://youtube.com/playlist?list=PLYQMwpsfeIvh4KK31Esg2n1mrryzb9VSc",
            playlistId = "PLYQMwpsfeIvh4KK31Esg2n1mrryzb9VSc",
            playlistTitle = "Kids Marathon",
            updatedAtEpochMs = startEpoch,
            episodes = listOf(v0, v1, v2)
        )

        val d0 = ZingKidsScheduler.playlistSlotDurationMs(v0)
        val d1 = ZingKidsScheduler.playlistSlotDurationMs(v1)
        val d2 = ZingKidsScheduler.playlistSlotDurationMs(v2)
        assertEquals(600_000L, d0)
        assertEquals(300_000L, d1)
        assertEquals(180_000L, d2)

        val totalCycleMs = d0 + d1 + d2

        // Cycle 0 start -> Ep 1
        val snap0 = ZingKidsScheduler.resolveAt(startEpoch, emptyMap(), TimeZone.getTimeZone("UTC"), schedule)
            as ZingTvBroadcastSnapshot.Playing
        assertEquals("yt0", snap0.program.id)
        assertEquals("Cartoon Ep 2", snap0.upNextTitle)

        // End of Ep 3 (at totalCycleMs - 10s) -> Ep 3 playing with Up Next = Ep 1
        val snapEnd = ZingKidsScheduler.resolveAt(
            startEpoch + totalCycleMs - 10_000L,
            emptyMap(),
            TimeZone.getTimeZone("UTC"),
            schedule
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("yt2", snapEnd.program.id)
        assertEquals("Cartoon Ep 1", snapEnd.upNextTitle)

        // Immediately when Ep 3 finishes -> loops smoothly back to Ep 1 in cycle 1 & cycle 5!
        val snapCycle1 = ZingKidsScheduler.resolveAt(
            startEpoch + totalCycleMs,
            emptyMap(),
            TimeZone.getTimeZone("UTC"),
            schedule
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("yt0", snapCycle1.program.id)
        assertEquals(0L, snapCycle1.contentPositionMs)

        val snapCycle5 = ZingKidsScheduler.resolveAt(
            startEpoch + (5L * totalCycleMs) + d0 + 10_000L,
            emptyMap(),
            TimeZone.getTimeZone("UTC"),
            schedule
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("yt1", snapCycle5.program.id)
        assertEquals(10_000L, snapCycle5.contentPositionMs)

        // 9-item timetable has 4 past + 1 LIVE + 4 upcoming wrapped continuously
        val guide = ZingKidsScheduler.buildNineItemScheduleBar(
            nowEpochMs = startEpoch + totalCycleMs,
            blocksByIndex = emptyMap(),
            timeZone = TimeZone.getTimeZone("UTC"),
            customPlaylist = schedule
        )
        assertEquals(9, guide.size)
        assertEquals(4, guide.count { it.isPast })
        assertEquals(1, guide.count { it.isLiveNow })
        assertEquals(4, guide.count { !it.isPast && !it.isLiveNow })
        assertEquals("yt0", guide.first { it.isLiveNow }.program.id)
    }

    @Test
    fun zingKidsSingleWatchVideoLoopsContinuouslyAndPreservesAnchorAcrossEdits() {
        fun watchItem(id: String, title: String, durSec: Long) = VideoItem(
            id = id,
            title = title,
            folderName = "Zing Kids Links",
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "https://www.youtube.com/watch?v=$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = false,
            hasKnownDuration = true
        )

        val single = watchItem("single00001", "Solo Cartoon Watch", 120L)
        val startMs = 1_765_454_400_000L
        val singleSchedule = ZingKidsPlaylistSchedule(
            playlistUrl = single.mediaUrl,
            playlistId = "zing_kids_custom_watch_links",
            playlistTitle = "Zing Kids Links",
            updatedAtEpochMs = startMs,
            episodes = listOf(single)
        )

        val midCycle = ZingKidsScheduler.resolveAt(
            nowEpochMs = startMs + 45_000L,
            blocksByIndex = emptyMap(),
            timeZone = TimeZone.getTimeZone("UTC"),
            customPlaylist = singleSchedule
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("single00001", midCycle.program.id)
        assertEquals(45_000L, midCycle.contentPositionMs)
        assertEquals(0, midCycle.totalBreaksInProgram)
        assertNull(midCycle.msUntilNextBreak)
        assertFalse(midCycle.isPreBreakBumperActive)

        // Exact cycle boundary after 7 full loops -> cleanly resets to position 0
        val cycle7 = ZingKidsScheduler.resolveAt(
            nowEpochMs = startMs + (7L * 120_000L),
            blocksByIndex = emptyMap(),
            timeZone = TimeZone.getTimeZone("UTC"),
            customPlaylist = singleSchedule
        ) as ZingTvBroadcastSnapshot.Playing
        assertEquals("single00001", cycle7.program.id)
        assertEquals(0L, cycle7.contentPositionMs)

        // Adding a 2nd link while preserving elapsed playback offset of item #0
        val second = watchItem("second00002", "Second Watch", 180L)
        val editNowMs = startMs + 45_000L
        val anchoredForTwo = ZingKidsScheduler.computeAnchorEpochMsForSlotPosition(
            nowEpochMs = editNowMs,
            targetIndex = 0,
            elapsedInSlotMs = 45_000L,
            episodes = listOf(single, second)
        )
        val twoSchedule = singleSchedule.copy(
            updatedAtEpochMs = anchoredForTwo,
            episodes = listOf(single, second)
        )
        val resolvedSlot = ZingKidsScheduler.resolvePlaylistSlotAt(editNowMs, twoSchedule)
        assertNotNull(resolvedSlot)
        assertEquals(0, resolvedSlot!!.first)
        assertEquals("single00001", resolvedSlot.second.program.id)
        assertEquals(45_000L, editNowMs - resolvedSlot.second.startEpochMs)
    }

    @Test
    fun zingTvThirtyMinuteSlotsUseTwoDistributedBreaksAndTwelveSecondEndingTeaser() {
        val tz = TimeZone.getTimeZone("UTC")
        fun utcAt(hour: Int, minute: Int = 0, second: Int = 0): Long {
            return Calendar.getInstance(tz).apply {
                set(2026, Calendar.DECEMBER, 11, hour, minute, second)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }

        fun show(id: String, title: String, durSec: Long) = VideoItem(
            id = id,
            title = title,
            folderName = "TV Shows",
            isRecent = true,
            durationSec = durSec,
            durationText = formatDurationClock(durSec),
            aspectHintPortrait = false,
            mediaUrl = "content://media/external/video/media/$id",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
            fallbackCaption = title,
            isDeviceVideo = true,
            hasKnownDuration = true
        )

        // 25-min show (1500s) -> 5-min remaining -> 2 breaks of 2m30s (150s) each -> ends at 12:30:00
        // 27-min show (1620s) -> 3-min remaining -> 2 breaks of 1m30s (90s) each -> ends at 13:00:00
        val show25 = show("s25", "Evening Drama Ep 1", 1500L)
        val show27 = show("s27", "Midnight Mystery Ep 2", 1620L)
        assertEquals(1_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(show25, ZingTvContentType.TV_SHOW))
        assertEquals(1_800_000L, ZingTvScheduler.totalBroadcastSlotDurationMs(show27, ZingTvContentType.TV_SHOW))

        val lib = ZingTvScheduler.extractChannelLibrary(listOf(show25, show27))

        // Break #1 for show25 starts at 500s (12:08:20), lasts 2m30s (150s) until 12:10:50
        val b1Start = ZingTvScheduler.resolveAt(utcAt(12, 8, 20), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals(1, b1Start.breakNumber)
        assertEquals(2, b1Start.totalBreaksInProgram)
        assertEquals(150_000L, b1Start.totalBreakDurationMs)
        assertEquals("02:30", ZingTvScheduler.formatBreakCountdown(b1Start.remainingBreakMs))
        assertFalse(b1Start.isClosingInterlude)

        // Ending teaser is 12s (within 10–15s, never 60s) from near the climax/ending scene (~88%)
        assertTrue(b1Start.isEndingTeaserPlaying)
        assertEquals(12_000L, b1Start.endingTeaserDurationMs)
        assertEquals(1_320_000L, b1Start.endingTeaserStartMs)
        assertEquals(1_320_000L, b1Start.endingTeaserPositionMs)

        // At 11s into break -> still in 12s teaser; at 12s -> teaser ends cleanly while countdown stays synced
        val b1At11s = ZingTvScheduler.resolveAt(utcAt(12, 8, 31), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertTrue(b1At11s.isEndingTeaserPlaying)
        assertEquals(1_331_000L, b1At11s.endingTeaserPositionMs)

        val b1At12s = ZingTvScheduler.resolveAt(utcAt(12, 8, 32), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertFalse(b1At12s.isEndingTeaserPlaying)
        assertEquals("02:18", ZingTvScheduler.formatBreakCountdown(b1At12s.remainingBreakMs))

        // Break #2 starts at 500 + 150 + 500 = 1150s (12:19:10), lasts 2m30s until 12:21:40
        val b2Start = ZingTvScheduler.resolveAt(utcAt(12, 19, 10), lib, tz) as ZingTvBroadcastSnapshot.CommercialBreak
        assertEquals(2, b2Start.breakNumber)
        assertEquals(2, b2Start.totalBreaksInProgram)
        assertEquals("02:30", ZingTvScheduler.formatBreakCountdown(b2Start.remainingBreakMs))

        // At 12:29:59 -> final second of show25 Part 3 (1499s content, NO 3rd break); at 12:30:00 -> show27 starts
        val endOfShow25 = ZingTvScheduler.resolveAt(utcAt(12, 29, 59), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s25", endOfShow25.program.id)
        assertEquals(1_499_000L, endOfShow25.contentPositionMs)
        assertEquals(2, endOfShow25.totalBreaksInProgram)

        val nextSlotStart = ZingTvScheduler.resolveAt(utcAt(12, 30, 0), lib, tz) as ZingTvBroadcastSnapshot.Playing
        assertEquals("s27", nextSlotStart.program.id)
        assertEquals(0L, nextSlotStart.contentPositionMs)

        // Verify Break Promo plays FIRST during Break #1 (0..30s), then 12s Ending Teaser plays (30..42s), then countdown!
        val promoVideo = show("promo_1", "New Drama Promo", 30L)
        val campaign = ZingTvBreakPromoCampaign(
            id = "c1",
            video = promoVideo,
            promoDurationMs = 30_000L,
            startedAtEpochMs = utcAt(12, 0, 0),
            durationDays = 1,
            expiresAtEpochMs = utcAt(12, 0, 0) + ZingTvScheduler.DAY_MILLIS
        )
        val atPromoStart = ZingTvScheduler.resolveAt(utcAt(12, 8, 20), lib, tz, activeBreakPromo = campaign)
            as ZingTvBroadcastSnapshot.CommercialBreak
        assertTrue(atPromoStart.isBreakPromoPlaying)
        assertFalse(atPromoStart.isEndingTeaserPlaying)

        val atTeaserAfterPromo = ZingTvScheduler.resolveAt(utcAt(12, 8, 50), lib, tz, activeBreakPromo = campaign)
            as ZingTvBroadcastSnapshot.CommercialBreak
        assertFalse(atTeaserAfterPromo.isBreakPromoPlaying)
        assertTrue(atTeaserAfterPromo.isEndingTeaserPlaying)
        assertEquals("02:00", ZingTvScheduler.formatBreakCountdown(atTeaserAfterPromo.remainingBreakMs))

        val afterTeaser = ZingTvScheduler.resolveAt(utcAt(12, 9, 2), lib, tz, activeBreakPromo = campaign)
            as ZingTvBroadcastSnapshot.CommercialBreak
        assertFalse(afterTeaser.isBreakPromoPlaying)
        assertFalse(afterTeaser.isEndingTeaserPlaying)
        assertEquals("01:48", ZingTvScheduler.formatBreakCountdown(afterTeaser.remainingBreakMs))
    }

    @Test
    fun cornerWatermarkBlurShaderTargetsAllFourCornersWithoutDarkSpotsOrCenterQualityLoss() {
        // 1. All four external corner logo zones receive full smooth Gaussian blur (weight == 1.0f)
        assertEquals(1.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.05f, 0.05f), 0.001f)
        assertEquals(1.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.95f, 0.05f), 0.001f)
        assertEquals(1.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.05f, 0.95f), 0.001f)
        assertEquals(1.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.95f, 0.95f), 0.001f)

        // 2. Main viewing area, faces, and bottom-center subtitles pass through 1:1 untouched (weight == 0.0f)
        assertEquals(0.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.50f, 0.50f), 0.001f)
        assertEquals(0.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.50f, 0.35f), 0.001f)
        assertEquals(0.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.50f, 0.92f), 0.001f)
        assertEquals(0.0f, CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.04f, 0.50f), 0.001f)

        // 3. Feather boundary tapers smoothly between 0 and 1 without hard blocky edges
        val edgeWeight = CornerWatermarkBlurGlEffect.computeCornerBlurWeight(0.18f, 0.125f)
        assertTrue("Expected smooth feather weight inside (0, 1), was $edgeWeight", edgeWeight > 0.05f && edgeWeight < 0.95f)

        // 4. Shader preserves original pixel colors via pure clamped neighborhood sampling (no dark/black pigment blobs)
        val shader = CornerWatermarkBlurGlEffect.FRAGMENT_SHADER
        assertTrue(shader.contains("if (blurWeight <= 0.002)"))
        assertTrue(shader.contains("gl_FragColor = baseColor;"))
        assertTrue(shader.contains("clamp(uv, vec2(0.002, 0.002), vec2(0.998, 0.998))"))
        assertFalse(shader.contains("0x0A") || shader.contains("vec3(0.0"))
    }

    @Test
    fun ottAppManagerRegistersAryPlusAndTamashaWithZeroWebsiteLinksAndCleanFiltering() {
        val apps = com.example.ott.OttAppManager.APPS
        assertEquals(2, apps.size)
        assertEquals(listOf(com.example.ott.OttAppId.ARY_PLUS, com.example.ott.OttAppId.TAMASHA), apps.map { it.id })
        assertEquals("ARY Plus", com.example.ott.OttAppManager.specFor(com.example.ott.OttAppId.ARY_PLUS).title)
        assertEquals("Tamasha", com.example.ott.OttAppManager.specFor(com.example.ott.OttAppId.TAMASHA).title)

        // Strictly zero website links in app specs
        for (spec in apps) {
            assertTrue(spec.primaryPackageName.isNotBlank())
            assertTrue(spec.candidatePackageNames.isNotEmpty())
            assertFalse(spec.subtitle.contains("http", ignoreCase = true))
            assertFalse(spec.primaryPackageName.contains("http", ignoreCase = true))
        }

        // Route key parsing defaults safely
        assertEquals(com.example.ott.OttAppId.ARY_PLUS, com.example.ott.OttAppId.fromRouteKey("ary_plus"))
        assertEquals(com.example.ott.OttAppId.TAMASHA, com.example.ott.OttAppId.fromRouteKey("tamasha"))
        assertEquals(com.example.ott.OttAppId.ARY_PLUS, com.example.ott.OttAppId.fromRouteKey("unknown"))

        // Stream directory filtering isolates ARY Plus channels while keeping Tamasha general PK lineup
        val sampleStreams = listOf(
            com.example.data.M3u8ResolvedStream(streamUrl = "https://stream.test/ary_digital.m3u8", title = "ARY Digital HD", durationSec = 3600L, isLive = true, hasKnownDuration = false),
            com.example.data.M3u8ResolvedStream(streamUrl = "https://stream.test/ary_news.m3u8", title = "ARY News", durationSec = 3600L, isLive = true, hasKnownDuration = false),
            com.example.data.M3u8ResolvedStream(streamUrl = "https://stream.test/asports.m3u8", title = "A-Sports HD", durationSec = 3600L, isLive = true, hasKnownDuration = false),
            com.example.data.M3u8ResolvedStream(streamUrl = "https://stream.test/ptv_sports.m3u8", title = "PTV Sports", durationSec = 3600L, isLive = true, hasKnownDuration = false)
        )
        val aryFiltered = com.example.ott.OttAppManager.filterStreamsForApp(com.example.ott.OttAppId.ARY_PLUS, sampleStreams)
        assertEquals(listOf("ARY Digital HD", "ARY News", "A-Sports HD"), aryFiltered.map { it.title })
        val tamashaFiltered = com.example.ott.OttAppManager.filterStreamsForApp(com.example.ott.OttAppId.TAMASHA, sampleStreams)
        assertEquals(4, tamashaFiltered.size)

        // Custom stream conversion sets safe OTT folder & metadata
        val customAry = com.example.ott.OttAppManager.streamToVideoItem(
            appId = com.example.ott.OttAppId.ARY_PLUS,
            stream = com.example.data.M3u8ResolvedStream(streamUrl = "https://custom.test/ary.m3u8", title = "Custom ARY", durationSec = 3600L, isLive = true, hasKnownDuration = false),
            isCustom = true,
            index = 0
        )
        assertTrue(customAry.id.startsWith("ott_custom_ary_plus_"))
        assertEquals("ARY Plus", customAry.folderName)
        assertEquals("https://custom.test/ary.m3u8", customAry.mediaUrl)
    }
}

