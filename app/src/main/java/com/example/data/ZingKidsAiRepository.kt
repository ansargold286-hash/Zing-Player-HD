package com.example.data

import android.content.Context
import com.example.model.ProceduralScene
import com.example.model.ThumbnailSource
import com.example.model.VideoItem
import com.example.model.formatDurationClock

data class CartoonShowSpec(
    val seriesName: String,
    val searchQueries: List<String>,
    val categoryBadge: String
)

data class ZingKidsBlockPlan(
    val blockIndex: Long,
    val seriesName: String,
    val searchQueries: List<String>,
    val isAiPlaceholder: Boolean,
    val curatorNotice: String
)

sealed interface ZingKidsEpisodeFetchResult {
    data class Success(
        val plan: ZingKidsBlockPlan,
        val episodes: List<VideoItem>
    ) : ZingKidsEpisodeFetchResult

    data class Error(
        val plan: ZingKidsBlockPlan,
        val message: String
    ) : ZingKidsEpisodeFetchResult
}

interface ZingKidsAiRepository {
    suspend fun planThreeHourBlock(
        blockIndex: Long,
        recentlyAiredSeries: List<String>
    ): ZingKidsBlockPlan
}

/**
 * Fallback curator used when Firebase AI Logic has not been enabled by the user.
 * Clearly labels its selection as a non-AI fallback rotation while keeping Zing Kids'
 * 3-hour single-cartoon block switching deterministic and automatic 24/7.
 */
class FallbackZingKidsAiRepository : ZingKidsAiRepository {

    companion object {
        const val PLACEHOLDER_NOTICE =
            "AI Cartoon Rotation (Sample Mode — enable Firebase AI for live Gemini curation)"

        val CARTOON_CATALOG: List<CartoonShowSpec> = listOf(
            CartoonShowSpec(
                seriesName = "Tom and Jerry",
                searchQueries = listOf(
                    "Tom and Jerry full episodes classic cartoon",
                    "Tom and Jerry cartoon compilation episodes"
                ),
                categoryBadge = "CLASSIC COMEDY"
            ),
            CartoonShowSpec(
                seriesName = "Oggy and the Cockroaches",
                searchQueries = listOf(
                    "Oggy and the Cockroaches full episodes cartoon",
                    "Oggy and the Cockroaches English episodes"
                ),
                categoryBadge = "SLAPSTICK"
            ),
            CartoonShowSpec(
                seriesName = "Mr Bean Animated Series",
                searchQueries = listOf(
                    "Mr Bean The Animated Series full episodes",
                    "Mr Bean cartoon episodes official"
                ),
                categoryBadge = "FAMILY COMEDY"
            ),
            CartoonShowSpec(
                seriesName = "Shaun the Sheep",
                searchQueries = listOf(
                    "Shaun the Sheep full episodes cartoon",
                    "Shaun the Sheep official episodes"
                ),
                categoryBadge = "ADVENTURE"
            ),
            CartoonShowSpec(
                seriesName = "Looney Tunes",
                searchQueries = listOf(
                    "Looney Tunes classic cartoon episodes",
                    "Bugs Bunny Daffy Duck cartoon episodes"
                ),
                categoryBadge = "CLASSIC TOONS"
            ),
            CartoonShowSpec(
                seriesName = "The Pink Panther",
                searchQueries = listOf(
                    "The Pink Panther classic cartoon episodes",
                    "Pink Panther show full episodes"
                ),
                categoryBadge = "RETRO CARTOON"
            ),
            CartoonShowSpec(
                seriesName = "Masha and the Bear",
                searchQueries = listOf(
                    "Masha and the Bear full episodes English cartoon",
                    "Masha and the Bear cartoon episodes"
                ),
                categoryBadge = "KIDS FAVORITE"
            ),
            CartoonShowSpec(
                seriesName = "Larva Cartoon",
                searchQueries = listOf(
                    "Larva cartoon full episodes compilation",
                    "Larva Tuba cartoon episodes"
                ),
                categoryBadge = "FUNNY SHORTS"
            )
        )
    }

