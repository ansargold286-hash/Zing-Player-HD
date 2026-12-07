package com.example

import com.example.data.GitHubUpdateChecker
import com.example.data.VideoDownloadManager
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.classifyHomeVideoCategory
import com.example.model.formatDurationClock
import com.example.model.nextNonRepeatingShortIndex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
