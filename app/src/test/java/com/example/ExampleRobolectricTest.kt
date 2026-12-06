package com.example

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ApplicationProvider
import com.example.data.UserPreferencesRepository
import com.example.data.VideoCacheRepository
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import com.example.ui.ZingPlayerViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ShortsPlayerScreen
import com.example.ui.theme.ZingPlayerTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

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
            item("mid1", "Quick Editing Tutorial", "Camera", 300L, portrait = false),
            item("tv1", "Episode 04 Finale", "Downloads", 1320L, portrait = false),
            item("movie1", "Interstellar Extended", "Movies", 5400L, portrait = false)
        )
    }

    private fun mountHomeScreen(
        viewModel: ZingPlayerViewModel,
        onOpenShortsClicked: () -> Unit = {}
    ) {
        composeTestRule.setContent {
            ZingPlayerTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                HomeScreen(
                    uiState = uiState,
                    requiredPermission = viewModel.requiredVideoPermission(),
                    onMediaPermissionPromptLaunched = viewModel::onMediaPermissionPromptLaunched,
                    onMediaPermissionResult = viewModel::onMediaPermissionResult,
                    onSyncDeviceVideos = viewModel::syncDeviceVideosIfPermitted,
                    onRefreshVideos = {},
                    onCheckUpdatesIfDue = {},
                    onToggleSearch = viewModel::toggleSearch,
                    onSearchQueryChange = viewModel::updateSearchQuery,
                    onSelectBottomTab = viewModel::selectBottomTab,
                    onOpenShorts = {
                        viewModel.openShortsPlayer()
                        onOpenShortsClicked()
                    },
                    onOpenHomeCategory = viewModel::openHomeCategory,
                    onCloseHomeCategory = viewModel::closeHomeCategory,
                    onOpenFolder = viewModel::openFolder,
                    onCloseFolder = viewModel::closeFolder,
                    onOpenSettings = viewModel::openSettingsDialog,
                    onCloseSettings = viewModel::closeSettingsDialog,
                    onOpenDownloader = viewModel::openDownloaderDialog,
                    onCloseDownloader = viewModel::closeDownloaderDialog,
                    onStartVideoDownload = viewModel::startVideoDownload,
                    onConfirmResumePlayback = { viewModel.confirmResumePlayback() },
                    onCancelResumePlayback = { viewModel.cancelResumePlayback() },
                    onDismissResumePrompt = viewModel::dismissResumePrompt,
                    onOpenVideo = { viewModel.requestOpenVideo(it) },
                    onToggleFavorite = viewModel::toggleFavorite,
                    onSetDefaultAspect = viewModel::setDefaultAspectSetting,
                    onSetDefaultSpeed = viewModel::setDefaultSpeedSetting,
                    onSetAutoPlayNext = viewModel::setAutoPlayNextSetting,
                    onSetHwDecoder = viewModel::setHardwareDecoderSetting,
                    onSetSubtitlesDefault = viewModel::setSubtitlesDefaultSetting,
                    onSetGithubRepoSlug = viewModel::setGithubRepoSlug,
                    onSetAutoCheckUpdates = viewModel::setAutoCheckUpdates,
                    onCheckForUpdates = {},
                    onStartUpdateDownload = {},
                    onDismissUpdatePopup = viewModel::dismissUpdatePopup,
                    onShowToast = viewModel::showToast,
                    onToggleVideoSelection = viewModel::toggleVideoSelection,
                    onClearVideoSelection = viewModel::clearVideoSelection,
                    onRequestDeleteSelected = viewModel::requestDeleteSelectedVideos,
                    onConfirmDeleteSelected = viewModel::confirmDeleteSelectedVideos,
                    onCancelDeleteSelected = viewModel::cancelDeleteSelectedVideos,
                    onOpenDeletedVideos = viewModel::openDeletedVideosScreen,
                    onCloseDeletedVideos = viewModel::closeDeletedVideosScreen,
                    onToggleDeletedSearch = viewModel::toggleDeletedSearch,
                    onDeletedSearchQueryChange = viewModel::updateDeletedSearchQuery,
                    onToggleSingleDeletedSelection = viewModel::toggleSingleDeletedVideoSelection,
                    onClearSingleDeletedSelection = viewModel::clearSingleDeletedVideoSelection,
                    onRecoverSingleDeleted = viewModel::recoverSingleDeletedVideo,
                    onRecoverAllDeleted = viewModel::recoverAllDeletedVideos,
                    onPermanentlyRemoveSingleDeleted = viewModel::permanentlyRemoveSingleDeletedVideo,
                    onClearAllDeleted = viewModel::clearAllDeletedVideos
                )
            }
        }
    }

    @Test
    fun `read string from context and verify version 1_2`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Zing Player", appName)
        assertEquals("1.2", BuildConfig.VERSION_NAME)
        assertEquals(3, BuildConfig.VERSION_CODE)
    }

    @Test
    fun `video cache repository persists and restores videos including duration flag`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleUri = Uri.parse("content://media/external/video/media/42")
        val items = listOf(
            VideoItem(
                id = "ms_42",
                title = "Holiday Clip.mp4",
                folderName = "Camera",
                isRecent = true,
                durationSec = 95L,
                durationText = "01:35",
                aspectHintPortrait = true,
                mediaUrl = sampleUri.toString(),
                thumbnail = ThumbnailSource.LocalVideoUri(sampleUri),
                fallbackCaption = "Holiday Clip.mp4",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "ms_43",
                title = "Unindexed Clip.mp4",
                folderName = "Downloads",
                isRecent = false,
                durationSec = 0L,
                durationText = "00:00",
                aspectHintPortrait = false,
                mediaUrl = sampleUri.toString(),
                thumbnail = ThumbnailSource.LocalVideoUri(sampleUri),
                fallbackCaption = "Unindexed Clip.mp4",
                isDeviceVideo = true,
                hasKnownDuration = false
            )
        )

        VideoCacheRepository.saveCachedVideos(context, items)
        val restored = VideoCacheRepository.loadCachedVideos(context)
        assertEquals(items, restored)

        VideoCacheRepository.clearCache(context)
        assertTrue(VideoCacheRepository.loadCachedVideos(context).isEmpty())
    }

    @Test
    fun `home shows Home Shorts Videos Folders tabs category sliders and Category All vertical feed`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            var shortsTapped = false
            mountHomeScreen(viewModel, onOpenShortsClicked = { shortsTapped = true })
            composeTestRule.waitForIdle()

            // Bottom bar has Home, Shorts, Videos, Folders — never Settings
            composeTestRule.onNodeWithTag("bottom_nav_home").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_shorts").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_folders").assertIsDisplayed()
            composeTestRule.onNodeWithTag("bottom_nav_settings").assertDoesNotExist()
            composeTestRule.onNodeWithText("Settings").assertDoesNotExist()

            // Home removes "Recently Added" and "All Videos"
            composeTestRule.onNodeWithText("Recently Added").assertDoesNotExist()
            composeTestRule.onNodeWithText("All Videos").assertDoesNotExist()

            // Short Videos horizontal slider & title-only card
            composeTestRule.onNodeWithTag("home_category_short_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("category_all_short_videos").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_slider_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // 5-min intermediate video must not appear in Home sliders
            composeTestRule.onNodeWithText("Quick Editing Tutorial").assertDoesNotExist()

            // Tap Category "All" -> opens vertical up-and-down LargeFeedVideoCard view
            composeTestRule.onNodeWithTag("category_all_short_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("category_all_lazy_column").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithTag("category_all_lazy_column")
                .performScrollToNode(hasTestTag("video_card_short3"))
            composeTestRule.onNodeWithTag("video_card_short3").assertIsDisplayed()

            // Tap Back on Category "All" -> returns cleanly to Home sliders
            composeTestRule.onNodeWithTag("category_all_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_slider_row_short_videos").assertIsDisplayed()

            // Scroll horizontal slider cleanly to short2
            composeTestRule.onNodeWithTag("home_slider_row_short_videos")
                .performScrollToNode(hasTestTag("home_slider_card_short2"))
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_slider_card_short2").assertIsDisplayed()

            // Scroll Home LazyColumn down to TV Shows and Movies sliders smoothly
            composeTestRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_category_tv_shows"))
            composeTestRule.onNodeWithTag("home_slider_card_tv1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Episode 04 Finale").assertIsDisplayed()

            composeTestRule.onNodeWithTag("home_lazy_column")
                .performScrollToNode(hasTestTag("home_category_movies"))
            composeTestRule.onNodeWithTag("home_slider_card_movie1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Interstellar Extended").assertIsDisplayed()

            // Rapid vertical swipe up/down without hanging
            composeTestRule.onNodeWithTag("home_lazy_column").performTouchInput {
                swipeUp()
                swipeDown()
            }
            composeTestRule.waitForIdle()

            // Tapping Shorts opens Shorts player
            composeTestRule.onNodeWithTag("bottom_nav_shorts").performClick()
            composeTestRule.waitForIdle()
            assertTrue(shortsTapped)
            assertTrue(viewModel.uiState.value.isShortsActive)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            viewModel.closeShortsPlayer()
        } finally {
            viewModel.exoPlayer.release()
        }
    }

    @Test
    fun `folders tab shows only folders first and drills down into folder videos on tap`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Tap Folders bottom tab
            composeTestRule.onNodeWithTag("bottom_nav_folders").performClick()
            composeTestRule.waitForIdle()

            // Only folder cards visible, no flat video cards on root Folders screen
            composeTestRule.onNodeWithTag("folder_card_Camera").assertIsDisplayed()
            composeTestRule.onNodeWithTag("folder_card_Downloads").assertIsDisplayed()
            composeTestRule.onNodeWithTag("folder_card_Movies").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertDoesNotExist()
            composeTestRule.onNodeWithTag("video_card_tv1").assertDoesNotExist()

            // Tap Camera folder -> shows Camera videos vertically with large title-only cards
            composeTestRule.onNodeWithTag("folder_card_Camera").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // Scroll vertically inside opened folder
            composeTestRule.onNodeWithTag("folder_detail_lazy_column")
                .performScrollToNode(hasTestTag("video_card_mid1"))
            composeTestRule.onNodeWithTag("video_card_mid1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Quick Editing Tutorial").assertIsDisplayed()
            composeTestRule.onNodeWithText("05:00").assertDoesNotExist()
            composeTestRule.onNodeWithTag("video_card_tv1").assertDoesNotExist()

            // Tap back -> returns cleanly to Folders list
            composeTestRule.onNodeWithTag("folder_back_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("folder_card_Camera").assertIsDisplayed()
            composeTestRule.onNodeWithTag("video_card_short1").assertDoesNotExist()
        } finally {
            viewModel.exoPlayer.release()
        }
    }

    @Test
    fun `videos tab downloader modal and resume playback OK Cancel popup work smoothly`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            val items = sampleVideos()
            viewModel.applyScannedVideosForTest(items)
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Tap Videos bottom tab and confirm vertical large title-only cards appear
            composeTestRule.onNodeWithTag("bottom_nav_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_card_short1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Morning Walk Clip").assertIsDisplayed()
            composeTestRule.onNodeWithText("00:42").assertDoesNotExist()

            // Scroll vertical Videos feed down to movie card smoothly
            composeTestRule.onNodeWithTag("videos_lazy_column")
                .performScrollToNode(hasTestTag("video_card_movie1"))
            composeTestRule.onNodeWithTag("video_card_movie1").assertIsDisplayed()
            composeTestRule.onNodeWithText("Interstellar Extended").assertIsDisplayed()
            composeTestRule.onNodeWithText("1:30:00").assertDoesNotExist()

            // Open 16:9 movie, scrub to 45s, and close video -> persists mid-way resume position
            val movie = items.last()
            viewModel.openVideo(movie)
            assertNotNull(viewModel.uiState.value.currentVideo)
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(false, viewModel.uiState.value.detectedPortrait)

            viewModel.onSeekStarted()
            viewModel.onSeekPreview(45L)
            assertEquals(45L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.onSeekFinished()
            viewModel.closeVideo()
            assertNull(viewModel.uiState.value.currentVideo)
            assertFalse(viewModel.uiState.value.isPlaying)

            // Reopening mid-way movie shows Resume Playback popup with OK and Cancel
            composeTestRule.onNodeWithTag("video_card_movie1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("resume_playback_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_ok_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_cancel_button").assertIsDisplayed()

            // Clicking OK resumes at saved 45s position
            composeTestRule.onNodeWithTag("resume_ok_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(45L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.closeVideo()

            // Reopen again and click Cancel -> resets to 00:00
            composeTestRule.onNodeWithTag("video_card_movie1").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("resume_playback_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("resume_cancel_button").performClick()
            composeTestRule.waitForIdle()
            assertEquals("movie1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.closeVideo()

            // Open Video Downloader from 3-dot top menu, test quality chip & invalid URL validation
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_video_downloader").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_downloader_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloader_quality_720p").performClick()
            composeTestRule.onNodeWithTag("downloader_url_input").performTextInput("invalid-url")
            composeTestRule.onNodeWithTag("downloader_start_button").performClick()
            composeTestRule.waitForIdle()
            assertNotNull(viewModel.uiState.value.downloaderErrorMessage)
            composeTestRule.onNodeWithTag("downloader_error_text").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloader_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("video_downloader_dialog").assertDoesNotExist()

            // Open Settings via 3-dot top menu modal and close cleanly
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithText("Player Settings").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_modal_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("settings_close_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("settings_modal_overlay").assertDoesNotExist()
        } finally {
            viewModel.exoPlayer.release()
        }
    }

    @Test
    fun `shorts player replaces HD with Delete popup and auto scrolls without repeating`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openShortsPlayer()

            var closed = false
            composeTestRule.setContent {
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    ShortsPlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        playbackProgressFlow = viewModel.playbackProgress,
                        onBack = {
                            viewModel.closeShortsPlayer()
                            closed = true
                        },
                        onAppBackgrounded = viewModel::onPlayerBackgrounded,
                        onAppForegrounded = viewModel::onPlayerForegrounded,
                        onSelectShortPage = viewModel::selectShortPage,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekStart = viewModel::onSeekStarted,
                        onSeekPreview = viewModel::onSeekPreview,
                        onSeekFinish = viewModel::onSeekFinished,
                        onToggleAutoScroll = viewModel::toggleShortsAutoScroll,
                        onToggleAudio = viewModel::toggleShortsAudio,
                        onRequestDeleteShort = viewModel::requestDeleteShortVideo,
                        onConfirmDeleteShort = viewModel::confirmDeleteShortVideo,
                        onCancelDeleteShort = viewModel::cancelDeleteShortVideo,
                        onCycleSpeed = viewModel::cycleSpeed,
                        onShowToast = viewModel::showToast
                    )
                }
            }
            composeTestRule.waitForIdle()

            // Verify overlay UI elements: Trash Bucket Delete button replaces HD 1080p button
            composeTestRule.onNodeWithTag("shorts_player_root").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_back_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_title").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_settings_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_play_pause_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_auto_scroll").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_audio").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_hd").assertDoesNotExist()
            composeTestRule.onNodeWithTag("shorts_btn_delete").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_share").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_btn_speed").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_progress_bar").assertIsDisplayed()

            // Audio mute toggle, Speed cycle, Settings overlay
            composeTestRule.onNodeWithTag("shorts_btn_audio").performClick()
            assertTrue(viewModel.uiState.value.shortsAudioMuted)
            composeTestRule.onNodeWithTag("shorts_btn_speed").performClick()
            assertEquals(1.25f, viewModel.uiState.value.playbackSpeed)

            composeTestRule.onNodeWithTag("shorts_settings_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_settings_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_settings_close_button").performClick()
            composeTestRule.waitForIdle()

            // Tap Delete button -> opens Cancel/OK dialog and pauses playback
            composeTestRule.onNodeWithTag("shorts_btn_delete").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_cancel_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_ok_button").assertIsDisplayed()
            assertFalse(viewModel.uiState.value.isPlaying)

            // Tap Cancel -> preserves video intact
            composeTestRule.onNodeWithTag("shorts_delete_cancel_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertDoesNotExist()
            assertEquals(3, viewModel.uiState.value.shortVideos.size)
            assertTrue(viewModel.uiState.value.deletedVideos.isEmpty())

            // Tap Delete again -> tap OK -> moves short1 to Deleted Videos and advances to short2
            composeTestRule.onNodeWithTag("shorts_btn_delete").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_ok_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertDoesNotExist()
            assertEquals(listOf("short2", "short3"), viewModel.uiState.value.shortVideos.map { it.id })
            assertEquals(listOf("short1"), viewModel.uiState.value.deletedVideos.map { it.id })
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)

            // Swipe away & swipe back resets short video playback position cleanly to 00:00
            viewModel.onSeekStarted()
            viewModel.onSeekPreview(15L)
            viewModel.onSeekFinished()
            viewModel.selectShortPage(1) // swipe to short3
            assertEquals("short3", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.selectShortPage(0) // swipe back to short2 -> restarts from 00:00
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)

            // Auto-scroll sequencing across remaining short videos without repeating, then looping back to 0
            viewModel.handleShortVideoEnded()
            composeTestRule.waitForIdle()
            assertEquals("short3", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            composeTestRule.waitForIdle()
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)

            // Back closes Shorts player cleanly
            composeTestRule.onNodeWithTag("shorts_back_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(closed)
            assertFalse(viewModel.uiState.value.isShortsActive)
        } finally {
            viewModel.exoPlayer.release()
        }
    }

    @Test
    fun `long press selection delete and Deleted Videos recovery or permanent removal work end to end`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Switch to Videos tab and long-press a video card
            composeTestRule.onNodeWithTag("bottom_nav_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("videos_lazy_column")
                .performScrollToNode(hasTestTag("video_card_movie1"))
            composeTestRule.onNodeWithTag("video_card_movie1").performTouchInput { longClick() }
            composeTestRule.waitForIdle()

            // Top Trash Bucket icon appears next to Search
            composeTestRule.onNodeWithTag("top_delete_selected_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_search_button").assertIsDisplayed()

            // Tap Trash Bucket -> shows Cancel / OK confirmation popup
            composeTestRule.onNodeWithTag("top_delete_selected_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_delete_ok_button").performClick()
            composeTestRule.waitForIdle()

            // movie1 moved to Deleted Videos and hidden from Videos feed
            composeTestRule.onNodeWithTag("video_card_movie1").assertDoesNotExist()
            assertEquals(listOf("movie1"), viewModel.uiState.value.deletedVideos.map { it.id })

            // Open top 3-dot menu -> Deleted Videos
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("deleted_videos_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_clear_data_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_recovery_all_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_video_card_movie1").assertIsDisplayed()

            // Long-press single deleted video -> reveals "Remove Video" & "Recovery" next to Search
            composeTestRule.onNodeWithTag("deleted_video_card_movie1").performTouchInput { longClick() }
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_single_remove_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_single_recovery_button").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_search_button").assertIsDisplayed()

            // Recover single video -> disappears from Deleted Videos and returns to active Videos feed
            composeTestRule.onNodeWithTag("deleted_single_recovery_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.deletedVideos.isEmpty())
            assertTrue(viewModel.uiState.value.videos.any { it.id == "movie1" })

            // Close Deleted Videos, delete tv1 + mid1, then test Clear Data
            composeTestRule.onNodeWithTag("deleted_back_button").performClick()
            composeTestRule.waitForIdle()
            viewModel.toggleVideoSelection("tv1")
            viewModel.toggleVideoSelection("mid1")
            viewModel.requestDeleteSelectedVideos()
            viewModel.confirmDeleteSelectedVideos()
            assertEquals(2, viewModel.uiState.value.deletedVideos.size)

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_clear_data_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.deletedVideos.isEmpty())
            assertTrue(viewModel.uiState.value.preferences.permanentlyRemovedIds.containsAll(listOf("tv1", "mid1")))
        } finally {
            viewModel.exoPlayer.release()
        }
    }
}
