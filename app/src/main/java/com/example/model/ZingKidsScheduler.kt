package com.example.model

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

object ZingKidsScheduler {

    const val BLOCK_DURATION_HOURS: Int = 3
    const val BLOCK_DURATION_MS: Long = BLOCK_DURATION_HOURS * 3_600_000L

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
        timeZone: TimeZone = TimeZone.getDefault()
    ): ZingTvActiveWindow? {
        val bounds = blockBoundsAt(nowEpochMs, timeZone)
        val block = blocksByIndex[bounds.blockIndex] ?: return null
        val nextFirstTitle = blocksByIndex[bounds.blockIndex + 1L]?.episodes?.firstOrNull()?.title
        return resolveEpisodeWindowWithinBlock(nowEpochMs, block, nextFirstTitle)?.window
    }

    fun resolveAt(
        nowEpochMs: Long,
        blocksByIndex: Map<Long, ZingKidsBlockSchedule>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ZingTvBroadcastSnapshot {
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
            upNextTitle = match.upNextTitle
        )
    }

    /**
     * Builds the exact 9-item schedule bar (4 past + 1 LIVE + 4 upcoming) identical to Zing TV,
     * walking seamlessly across 3-hour cartoon block boundaries when adjacent blocks are loaded.
     */
    fun buildNineItemScheduleBar(
        nowEpochMs: Long,
        blocksByIndex: Map<Long, ZingKidsBlockSchedule>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ZingTvGuideEntry> {
        val liveWindow = resolveActiveWindowAt(nowEpochMs, blocksByIndex, timeZone) ?: return emptyList()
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
            val prev = resolveActiveWindowAt(probe, blocksByIndex, timeZone) ?: break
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
            val next = resolveActiveWindowAt(cursorStart, blocksByIndex, timeZone) ?: break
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
}
