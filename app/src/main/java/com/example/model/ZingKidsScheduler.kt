package com.example.model

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

data class ZingKidsBlockSchedule(
    val blockIndex: Long,
    val blockStartEpochMs: Long,
    val blockEndEpochMs: Long,
    val seriesName: String,
    val episodes: List<VideoItem>,
    val isAiPlaceholder: Boolean = true,
    val curatorNotice: String = ""
)

data class ZingKidsPlaylistSchedule(
    val playlistUrl: String,
    val playlistId: String,
    val playlistTitle: String,
    val updatedAtEpochMs: Long,
    val episodes: List<VideoItem>
)

object ZingKidsScheduler {

    const val BLOCK_DURATION_HOURS: Int = 3
    const val BLOCK_DURATION_MS: Long = BLOCK_DURATION_HOURS * 3_600_000L
    const val DEFAULT_PLAYLIST_VIDEO_DURATION_SEC: Long = 600L

    data class BlockBounds(
        val blockIndex: Long,
        val startEpochMs: Long,
        val endEpochMs: Long
    )

    fun blockBoundsAt(
        epochMs: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): BlockBounds {
        val startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMs
            val currentHour = get(Calendar.HOUR_OF_DAY)
            set(Calendar.HOUR_OF_DAY, (currentHour / BLOCK_DURATION_HOURS) * BLOCK_DURATION_HOURS)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = startCal.timeInMillis
        val endMs = (startCal.clone() as Calendar).apply {
            add(Calendar.HOUR_OF_DAY, BLOCK_DURATION_HOURS)
        }.timeInMillis

        val noonCal = (startCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val utcOffsetMs = timeZone.getOffset(noonCal.timeInMillis).toLong()
        val epochDay = Math.floorDiv(noonCal.timeInMillis + utcOffsetMs, 86_400_000L)
        val slotInDay = startCal.get(Calendar.HOUR_OF_DAY) / BLOCK_DURATION_HOURS
        val blockIndex = epochDay * (24L / BLOCK_DURATION_HOURS) + slotInDay.toLong()

        return BlockBounds(
            blockIndex = blockIndex,
            startEpochMs = startMs,
            endEpochMs = endMs
        )
    }

    fun adjacentBlockBounds(
        epochMs: Long,
        blockOffset: Int,
        timeZone: TimeZone = TimeZone.getDefault()
    ): BlockBounds {
        val base = blockBoundsAt(epochMs, timeZone)
        if (blockOffset == 0) return base
        val targetCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = base.startEpochMs
            add(Calendar.HOUR_OF_DAY, blockOffset * BLOCK_DURATION_HOURS)
            add(Calendar.MINUTE, 5) // safely inside the target block across any DST shift
        }
        return blockBoundsAt(targetCal.timeInMillis, timeZone)
    }

    private data class EpisodeWindowMatch(
        val window: ZingTvActiveWindow,
        val upNextTitle: String?
    )

    fun playlistSlotDurationMs(video: VideoItem): Long {
        val effectiveSec = if (video.durationSec > 0L) video.durationSec else DEFAULT_PLAYLIST_VIDEO_DURATION_SEC
        return (effectiveSec * 1_000L).coerceAtLeast(1_000L)
    }

    fun totalPlaylistCycleDurationMs(playlist: ZingKidsPlaylistSchedule): Long {
        if (playlist.episodes.isEmpty()) return 0L
        var total = 0L
        for (ep in playlist.episodes) {
            total += playlistSlotDurationMs(ep)
        }
        return total.coerceAtLeast(1_000L)
    }

    fun resolvePlaylistSlotAt(
        probeEpochMs: Long,
        playlist: ZingKidsPlaylistSchedule
    ): Pair<Int, ZingTvActiveWindow>? {
        if (playlist.episodes.isEmpty()) return null
        val anchorMs = playlist.updatedAtEpochMs - (playlist.updatedAtEpochMs % 1_000L)
        val slotDurations = playlist.episodes.map(::playlistSlotDurationMs)
        val cycleDurationMs = slotDurations.sum().coerceAtLeast(1_000L)

        val deltaFromAnchor = probeEpochMs - anchorMs
        val cycleIdx = Math.floorDiv(deltaFromAnchor, cycleDurationMs)
        val cycleStartMs = anchorMs + cycleIdx * cycleDurationMs

        var cursor = cycleStartMs
        for (idx in playlist.episodes.indices) {
            val ep = playlist.episodes[idx]
            val slotEnd = cursor + slotDurations[idx]
            if (probeEpochMs < slotEnd) {
                return idx to ZingTvActiveWindow(
                    startEpochMs = cursor,
                    endEpochMs = slotEnd,
                    program = ep,
                    contentType = ZingTvContentType.TV_SHOW,
                    isMovieSlot = false,
                    isCustomScheduled = false
                )
            }
            cursor = slotEnd
        }

        val firstEp = playlist.episodes.first()
        return 0 to ZingTvActiveWindow(
            startEpochMs = cycleStartMs,
            endEpochMs = cycleStartMs + slotDurations.first(),
            program = firstEp,
            contentType = ZingTvContentType.TV_SHOW,
            isMovieSlot = false,
            isCustomScheduled = false
        )
    }

