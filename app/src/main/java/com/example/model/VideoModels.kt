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
    SHORTS("Shorts"),
    VIDEOS("Videos"),
    FOLDERS("Folders")
}

enum class HomeVideoCategory(val label: String) {
    SHORT_VIDEOS("Short Videos"),
    TV_SHOWS("TV Shows"),
    MOVIES("Movies")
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

enum class SelectionClipboardMode {
    COPY,
    CUT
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
    val isDeviceVideo: Boolean = true,
    val hasKnownDuration: Boolean = durationSec > 0L,
    val relativePath: String? = null
)

/**
 * Automatic duration sensor classifying videos into the three Home categories:
 * - Short Videos: strictly under 1 minute (1..59 seconds)
 * - TV Shows: 15 minutes up to 30 minutes (900..1800 seconds)
 * - Movies: 1 hour or longer (3600+ seconds)
 */
fun classifyHomeVideoCategory(
    durationSec: Long,
    hasKnownDuration: Boolean = true
): HomeVideoCategory? {
    if (!hasKnownDuration || durationSec <= 0L) return null
    return when {
        durationSec < 60L -> HomeVideoCategory.SHORT_VIDEOS
        durationSec in 900L..1800L -> HomeVideoCategory.TV_SHOWS
        durationSec >= 3600L -> HomeVideoCategory.MOVIES
        else -> null
    }
}

data class ShortLoopStep(
    val nextIndex: Int,
    val updatedPlayedIds: Set<String>,
    val restartedCycle: Boolean
)

/**
 * Selects the next short video index without repeating any video already played in the current
 * cycle until every video in [videos] has been played, then clears the cycle and restarts at index 0.
 */
fun nextNonRepeatingShortIndex(
    videos: List<VideoItem>,
    currentIndex: Int,
    playedInCycleIds: Set<String>
): ShortLoopStep? {
    if (videos.isEmpty()) return null
    val safeIndex = currentIndex.coerceIn(0, videos.lastIndex)
    val playedSoFar = playedInCycleIds + videos[safeIndex].id

    if (videos.size == 1) {
        return ShortLoopStep(
            nextIndex = 0,
            updatedPlayedIds = emptySet(),
            restartedCycle = true
        )
    }

    for (offset in 1 until videos.size) {
        val candidateIndex = (safeIndex + offset) % videos.size
        if (videos[candidateIndex].id !in playedSoFar) {
            return ShortLoopStep(
                nextIndex = candidateIndex,
                updatedPlayedIds = playedSoFar,
                restartedCycle = false
            )
        }
    }

    // All videos in this cycle have played once -> restart loop cleanly from index 0
    return ShortLoopStep(
        nextIndex = 0,
        updatedPlayedIds = emptySet(),
        restartedCycle = true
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
