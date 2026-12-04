package com.example.model

import android.net.Uri
import androidx.annotation.DrawableRes
import com.example.R

enum class AspectMode(val label: String) {
    AUTO("Auto"),
    LANDSCAPE_16_9("16:9"),
    PORTRAIT_9_16("9:16"),
    FILL("Fill");

    fun next(): AspectMode {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class HomeCategory(val label: String) {
    HOME("Home"),
    VIDEOS("Videos"),
    FOLDERS("Folders"),
    MORE("More")
}

enum class BottomNavTab(val label: String) {
    HOME("Home"),
    PLAYLIST("Playlist"),
    FAVORITES("Favorites"),
    SETTINGS("Settings")
}

enum class MediaAccessState {
    NOT_GRANTED,
    GRANTED,
    DENIED
}

enum class ProceduralScene {
    BEACH,
    CAT,
    TRAVEL,
    GENERIC_STREAM
}

sealed interface ThumbnailSource {
    data class Drawable(@DrawableRes val resId: Int) : ThumbnailSource
    data class CanvasArt(val scene: ProceduralScene) : ThumbnailSource
    data class LocalVideoUri(val uri: Uri) : ThumbnailSource
}

data class VideoItem(
    val id: String,
    val title: String,
    val folderName: String,
    val isRecent: Boolean,
    val durationSec: Long,
    val durationText: String,
    val aspectHintPortrait: Boolean,
    val mediaUrl: String,
    val thumbnail: ThumbnailSource,
    val fallbackCaption: String,
    val isUserAdded: Boolean = false,
    val isDeviceVideo: Boolean = false
)

object DefaultVideoCatalog {
    const val DEFAULT_STREAM_URL =
        "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerBlazes.mp4"

    val videos: List<VideoItem> = listOf(
        VideoItem(
            id = "nature",
            title = "Nature.mp4",
            folderName = "4K Samples",
            isRecent = true,
            durationSec = 765L,
            durationText = "12:45",
            aspectHintPortrait = false,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            thumbnail = ThumbnailSource.Drawable(R.drawable.img_thumb_nature),
            fallbackCaption = "Nature.mp4 — 16:9 HD Landscape Playback"
        ),
        VideoItem(
            id = "dubai",
            title = "Dubai.mp4",
            folderName = "4K Samples",
            isRecent = true,
            durationSec = 1100L,
            durationText = "18:20",
            aspectHintPortrait = true,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerEscapes.mp4",
            thumbnail = ThumbnailSource.Drawable(R.drawable.img_thumb_dubai),
            fallbackCaption = "Dubai.mp4 — Auto Aspect Detection Active"
        ),
        VideoItem(
            id = "car",
            title = "Car.mp4",
            folderName = "4K Samples",
            isRecent = true,
            durationSec = 930L,
            durationText = "15:30",
            aspectHintPortrait = false,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerFun.mp4",
            thumbnail = ThumbnailSource.Drawable(R.drawable.img_thumb_car),
            fallbackCaption = "Car.mp4 — Smooth Hardware Playback"
        ),
        VideoItem(
            id = "beach",
            title = "Beach.mp4",
            folderName = "Travel Reels",
            isRecent = false,
            durationSec = 1215L,
            durationText = "20:15",
            aspectHintPortrait = false,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerJoy.mp4",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.BEACH),
            fallbackCaption = "Beach.mp4 — Tropical Shore HD"
        ),
        VideoItem(
            id = "cat",
            title = "Cat.mp4",
            folderName = "Clips & Shorts",
            isRecent = false,
            durationSec = 625L,
            durationText = "10:25",
            aspectHintPortrait = true,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/ForBiggerMeltdowns.mp4",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.CAT),
            fallbackCaption = "Cat.mp4 — Portrait / Auto Fit Ready"
        ),
        VideoItem(
            id = "travel",
            title = "Travel.mp4",
            folderName = "Travel Reels",
            isRecent = false,
            durationSec = 880L,
            durationText = "14:40",
            aspectHintPortrait = false,
            mediaUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4",
            thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.TRAVEL),
            fallbackCaption = "Travel.mp4 — Sunset Ridge HD"
        )
    )
}

fun formatDurationClock(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val mins = (safe % 3600L) / 60L
    val secs = safe % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, mins, secs)
    } else {
        "%02d:%02d".format(mins, secs)
    }
}