    fun computeAnchorEpochMsForSlotPosition(
        nowEpochMs: Long,
        targetIndex: Int,
        elapsedInSlotMs: Long,
        episodes: List<VideoItem>
    ): Long {
        if (episodes.isEmpty()) return nowEpochMs
        val clampedIdx = targetIndex.coerceIn(0, episodes.lastIndex)
        var offsetBefore = 0L
        for (i in 0 until clampedIdx) {
            offsetBefore += playlistSlotDurationMs(episodes[i])
        }
        val slotDur = playlistSlotDurationMs(episodes[clampedIdx])
        val clampedElapsed = elapsedInSlotMs.coerceIn(0L, (slotDur - 1_000L).coerceAtLeast(0L))
        val rawAnchor = nowEpochMs - offsetBefore - clampedElapsed
        return rawAnchor - (rawAnchor % 1_000L)
    }

    private fun resolvePlaylistWindowAndNext(
        probeEpochMs: Long,
        playlist: ZingKidsPlaylistSchedule
    ): EpisodeWindowMatch? {
        val (idx, win) = resolvePlaylistSlotAt(probeEpochMs, playlist) ?: return null
        val upNext = playlist.episodes[(idx + 1) % playlist.episodes.size].title
        return EpisodeWindowMatch(window = win, upNextTitle = upNext)
    }

    private fun resolveEpisodeWindowWithinBlock(
        probeEpochMs: Long,
        block: ZingKidsBlockSchedule,
        nextBlockFirstEpisodeTitle: String?
    ): EpisodeWindowMatch? {
        if (block.episodes.isEmpty()) return null
        if (probeEpochMs < block.blockStartEpochMs || probeEpochMs >= block.blockEndEpochMs) return null

        val episodeSlots = block.episodes.map { ep ->
            ep to ZingTvScheduler.totalBroadcastSlotDurationMs(ep, ZingTvContentType.TV_SHOW).coerceAtLeast(1_000L)
        }
        var cursor = block.blockStartEpochMs
        var episodeIdx = 0

        // Walk forward from the start of the 3-hour block playing distinct episodes in order,
        // wrapping cleanly if the block outlasts the unique episode slate, and clamping at blockEndEpochMs.
        while (cursor < block.blockEndEpochMs) {
            val (episode, rawSlotDurMs) = episodeSlots[episodeIdx % episodeSlots.size]
            val slotEnd = minOf(cursor + rawSlotDurMs, block.blockEndEpochMs)
            if (probeEpochMs < slotEnd) {
                val upNextTitle = if (slotEnd >= block.blockEndEpochMs) {
                    nextBlockFirstEpisodeTitle ?: episodeSlots[(episodeIdx + 1) % episodeSlots.size].first.title
                } else {
                    episodeSlots[(episodeIdx + 1) % episodeSlots.size].first.title
                }
                return EpisodeWindowMatch(
                    window = ZingTvActiveWindow(
                        startEpochMs = cursor,
                        endEpochMs = slotEnd,
                        program = episode,
                        contentType = ZingTvContentType.TV_SHOW,
                        isMovieSlot = false,
                        isCustomScheduled = false
                    ),
                    upNextTitle = upNextTitle
                )
            }
            cursor = slotEnd
            episodeIdx += 1
        }
        return null
    }

    fun resolveActiveWindowAt(
        nowEpochMs: Long,
        blocksByIndex: Map<Long, ZingKidsBlockSchedule>,
        timeZone: TimeZone = TimeZone.getDefault(),
        customPlaylist: ZingKidsPlaylistSchedule? = null
    ): ZingTvActiveWindow? {
        if (customPlaylist != null && customPlaylist.episodes.isNotEmpty()) {
            return resolvePlaylistWindowAndNext(nowEpochMs, customPlaylist)?.window
        }
        val bounds = blockBoundsAt(nowEpochMs, timeZone)
        val block = blocksByIndex[bounds.blockIndex] ?: return null
        val nextFirstTitle = blocksByIndex[bounds.blockIndex + 1L]?.episodes?.firstOrNull()?.title
        return resolveEpisodeWindowWithinBlock(nowEpochMs, block, nextFirstTitle)?.window
    }

