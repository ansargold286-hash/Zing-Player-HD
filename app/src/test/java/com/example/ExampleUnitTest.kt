package com.example

import com.example.data.GitHubUpdateChecker
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.HomeVideoCategory
import com.example.model.classifyHomeVideoCategory
import com.example.model.formatDurationClock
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
    fun bottomNavigationTabsContainOnlyHomeVideosFolders() {
        val labels = BottomNavTab.entries.map { it.label }
        assertEquals(listOf("Home", "Videos", "Folders"), labels)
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
