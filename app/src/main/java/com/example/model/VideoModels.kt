package com.example.model

import android.net.Uri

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

enum class BottomNavTab(val label: String) {
    HOME("Home"),
    VIDEOS("Videos"),
    FOLDERS("Folders"),
    SETTINGS("Settings")
}

enum class MediaAccessState {
    NOT_GRANTED,
    GRANTED,
    DENIED
}

enum class ProceduralScene {
    GENERIC_VIDEO
}

sealed interface ThumbnailSource {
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
    val isDeviceVideo: Boolean = true
)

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
