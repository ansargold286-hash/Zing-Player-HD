package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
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
import com.example.data.CapturedYouTubeStream
import com.example.data.UserPreferencesRepository
import com.example.data.VideoCacheRepository
import com.example.data.VideoDownloadManager
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock
import com.example.ui.ZingPlayerViewModel
import com.example.ui.ZingUiState
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlayerScreen
import com.example.ui.screens.ShortsPlayerScreen
import com.example.ui.screens.YouTubeBrowserScreen
import com.example.ui.theme.ZingPlayerTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import java.io.File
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
        onOpenShortsClicked: () -> Unit = {},
        onOpenYouTubeClicked: () -> Unit = {}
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
                        viewModel.openShortsPlayer(restoreSavedVideoId = true)
                        onOpenShortsClicked()
                    },
                    onOpenHomeCategory = viewModel::openHomeCategory,
                    onCloseHomeCategory = viewModel::closeHomeCategory,
                    onOpenFolder = viewModel::openFolder,
                    onCloseFolder = viewModel::closeFolder,
                    onOpenSettings = viewModel::openSettingsDialog,
                    onCloseSettings = viewModel::closeSettingsDialog,
                    onOpenYouTube = onOpenYouTubeClicked,
                    onOpenDownloader = viewModel::openDownloaderDialog,
                    onCloseDownloader = viewModel::closeDownloaderDialog,
                    onOpenDownloads = viewModel::openDownloadsDialog,
                    onCloseDownloads = viewModel::closeDownloadsDialog,
                    onCancelDownload = viewModel::cancelActiveDownload,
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
            viewModel.disposeForTest()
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
            viewModel.disposeForTest()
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
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `shorts player replaces HD with Delete popup and auto scrolls without repeating`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val tempShortFile = File(app.cacheDir, "shorts_real_delete_ui_test.mp4").apply {
            writeBytes(byteArrayOf(0x01, 0x02, 0x03, 0x04))
        }
        val viewModel = ZingPlayerViewModel(app)
        try {
            val baseVideos = sampleVideos().toMutableList()
            baseVideos[0] = baseVideos[0].copy(mediaUrl = Uri.fromFile(tempShortFile).toString())
            viewModel.applyScannedVideosForTest(baseVideos)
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
                        onToggleVolumeBoost = viewModel::toggleHeadphoneMode,
                        onSetVolume = viewModel::setVolume,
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

            // Audio mute toggle, Speed cycle, Settings overlay + 200% Volume Boost toggle
            composeTestRule.onNodeWithTag("shorts_btn_audio").performClick()
            assertTrue(viewModel.uiState.value.shortsAudioMuted)
            composeTestRule.onNodeWithTag("shorts_btn_speed").performClick()
            assertEquals(1.25f, viewModel.uiState.value.playbackSpeed)

            composeTestRule.onNodeWithTag("shorts_settings_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_settings_overlay").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_volume_boost_toggle").performClick()
            composeTestRule.waitForIdle()
            assertEquals(200, viewModel.uiState.value.volumePercent)
            composeTestRule.onNodeWithTag("shorts_volume_boost_toggle").performClick()
            composeTestRule.waitForIdle()
            assertEquals(100, viewModel.uiState.value.volumePercent)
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

            // Back closes Shorts player cleanly, and returning resumes saved video & position
            viewModel.onSeekStarted()
            viewModel.onSeekPreview(18L)
            viewModel.onSeekFinished()
            assertEquals(18L, viewModel.playbackProgress.value.currentPositionSec)

            composeTestRule.onNodeWithTag("shorts_back_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(closed)
            assertFalse(viewModel.uiState.value.isShortsActive)

            // Returning via Shorts tab restores short1 at 18s
            viewModel.openShortsPlayer(restoreSavedVideoId = true)
            assertTrue(viewModel.uiState.value.isShortsActive)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(18L, viewModel.playbackProgress.value.currentPositionSec)

            // Swiping away to short2 and swiping back to short1 restarts short1 at 00:00
            viewModel.selectShortPage(1) // short2
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)
            viewModel.selectShortPage(0) // short1
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)
            assertEquals(0L, viewModel.playbackProgress.value.currentPositionSec)

            // Auto-scroll sequencing across all short videos without repeating, then looping
            viewModel.closeShortsPlayer()
            viewModel.openShortsPlayer(restoreSavedVideoId = false)
            assertEquals("short1", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(1, viewModel.uiState.value.shortsTargetPage)
            viewModel.selectShortPage(1)
            assertEquals("short2", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(2, viewModel.uiState.value.shortsTargetPage)
            viewModel.selectShortPage(2)
            assertEquals("short3", viewModel.uiState.value.currentVideo?.id)

            viewModel.handleShortVideoEnded()
            assertEquals(0, viewModel.uiState.value.shortsTargetPage)

            // Tap Delete -> OK on real short1 file -> moves to Trash (keeps disk file until Trash cleared)
            assertTrue(tempShortFile.exists())
            viewModel.selectShortPage(0)
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_btn_delete").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("shorts_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("shorts_delete_ok_button").performClick()
            composeTestRule.waitForIdle()

            assertFalse(viewModel.uiState.value.shortVideos.any { it.id == "short1" })
            assertTrue(viewModel.uiState.value.deletedVideos.any { it.id == "short1" })
            assertTrue("Initial Trash move must keep file on disk for recovery", tempShortFile.exists())

            // Clearing Trash physically deletes tempShortFile from disk
            viewModel.clearAllDeletedVideos()
            val deleteDeadlineNs = System.nanoTime() + 8_000_000_000L
            while (System.nanoTime() < deleteDeadlineNs) {
                composeTestRule.waitForIdle()
                if (!tempShortFile.exists() && viewModel.uiState.value.deletedVideos.isEmpty()) {
                    break
                }
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            composeTestRule.waitForIdle()
            assertFalse(tempShortFile.exists())

            viewModel.closeShortsPlayer()
        } finally {
            viewModel.disposeForTest()
            tempShortFile.delete()
        }
    }

    @Test
    fun `two-stage Trash keeps files recoverable until Clear Data permanently deletes them`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val cacheDir = app.cacheDir
        val tempShortFile = File(cacheDir, "real_short_delete_test.mp4").apply {
            writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03))
        }
        val tempMovieFile = File(cacheDir, "real_movie_delete_test.mp4").apply {
            writeBytes(byteArrayOf(0x04, 0x05, 0x06, 0x07))
        }
        val tempKeepFile = File(cacheDir, "real_keep_test.mp4").apply {
            writeBytes(byteArrayOf(0x08, 0x09, 0x0A))
        }

        val items = listOf(
            VideoItem(
                id = "real_s1",
                title = "Real Short Clip",
                folderName = "Camera",
                isRecent = true,
                durationSec = 25L,
                durationText = "00:25",
                aspectHintPortrait = true,
                mediaUrl = Uri.fromFile(tempShortFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Real Short Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "real_m1",
                title = "Real Movie Clip",
                folderName = "Movies",
                isRecent = true,
                durationSec = 5000L,
                durationText = "1:23:20",
                aspectHintPortrait = false,
                mediaUrl = Uri.fromFile(tempMovieFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Real Movie Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            ),
            VideoItem(
                id = "real_keep",
                title = "Keep Safe Clip",
                folderName = "Movies",
                isRecent = true,
                durationSec = 3600L,
                durationText = "1:00:00",
                aspectHintPortrait = false,
                mediaUrl = Uri.fromFile(tempKeepFile).toString(),
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "Keep Safe Clip",
                isDeviceVideo = true,
                hasKnownDuration = true
            )
        )

        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(items)
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Stage 0: Cancel preserves real_m1 in active library and on disk
            viewModel.toggleVideoSelection("real_m1")
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_confirm_dialog").assertIsDisplayed()
            composeTestRule.onNodeWithTag("home_delete_cancel_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(tempMovieFile.exists())

            // Stage 1: Confirming delete moves real_m1 into Trash Recovery (hidden from main list, file still on disk)
            assertTrue(viewModel.uiState.value.selectedVideoIds.contains("real_m1"))
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_ok_button").performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showDeleteSelectedDialog)
            assertFalse(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.deletedVideos.any { it.id == "real_m1" })
            assertTrue("Trash move must NOT delete file from disk yet", tempMovieFile.exists())

            // Open Trash from menu -> confirm item is displayed & Recover brings it back
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_videos_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("deleted_video_card_real_m1").assertIsDisplayed()

            composeTestRule.onNodeWithTag("deleted_recovery_all_button").performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.deletedVideos.isEmpty())
            assertTrue(tempMovieFile.exists())
            viewModel.closeDeletedVideosScreen()

            // Move real_m1 to Trash again -> Stage 2: Clear Data physically deletes file from disk
            viewModel.toggleVideoSelection("real_m1")
            viewModel.requestDeleteSelectedVideos()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("home_delete_ok_button").performClick()
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_clear_data_button").performClick()

            val movieDeleteDeadlineNs = System.nanoTime() + 8_000_000_000L
            while (System.nanoTime() < movieDeleteDeadlineNs) {
                composeTestRule.waitForIdle()
                if (!tempMovieFile.exists() && viewModel.uiState.value.deletedVideos.isEmpty()) {
                    break
                }
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            composeTestRule.waitForIdle()

            assertFalse(tempMovieFile.exists())
            assertTrue(tempKeepFile.exists())
            assertTrue(tempShortFile.exists())
            assertFalse(viewModel.uiState.value.videos.any { it.id == "real_m1" })
            assertTrue(viewModel.uiState.value.preferences.permanentlyRemovedIds.contains("real_m1"))
        } finally {
            viewModel.disposeForTest()
            tempShortFile.delete()
            tempMovieFile.delete()
            tempKeepFile.delete()
        }
    }

    @Test
    fun `top 3-dot YouTube menu opens in-app YouTube screen`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            var ytOpened = false
            mountHomeScreen(viewModel, onOpenYouTubeClicked = { ytOpened = true })
            composeTestRule.waitForIdle()

            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_youtube").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertTrue(ytOpened)
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `in-app YouTube keeps Search Menu Floating Download always visible and shows only inspected MP4 qualities`() {
        var capturedUrl: String? = null
        var capturedQuality: String? = null
        var capturedStreams: List<CapturedYouTubeStream>? = null
        var hostActivity: Activity? = null

        val realPlayerJsonOnly360And1080 = """
            {
              "videoDetails": { "videoId": "LWMMdSk6_s0", "title": "Full 4 Hour Documentary" },
              "streamingData": {
                "formats": [
                  {
                    "itag": 18,
                    "url": "https://cdn.example.com/prog360.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                    "height": 360,
                    "qualityLabel": "360p",
                    "contentLength": "310000000"
                  }
                ],
                "adaptiveFormats": [
                  {
                    "itag": 137,
                    "url": "https://cdn.example.com/avc1080.mp4",
                    "mimeType": "video/mp4; codecs=\"avc1.640028\"",
                    "height": 1080,
                    "qualityLabel": "1080p",
                    "contentLength": "900000000"
                  },
                  {
                    "itag": 140,
                    "url": "https://cdn.example.com/audio140.m4a",
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "contentLength": "120000000"
                  }
                ]
              }
            }
        """.trimIndent()

        fun findAct(ctx: Context): Activity? = when (ctx) {
            is Activity -> ctx
            is ContextWrapper -> findAct(ctx.baseContext)
            else -> null
        }

        composeTestRule.setContent {
            val ctx = LocalContext.current
            hostActivity = findAct(ctx)
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(),
                    onClose = {},
                    onStartYouTubeDownload = { url, q, _, _, streams ->
                        capturedUrl = url
                        capturedQuality = q
                        capturedStreams = streams
                    },
                    initialPageUrl = "https://m.youtube.com/watch?v=LWMMdSk6_s0",
                    initialVideoPlaying = true,
                    initialCapturedPlayerJson = realPlayerJsonOnly360And1080
                )
            }
        }
        composeTestRule.waitForIdle()

        val flagsWhilePlaying = hostActivity?.window?.attributes?.flags ?: 0
        assertTrue(
            "Expected FLAG_KEEP_SCREEN_ON while in-app YouTube video plays",
            (flagsWhilePlaying and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        )

        // Permanent top Search button, Three-Line Menu button, and Floating Download button are displayed
        composeTestRule.onNodeWithTag("youtube_browser_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_search_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("youtube_search_input").assertIsDisplayed().performTextInput("coding music")
        composeTestRule.onNodeWithTag("youtube_search_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_menu_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("youtube_menu_downloads").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_menu_trash").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_menu_refresh").performClick()
        composeTestRule.waitForIdle()

        // Tap Floating Download button -> displays ONLY genuinely detected MP4 qualities (360p & 1080p, NOT fake 480p)
        composeTestRule.onNodeWithTag("youtube_floating_download_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_quality_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Saves directly to Movies / Zinc Player HD YouTube Video").assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_quality_360p").assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_quality_1080p").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("yt_quality_480p").assertDoesNotExist()
        composeTestRule.onNodeWithTag("yt_confirm_download_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("https://m.youtube.com/results?search_query=coding+music", capturedUrl)
        assertEquals("1080p", capturedQuality)
        assertNotNull(capturedStreams)
    }

    @Test
    fun `in-app YouTube keeps floating Download visible even when paused or before video starts`() {
        composeTestRule.setContent {
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(),
                    onClose = {},
                    initialPageUrl = "https://m.youtube.com",
                    initialVideoPlaying = false
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_floating_download_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_search_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("youtube_menu_button").assertIsDisplayed()
    }

    @Test
    fun `completed downloads display Play Now and Open Folder buttons in YouTube and Downloader dialogs`() {
        var ytPlayNowClicked = false
        var ytOpenFolderClicked = false

        val sampleJson = """
            {
              "videoDetails": { "videoId": "dQw4w9WgXcQ", "title": "Sample YT Clip" },
              "streamingData": {
                "formats": [
                  { "itag": 22, "url": "https://cdn.example.com/prog720.mp4", "mimeType": "video/mp4; codecs=\"avc1.64001F, mp4a.40.2\"", "height": 720, "qualityLabel": "720p" }
                ]
              }
            }
        """.trimIndent()

        composeTestRule.setContent {
            ZingPlayerTheme {
                YouTubeBrowserScreen(
                    uiState = ZingUiState(
                        lastDownloadedTitle = "Sample_YT_Clip_720p.mp4",
                        lastDownloadedFolderName = VideoDownloadManager.YOUTUBE_PUBLIC_FOLDER_NAME,
                        lastDownloadedMediaUri = "content://media/external/video/media/991",
                        lastDownloadedSizeBytes = 15L * 1024L * 1024L
                    ),
                    onClose = {},
                    onPlayLastDownloaded = { ytPlayNowClicked = true },
                    onOpenLastDownloadedFolder = { ytOpenFolderClicked = true },
                    initialPageUrl = "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
                    initialVideoPlaying = true,
                    initialCapturedPlayerJson = sampleJson
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("youtube_floating_download_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("yt_download_completed_panel").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("yt_play_now_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(ytPlayNowClicked)

        composeTestRule.onNodeWithTag("youtube_floating_download_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("yt_open_folder_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertTrue(ytOpenFolderClicked)
    }

    @Test
    fun `top 3-line Downloads and Trash Recovery menus work and downloader rejects YouTube URLs`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        try {
            viewModel.applyScannedVideosForTest(sampleVideos())
            mountHomeScreen(viewModel)
            composeTestRule.waitForIdle()

            // Top 3-line Downloads menu opens downloads_screen (empty auto-remove state)
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_downloads").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("downloads_screen").assertIsDisplayed()
            composeTestRule.onNodeWithTag("downloads_empty_state").assertIsDisplayed()
            assertTrue(viewModel.uiState.value.showDownloadsDialog)
            composeTestRule.onNodeWithTag("downloads_close_button").performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.showDownloadsDialog)

            // Top 3-line Trash / Recovery opens deleted_videos_screen
            composeTestRule.onNodeWithTag("home_menu_button").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_deleted_videos").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("deleted_videos_screen").assertIsDisplayed()
            assertTrue(viewModel.uiState.value.showDeletedVideosScreen)
            viewModel.closeDeletedVideosScreen()
            composeTestRule.waitForIdle()

            // ViewModel 200% volume boost controls
            viewModel.setVolume(200)
            assertEquals(200, viewModel.uiState.value.volumePercent)
            assertTrue(viewModel.uiState.value.isHeadphoneMode)

            viewModel.toggleHeadphoneMode()
            assertEquals(100, viewModel.uiState.value.volumePercent)
            assertFalse(viewModel.uiState.value.isHeadphoneMode)

            viewModel.setSystemVolumeFraction(1.75f)
            assertEquals(175, viewModel.uiState.value.volumePercent)

            // Top Video Downloader rejects YouTube links & routes user to dedicated YouTube folder flow
            viewModel.startVideoDownload("https://m.youtube.com/watch?v=dQw4w9WgXcQ", "720p")
            val deadlineNs = System.nanoTime() + 4_000_000_000L
            while (System.nanoTime() < deadlineNs) {
                composeTestRule.waitForIdle()
                if (viewModel.uiState.value.downloaderErrorMessage != null) break
                composeTestRule.mainClock.advanceTimeBy(50L)
            }
            val err = viewModel.uiState.value.downloaderErrorMessage
            assertNotNull(err)
            assertTrue(err!!.contains("Zinc Player HD YouTube Video"))
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `player screen enables immersive fullscreen hides booster button clutter and clears wake lock on pause`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val viewModel = ZingPlayerViewModel(app)
        var hostActivity: Activity? = null

        fun findAct(ctx: Context): Activity? = when (ctx) {
            is Activity -> ctx
            is ContextWrapper -> findAct(ctx.baseContext)
            else -> null
        }

        try {
            val movie = sampleVideos().last()
            viewModel.applyScannedVideosForTest(sampleVideos())
            viewModel.openVideo(movie)

            composeTestRule.setContent {
                val ctx = LocalContext.current
                hostActivity = findAct(ctx)
                ZingPlayerTheme {
                    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                    PlayerScreen(
                        player = viewModel.exoPlayer,
                        uiState = uiState,
                        playbackProgressFlow = viewModel.playbackProgress,
                        onBack = viewModel::closeVideo,
                        onAppBackgrounded = viewModel::onPlayerBackgrounded,
                        onAppForegrounded = viewModel::onPlayerForegrounded,
                        onToggleControlsVisibility = viewModel::toggleControlsVisibility,
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onStepVideo = viewModel::stepVideo,
                        onSeekStart = viewModel::onSeekStarted,
                        onSeekPreview = viewModel::onSeekPreview,
                        onSeekFinish = viewModel::onSeekFinished,
                        onSeekBySeconds = viewModel::seekBySeconds,
                        onToggleLock = viewModel::toggleLock,
                        onCycleBrightness = viewModel::cycleBrightness,
                        onBrightnessPercentChanged = viewModel::setBrightnessPercent,
                        onToggleSubtitles = viewModel::toggleSubtitles,
                        onCycleSpeed = viewModel::cycleSpeed,
                        onLongPressSpeedBoost = viewModel::setTemporarySpeedBoost,
                        onCaptureFrame = { },
                        onToggleHeadphoneMode = viewModel::toggleHeadphoneMode,
                        onToggleAudioOnlyMode = viewModel::toggleAudioOnlyMode,
                        onToggleBackgroundPlay = viewModel::toggleBackgroundPlay,
                        onToggleRotationLock = viewModel::toggleRotationLock,
                        onCycleRepeatMode = viewModel::cycleRepeatMode,
                        onToggleQuickRowExpanded = viewModel::toggleQuickRowExpanded,
                        onCycleAspectMode = viewModel::cycleAspectMode,
                        onVolumeChange = viewModel::setVolume,
                        onReadSystemVolumeFraction = viewModel::readSystemVolumeFraction,
                        onSetSystemVolumeFraction = viewModel::setSystemVolumeFraction,
                        onToggleFavorite = { viewModel.toggleFavorite(movie.id) },
                        onRetryStream = { },
                        onShowToast = viewModel::showToast
                    )
                }
            }
            composeTestRule.waitForIdle()

            // On Robolectric synthetic content:// URI enters preview fallback mode cleanly; toggle play to verify active playback wake-lock
            if (viewModel.uiState.value.isPreviewFallbackMode && !viewModel.uiState.value.isPlaying) {
                viewModel.togglePlayPause()
                composeTestRule.waitForIdle()
            }
            val playingState = viewModel.uiState.value
            assertTrue(
                playingState.isPlaying ||
                    (playingState.isPlayWhenReady && !playingState.isPreviewFallbackMode && playingState.playbackErrorMessage == null)
            )
            val playingFlags = hostActivity?.window?.attributes?.flags ?: 0
            assertTrue(
                "Expected FLAG_KEEP_SCREEN_ON during active video playback",
                (playingFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
            )
            assertTrue(
                "Expected FLAG_FULLSCREEN to hide top status/notification bar during playback",
                (playingFlags and WindowManager.LayoutParams.FLAG_FULLSCREEN) != 0
            )

            // Playback screen must remain clean without on-screen volume booster buttons or indicators
            composeTestRule.onNodeWithTag("player_boost_indicator").assertDoesNotExist()
            composeTestRule.onNodeWithTag("quick_headphone").assertDoesNotExist()
            composeTestRule.onNodeWithTag("quick_volume_boost").assertDoesNotExist()

            // Toggle Screen Rotation Lock & quick_expand in quick-action row
            composeTestRule.onNodeWithTag("quick_rotation_lock").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertTrue(viewModel.uiState.value.isRotationLocked)

            composeTestRule.onNodeWithTag("quick_expand").performScrollTo().performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("quick_brightness").performScrollTo().assertIsDisplayed()
            composeTestRule.onNodeWithTag("quick_volume_boost").assertDoesNotExist()

            // Toggle Background / PiP Play from 3-dot menu and verify menu_volume_boost is absent
            composeTestRule.onNodeWithTag("player_more_menu").performClick()
            composeTestRule.waitForIdle()
            composeTestRule.onNodeWithTag("menu_volume_boost").assertDoesNotExist()
            composeTestRule.onNodeWithTag("menu_background_play").assertIsDisplayed().performClick()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isBackgroundPlayEnabled)

            // Pausing playback clears FLAG_KEEP_SCREEN_ON cleanly
            viewModel.togglePlayPause()
            composeTestRule.waitForIdle()
            assertFalse(viewModel.uiState.value.isPlayWhenReady)
            assertFalse(viewModel.uiState.value.isPlaying)
            val pausedFlags = hostActivity?.window?.attributes?.flags ?: 0
            assertEquals(0, pausedFlags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } finally {
            viewModel.disposeForTest()
        }
    }

    @Test
    fun `youtube InnerTube JSON and TikTok tikwm JSON parsers select requested quality streams`() {
        val playerJson = """
            {
              "videoDetails": { "title": "Nature Escape 4K" },
              "streamingData": {
                "formats": [
                  { "itag": 18, "url": "https://cdn.example.com/prog_360.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p" }
                ],
                "adaptiveFormats": [
                  { "itag": 137, "url": "https://cdn.example.com/vid_1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p" },
                  { "itag": 140, "url": "https://cdn.example.com/aud_128.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"" }
                ]
              }
            }
        """.trimIndent()

        val hd1080 = VideoDownloadManager.parseYouTubePlayerResponseJson(playerJson, "1080p")!!
        assertEquals("https://cdn.example.com/vid_1080.mp4", hd1080.primaryVideoUrl)
        assertEquals("https://cdn.example.com/aud_128.m4a", hd1080.adaptiveAudioUrl)
        assertEquals("https://cdn.example.com/prog_360.mp4", hd1080.fallbackProgressiveUrl)
        assertEquals("Nature Escape 4K", hd1080.titleHint)

        val sd360 = VideoDownloadManager.parseYouTubePlayerResponseJson(playerJson, "360p")!!
        assertEquals("https://cdn.example.com/prog_360.mp4", sd360.primaryVideoUrl)
        assertNull(sd360.adaptiveAudioUrl)

        val tikwmJson = """
            {
              "code": 0,
              "data": {
                "title": "Sunset Drift",
                "play": "/video/media/sd.mp4",
                "hdplay": "https://cdn.tiktok.example/hd_video.mp4"
              }
            }
        """.trimIndent()
        val tikHd = VideoDownloadManager.parseTikWmJsonResponse(tikwmJson, "720p")!!
        assertEquals("https://cdn.tiktok.example/hd_video.mp4", tikHd.primaryVideoUrl)
        assertEquals("Sunset Drift", tikHd.titleHint)

        val tikSd = VideoDownloadManager.parseTikWmJsonResponse(tikwmJson, "360p")!!
        assertEquals("https://www.tikwm.com/video/media/sd.mp4", tikSd.primaryVideoUrl)

        val longVideoJson = """
            {
              "videoDetails": { "videoId": "LWMMdSk6_s0", "title": "Long 4 Hour Lecture" },
              "streamingData": {
                "formats": [
                  { "itag": 18, "url": "https://cdn.example.com/prog360.mp4", "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"", "height": 360, "qualityLabel": "360p", "contentLength": "200000000" }
                ],
                "adaptiveFormats": [
                  { "itag": 399, "url": "https://cdn.example.com/av01_1080.mp4", "mimeType": "video/mp4; codecs=\"av01.0.08M.08\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "500000000" },
                  { "itag": 137, "url": "https://cdn.example.com/avc_1080.mp4", "mimeType": "video/mp4; codecs=\"avc1.640028\"", "height": 1080, "qualityLabel": "1080p", "contentLength": "750000000" },
                  { "itag": 136, "url": "https://cdn.example.com/avc_720.mp4", "mimeType": "video/mp4; codecs=\"avc1.4d401f\"", "height": 720, "qualityLabel": "720p", "contentLength": "400000000" },
                  { "itag": 244, "url": "https://cdn.example.com/vp9_480.webm", "mimeType": "video/webm; codecs=\"vp9\"", "height": 480, "qualityLabel": "480p", "contentLength": "250000000" },
                  { "itag": 140, "url": "https://cdn.example.com/audio.m4a", "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"", "contentLength": "100000000" }
                ]
              }
            }
        """.trimIndent()
        val qualities = VideoDownloadManager.parseAvailableYouTubeMp4Qualities(longVideoJson)
        assertEquals(listOf("360p", "720p", "1080p"), qualities.map { it.qualityLabel })
        assertEquals(200_000_000L, qualities[0].estimatedSizeBytes)
        assertEquals(500_000_000L, qualities[1].estimatedSizeBytes)
        assertEquals(850_000_000L, qualities[2].estimatedSizeBytes)
    }
}
