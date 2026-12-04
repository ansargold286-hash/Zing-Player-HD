package com.example

import com.example.data.GitHubUpdateChecker
import com.example.model.AspectMode
import com.example.model.DefaultVideoCatalog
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
    fun defaultCatalogContainsExpectedVideos() {
        assertEquals(6, DefaultVideoCatalog.videos.size)
        assertTrue(DefaultVideoCatalog.videos.any { it.aspectHintPortrait })
        assertTrue(DefaultVideoCatalog.videos.any { !it.aspectHintPortrait })
    }

    @Test
    fun githubVersionComparisonWorksCorrectly() {
        assertTrue(GitHubUpdateChecker.isNewerVersion("1.2.0", "1.0"))
        assertTrue(GitHubUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("1.0.0", "1.0"))
        assertFalse(GitHubUpdateChecker.isNewerVersion("0.9.5", "1.0"))
    }
}