    fun resolveAt(
        nowEpochMs: Long,
        blocksByIndex: Map<Long, ZingKidsBlockSchedule>,
        timeZone: TimeZone = TimeZone.getDefault(),
        customPlaylist: ZingKidsPlaylistSchedule? = null,
        activeBreakPromo: ZingTvBreakPromoCampaign? = null
    ): ZingTvBroadcastSnapshot {
        val validPromo = activeBreakPromo?.takeIf { it.isActiveAt(nowEpochMs) }
        if (customPlaylist != null && customPlaylist.episodes.isNotEmpty()) {
            val match = resolvePlaylistWindowAndNext(nowEpochMs, customPlaylist)
                ?: return ZingTvBroadcastSnapshot.NoTvShows(isMovieSlot = false, moviesAvailableCount = 0)
            val slotDurMs = playlistSlotDurationMs(match.window.program)
            val posMs = (nowEpochMs - match.window.startEpochMs).coerceIn(0L, slotDurMs - 1L)
            return ZingTvBroadcastSnapshot.Playing(
                program = match.window.program,
                contentType = ZingTvContentType.TV_SHOW,
                isMovieSlot = false,
                contentPositionMs = posMs,
                contentDurationMs = slotDurMs,
                upNextTitle = match.upNextTitle,
                totalBreaksInProgram = 0,
                completedBreaksInProgram = 0,
                msUntilNextBreak = null,
                upcomingBreakIndex = null,
                isPreBreakBumperActive = false
            )
        }
        val bounds = blockBoundsAt(nowEpochMs, timeZone)
        val block = blocksByIndex[bounds.blockIndex]
        if (block == null || block.episodes.isEmpty()) {
            return ZingTvBroadcastSnapshot.NoTvShows(isMovieSlot = false, moviesAvailableCount = 0)
        }
        val nextFirstTitle = blocksByIndex[bounds.blockIndex + 1L]?.episodes?.firstOrNull()?.title
        val match = resolveEpisodeWindowWithinBlock(nowEpochMs, block, nextFirstTitle)
            ?: return ZingTvBroadcastSnapshot.NoTvShows(isMovieSlot = false, moviesAvailableCount = 0)

        return ZingTvScheduler.resolveSlotState(
            program = match.window.program,
            contentType = ZingTvContentType.TV_SHOW,
            isMovieSlot = false,
            elapsedInSlotMs = (nowEpochMs - match.window.startEpochMs).coerceAtLeast(0L),
            upNextTitle = match.upNextTitle,
            activeBreakPromo = validPromo
        )
    }

    /**
     * Builds the exact 9-item schedule bar (4 past + 1 LIVE + 4 upcoming) identical to Zing TV,
     * walking seamlessly across 3-hour cartoon block boundaries OR continuously looping custom playlist cycles.
     */
    fun buildNineItemScheduleBar(
        nowEpochMs: Long,
        blocksByIndex: Map<Long, ZingKidsBlockSchedule>,
        timeZone: TimeZone = TimeZone.getDefault(),
        customPlaylist: ZingKidsPlaylistSchedule? = null
    ): List<ZingTvGuideEntry> {
        val liveWindow = resolveActiveWindowAt(nowEpochMs, blocksByIndex, timeZone, customPlaylist) ?: return emptyList()
        val liveEntry = ZingTvGuideEntry(
            id = "kids_live_${liveWindow.startEpochMs}_${liveWindow.program.id}",
            program = liveWindow.program,
            contentType = ZingTvContentType.TV_SHOW,
            startEpochMs = liveWindow.startEpochMs,
            endEpochMs = liveWindow.endEpochMs,
            isPast = false,
            isLiveNow = true,
            isMovieSlot = false,
            isCustomScheduled = false
        )

        val pastReversed = ArrayList<ZingTvGuideEntry>(4)
        var cursorEnd = liveWindow.startEpochMs
        for (i in 0 until 4) {
            if (cursorEnd <= 1_000L) break
            val probe = (cursorEnd - 1_000L).coerceAtLeast(1_000L)
            val prev = resolveActiveWindowAt(probe, blocksByIndex, timeZone, customPlaylist) ?: break
            val clampedEnd = minOf(prev.endEpochMs, cursorEnd)
            val clampedStart = prev.startEpochMs.coerceAtMost(clampedEnd - 1_000L)
            if (clampedEnd <= clampedStart) break
            pastReversed.add(
                ZingTvGuideEntry(
                    id = "kids_past_${i}_${clampedStart}_${prev.program.id}",
                    program = prev.program,
                    contentType = ZingTvContentType.TV_SHOW,
                    startEpochMs = clampedStart,
                    endEpochMs = clampedEnd,
                    isPast = true,
                    isLiveNow = false,
                    isMovieSlot = false,
                    isCustomScheduled = false
                )
            )
            cursorEnd = clampedStart
        }

        val upcoming = ArrayList<ZingTvGuideEntry>(4)
        var cursorStart = liveWindow.endEpochMs
        for (i in 0 until 4) {
            val next = resolveActiveWindowAt(cursorStart, blocksByIndex, timeZone, customPlaylist) ?: break
            val clampedStart = maxOf(next.startEpochMs, cursorStart)
            val clampedEnd = maxOf(next.endEpochMs, clampedStart + 1_000L)
            upcoming.add(
                ZingTvGuideEntry(
                    id = "kids_next_${i}_${clampedStart}_${next.program.id}",
                    program = next.program,
                    contentType = ZingTvContentType.TV_SHOW,
                    startEpochMs = clampedStart,
                    endEpochMs = clampedEnd,
                    isPast = false,
                    isLiveNow = false,
                    isMovieSlot = false,
                    isCustomScheduled = false
                )
            )
            cursorStart = clampedEnd
        }

        return pastReversed.reversed() + liveEntry + upcoming
    }

