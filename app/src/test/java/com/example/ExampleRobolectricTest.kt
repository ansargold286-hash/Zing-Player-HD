package com.example

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.example.data.VideoCacheRepository
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Zing Player", appName)
    }

    @Test
    fun `video cache repository persists and restores videos`() = runTest {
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
                isDeviceVideo = true
            )
        )

        VideoCacheRepository.saveCachedVideos(context, items)
        val restored = VideoCacheRepository.loadCachedVideos(context)
        assertEquals(items, restored)

        VideoCacheRepository.clearCache(context)
        assertTrue(VideoCacheRepository.loadCachedVideos(context).isEmpty())
    }
}