    override suspend fun planThreeHourBlock(
        blockIndex: Long,
        recentlyAiredSeries: List<String>
    ): ZingKidsBlockPlan {
        val total = CARTOON_CATALOG.size
        val baseIdx = (((blockIndex % total) + total) % total).toInt()
        val recentSet = recentlyAiredSeries.map { it.lowercase().trim() }.toSet()

        var chosen = CARTOON_CATALOG[baseIdx]
        if (chosen.seriesName.lowercase().trim() in recentSet) {
            for (offset in 1 until total) {
                val candidate = CARTOON_CATALOG[(baseIdx + offset) % total]
                if (candidate.seriesName.lowercase().trim() !in recentSet) {
                    chosen = candidate
                    break
                }
            }
        }

        return ZingKidsBlockPlan(
            blockIndex = blockIndex,
            seriesName = chosen.seriesName,
            searchQueries = chosen.searchQueries,
            isAiPlaceholder = true,
            curatorNotice = PLACEHOLDER_NOTICE
        )
    }
}

interface ZingKidsEpisodeFetcher {
    suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan): ZingKidsEpisodeFetchResult
    suspend fun resolveStream(
        episode: VideoItem,
        forceFresh: Boolean = false
    ): ResolvedPlayableYouTubeStream?
}

class YouTubeZingKidsEpisodeFetcher(
    private val context: Context
) : ZingKidsEpisodeFetcher {

    override suspend fun fetchBlockEpisodes(plan: ZingKidsBlockPlan): ZingKidsEpisodeFetchResult {
        val collected = LinkedHashMap<String, YouTubeSearchEpisode>()
        var lastException: Throwable? = null

        for (query in plan.searchQueries) {
            val found = runCatching {
                VideoDownloadManager.searchYouTubeEpisodes(
                    query = query,
                    maxResults = 18,
                    minDurationSec = 120L,
                    maxDurationSec = 3600L
                )
            }.onFailure { lastException = it }.getOrDefault(emptyList())

            for (ep in found) {
                collected.putIfAbsent(ep.videoId, ep)
            }
            if (collected.size >= 12) break
        }

        if (collected.isEmpty()) {
            val reason = lastException?.localizedMessage?.takeIf { it.isNotBlank() }
                ?: "No playable YouTube episodes returned for ${plan.seriesName}. Check internet connection and retry."
            return ZingKidsEpisodeFetchResult.Error(plan = plan, message = reason)
        }

        val episodes = collected.values.map { ep ->
            VideoItem(
                id = "yt_kids_${ep.videoId}",
                title = ep.title,
                folderName = plan.seriesName,
                isRecent = true,
                durationSec = ep.durationSec,
                durationText = formatDurationClock(ep.durationSec),
                aspectHintPortrait = false,
                mediaUrl = ep.watchUrl,
                thumbnail = ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO),
                fallbackCaption = "${plan.seriesName} • ${ep.title}",
                isDeviceVideo = false,
                hasKnownDuration = ep.durationSec > 0L,
                relativePath = "YouTube / ${plan.seriesName}"
            )
        }

        return ZingKidsEpisodeFetchResult.Success(
            plan = plan,
            episodes = episodes
        )
    }

    override suspend fun resolveStream(
        episode: VideoItem,
        forceFresh: Boolean
    ): ResolvedPlayableYouTubeStream? {
        val videoId = VideoDownloadManager.extractYouTubeVideoId(episode.mediaUrl)
            ?: episode.id.removePrefix("yt_kids_").takeIf { it.matches(Regex("[A-Za-z0-9_-]{11}")) }
            ?: return null
        return VideoDownloadManager.resolvePlayableYouTubeStream(
            context = context,
            videoId = videoId,
            watchUrl = episode.mediaUrl,
            qualityLabel = "480p",
            titleHint = episode.title,
            forceFresh = forceFresh
        )
    }
}