    fun serializePlaylistSchedule(schedule: ZingKidsPlaylistSchedule?): String {
        if (schedule == null) return ""
        val episodesArr = JSONArray()
        for (ep in schedule.episodes) {
            episodesArr.put(
                JSONObject().apply {
                    put("id", ep.id)
                    put("title", ep.title)
                    put("folderName", ep.folderName)
                    put("isRecent", ep.isRecent)
                    put("durationSec", ep.durationSec)
                    put("durationText", ep.durationText)
                    put("aspectHintPortrait", ep.aspectHintPortrait)
                    put("mediaUrl", ep.mediaUrl)
                    put("fallbackCaption", ep.fallbackCaption)
                    put("isDeviceVideo", ep.isDeviceVideo)
                    put("hasKnownDuration", ep.hasKnownDuration)
                    put("relativePath", ep.relativePath ?: JSONObject.NULL)
                }
            )
        }
        return JSONObject().apply {
            put("playlistUrl", schedule.playlistUrl)
            put("playlistId", schedule.playlistId)
            put("playlistTitle", schedule.playlistTitle)
            put("updatedAtEpochMs", schedule.updatedAtEpochMs)
            put("episodes", episodesArr)
        }.toString()
    }

    fun deserializePlaylistSchedule(raw: String?): ZingKidsPlaylistSchedule? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val playlistUrl = obj.optString("playlistUrl").trim()
            val playlistId = obj.optString("playlistId").trim()
            val arr = obj.optJSONArray("episodes") ?: return null
            if (playlistUrl.isBlank() || playlistId.isBlank() || arr.length() == 0) return null

            val episodes = ArrayList<VideoItem>(arr.length())
            for (i in 0 until arr.length()) {
                val epObj = arr.optJSONObject(i) ?: continue
                val id = epObj.optString("id")
                val mediaUrl = epObj.optString("mediaUrl")
                if (id.isBlank() || mediaUrl.isBlank()) continue
                val durSec = epObj.optLong("durationSec", DEFAULT_PLAYLIST_VIDEO_DURATION_SEC)
                    .coerceAtLeast(1L)
                val durText = epObj.optString("durationText", formatDurationClock(durSec))
                    .ifBlank { formatDurationClock(durSec) }
                val isDevice = epObj.optBoolean("isDeviceVideo", false)
                val relPath = if (epObj.isNull("relativePath")) null else epObj.optString("relativePath").takeIf { it.isNotBlank() }
                val title = epObj.optString("title", "Playlist Video ${i + 1}")
                episodes.add(
                    VideoItem(
                        id = id,
                        title = title,
                        folderName = epObj.optString("folderName", "Kids Playlist"),
                        isRecent = epObj.optBoolean("isRecent", true),
                        durationSec = durSec,
                        durationText = durText,
                        aspectHintPortrait = epObj.optBoolean("aspectHintPortrait", false),
                        mediaUrl = mediaUrl,
                        thumbnail = if (isDevice) {
                            ThumbnailSource.LocalVideoUri(Uri.parse(mediaUrl))
                        } else {
                            ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO)
                        },
                        fallbackCaption = epObj.optString("fallbackCaption", title),
                        isDeviceVideo = isDevice,
                        hasKnownDuration = epObj.optBoolean("hasKnownDuration", true),
                        relativePath = relPath
                    )
                )
            }
            if (episodes.isEmpty()) return null
            ZingKidsPlaylistSchedule(
                playlistUrl = playlistUrl,
                playlistId = playlistId,
                playlistTitle = obj.optString("playlistTitle", "YouTube Playlist").ifBlank { "YouTube Playlist" },
                updatedAtEpochMs = obj.optLong("updatedAtEpochMs", 0L),
                episodes = episodes
            )
        }.getOrNull()
    }
}
