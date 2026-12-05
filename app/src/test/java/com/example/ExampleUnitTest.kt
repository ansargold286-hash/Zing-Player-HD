package com.example

import com.example.data.GitHubUpdateChecker
import com.example.model.AspectMode
import com.example.model.BottomNavTab
import com.example.model.formatDurationClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun bottomNavigationTabsMatchExpectedOrder() {
        assertEquals(
            listOf("Home", "Videos", "Folders", "Settings"),
            BottomNavTab.entries.map { it.label }
        )
    }

    @Test
    fun githubVersionAndFallbackParsersWorkCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.2.0", "1.1"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("v2.0", "1.9.9"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.1.0", "1.1"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("0.9.5", "1.1"))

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
