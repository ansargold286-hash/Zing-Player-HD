package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.UserPreferencesRepository
import com.example.data.VideoCacheRepository
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import com.example.ui.ZingPlayerViewModel
import com.example.ui.theme.ZingPlayerTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ZingViewModelPersistenceTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Before
    fun resetAppState() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            UserPreferencesRepository(context).clearAllPreferencesForTest()
            VideoCacheRepository.clearCache(context)
        }
    }

    private fun awaitCondition(
        timeoutMillis: Long = 8000L,
        failureDetails: () -> String = { "" },
        condition: () -> Boolean
    ) {
        val deadlineNs = System.nanoTime() + timeoutMillis * 1_000_000L
        while (System.nanoTime() < deadlineNs) {
            composeTestRule.waitForIdle()
            if (condition()) return
            composeTestRule.mainClock.advanceTimeBy(25L)
            Thread.sleep(10L)
        }
        composeTestRule.waitForIdle()
        assertTrue("Condition timed out after ${timeoutMillis}ms. ${failureDetails()}", condition())
    }

    private fun sampleVideos(): List<VideoItem> {
        fun item(
            id: String,
            title: String,
            folder: String,
            durationSec: Long,
            portrait: Boolean = false
        ): VideoItem {
            val uri = Uri.parse("content://media/external/video/media/$id")
            return VideoItem(
                id = id,
                title = title,
                folderName = folder,
                isRecent = true,
                durationSec = durationSec,
                durationText = formatDurationClock(durationSec),
                aspectHintPortrait = portrait,
                mediaUrl = uri.toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = title,
                isDeviceVideo = true,
                hasKnownDuration = durationSec > 0L
            )
        }

        return listOf(
            item("short1", "Morning Walk Clip", "Camera", 42L, portrait = true),
            item("short2", "Street Trick Shot", "Camera", 55L, portrait = true),
            item("short3", "Night Neon Loop", "Camera", 28L, portrait = true),
            item("movie1", "Interstellar Extended", "Movies", 5400L, portrait = false)
        )
    }

    @Test
    fun `shorts session persists across app backgrounding and cold ViewModel restart`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        composeTestRule.setContent { ZingPlayerTheme {} }

        val store1 = ViewModelStore()
        val viewModel1 = ViewModelProvider(
            store1,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[ZingPlayerViewModel::class.java]
        try {
            awaitCondition(
                timeoutMillis = 8000L,
                failureDetails = { "vm1 prefsLoaded=${viewModel1.uiState.value.prefsLoaded}" }
            ) { viewModel1.uiState.value.prefsLoaded }

            viewModel1.applyScannedVideosForTest(sampleVideos())
            viewModel1.openShortsPlayer(restoreSavedVideoId = false)
            viewModel1.selectShortPage(1) // short2
            viewModel1.onSeekStarted()
            viewModel1.onSeekPreview(21L)
            viewModel1.onSeekFinished()
            viewModel1.onPlayerBackgrounded(isInPip = false)

            awaitCondition(
                timeoutMillis = 8000L,
                failureDetails = {
                    val p = viewModel1.uiState.value.preferences
                    "isShorts=${p.lastActiveRouteIsShorts}, id=${p.lastShortVideoId}, posMs=${p.lastShortPositionMs}"
                }
            ) {
                viewModel1.uiState.value.preferences.lastActiveRouteIsShorts &&
                    viewModel1.uiState.value.preferences.lastShortVideoId == "short2" &&
                    viewModel1.uiState.value.preferences.lastShortPositionMs == 21_000L
            }
        } finally {
            store1.clear()
        }

        val store2 = ViewModelStore()
        val viewModel2 = ViewModelProvider(
            store2,
            ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[ZingPlayerViewModel::class.java]
        try {
            awaitCondition(
                timeoutMillis = 8000L,
                failureDetails = { "vm2 prefsLoaded=${viewModel2.uiState.value.prefsLoaded}" }
            ) { viewModel2.uiState.value.prefsLoaded }

            viewModel2.applyScannedVideosForTest(sampleVideos())
            assertTrue(viewModel2.uiState.value.shouldAutoRestoreShortsOnLaunch)
            viewModel2.openShortsPlayer(restoreSavedVideoId = true)
            assertEquals("short2", viewModel2.uiState.value.currentVideo?.id)
            assertEquals(21L, viewModel2.playbackProgress.value.currentPositionSec)
        } finally {
            store2.clear()
        }
    }
}
