package com.example.model

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone

enum class ZingChannel {
    ZING_TV,
    ZING_KIDS
}

enum class ZingTvContentType {
    TV_SHOW,
    MOVIE
}

data class ZingTvLibrary(
    val tvShows: List<VideoItem>,
    val movies: List<VideoItem>
)

data class ZingTvScheduledSlot(
    val id: String,
    val video: VideoItem,
    val contentType: ZingTvContentType,
    val requestedStartEpochMs: Long,
    val alignedStartEpochMs: Long,
    val totalBroadcastDurationMs: Long,
    val showPromoAndCountdown: Boolean = false
) {
    val endEpochMs: Long get() = alignedStartEpochMs + totalBroadcastDurationMs
}

data class ZingTvPromoOverlayState(
    val slotId: String,
    val video: VideoItem,
    val startEpochMs: Long,
    val remainingMs: Long,
    val clipOffsetsMs: List<Long>
)

data class ZingTvActiveWindow(
    val startEpochMs: Long,
    val endEpochMs: Long,
    val program: VideoItem,
    val contentType: ZingTvContentType,
    val isMovieSlot: Boolean,
    val isCustomScheduled: Boolean
)

data class ZingTvGuideEntry(
    val id: String,
    val program: VideoItem,
    val contentType: ZingTvContentType,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val isPast: Boolean,
    val isLiveNow: Boolean,
    val isMovieSlot: Boolean,
    val isCustomScheduled: Boolean
)

data class ZingTvBreakPromoCampaign(
    val id: String,
    val video: VideoItem,
    val promoDurationMs: Long,
    val startedAtEpochMs: Long,
    val durationDays: Int,
    val expiresAtEpochMs: Long
) {
    fun isActiveAt(nowEpochMs: Long): Boolean =
        durationDays >= 1 && nowEpochMs >= startedAtEpochMs && nowEpochMs < expiresAtEpochMs

    fun remainingDaysRoundedUp(nowEpochMs: Long): Int {
        val remainingMs = (expiresAtEpochMs - nowEpochMs).coerceAtLeast(0L)
        if (remainingMs <= 0L) return 0
        return ((remainingMs + 86_399_999L) / 86_400_000L).toInt().coerceAtLeast(1)
    }
}

sealed interface ZingTvBroadcastSnapshot {
    val isMovieSlot: Boolean

    data class Playing(
        val program: VideoItem,
        val contentType: ZingTvContentType,
        override val isMovieSlot: Boolean,
        val contentPositionMs: Long,
        val contentDurationMs: Long,
        val upNextTitle: String?,
        val totalBreaksInProgram: Int,
        val completedBreaksInProgram: Int,
        val msUntilNextBreak: Long? = null,
        val upcomingBreakIndex: Int? = null,
        val isPreBreakBumperActive: Boolean = false,
        val upcomingBreakDurationMs: Long = ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS,
        val preBreakWindowDurationMs: Long = ZingTvScheduler.PRE_BREAK_BUMPER_WINDOW_MS,
        val preBreakTeaserStartMs: Long = 0L,
        val preBreakTeaserDurationMs: Long = 0L,
        val preBreakTeaserPositionMs: Long = 0L
    ) : ZingTvBroadcastSnapshot

    data class CommercialBreak(
        val program: VideoItem,
        val contentType: ZingTvContentType,
        override val isMovieSlot: Boolean,
        val pausedContentPositionMs: Long,
        val contentDurationMs: Long,
        val remainingBreakMs: Long,
        val breakNumber: Int,
        val totalBreaksInProgram: Int,
        val totalBreakDurationMs: Long = ZingTvScheduler.COMMERCIAL_BREAK_DURATION_MS,
        val activeBreakPromo: VideoItem? = null,
        val isBreakPromoPlaying: Boolean = false,
        val breakPromoPositionMs: Long = 0L,
        val breakPromoPlayableDurationMs: Long = 0L,
        val isClosingInterlude: Boolean = false,
        val endingTeaserStartMs: Long = 0L,
        val endingTeaserDurationMs: Long = 0L,
        val isEndingTeaserPlaying: Boolean = false,
        val endingTeaserPositionMs: Long = 0L
    ) : ZingTvBroadcastSnapshot

    data class NoTvShows(
        override val isMovieSlot: Boolean = false,
        val moviesAvailableCount: Int = 0,
        val nextMovieStartEpochMs: Long? = null
    ) : ZingTvBroadcastSnapshot
}

object ZingTvScheduler {

    const val COMMERCIAL_BREAK_DURATION_SEC: Long = 120L
    const val COMMERCIAL_BREAK_DURATION_MS: Long = COMMERCIAL_BREAK_DURATION_SEC * 1000L
    const val BREAK_ENDING_TEASER_DURATION_MS: Long = 12_000L // 12s ending-scene teaser (within 10–15s, never 60s)
    const val PRE_BREAK_BUMPER_WINDOW_MS: Long = 15_000L // Triggers ~15s before every commercial break
    const val HALF_HOUR_SLOT_SEC: Long = 1800L
    const val HALF_HOUR_SLOT_MS: Long = HALF_HOUR_SLOT_SEC * 1000L
    const val MAX_ALIGNED_MOVIE_SEC: Long = 10_800L // Movies up to 3 hours fit cleanly with breaks
    const val DAY_MILLIS: Long = 86_400_000L
    private const val TARGET_CONTENT_CHUNK_SEC: Long = 540L // ~9 minutes between commercial breaks
    private const val DEFAULT_TV_FALLBACK_SEC: Long = 1500L
    private const val DEFAULT_MOVIE_FALLBACK_SEC: Long = 5400L

    private val tvCueRegex = Regex(
        """(?i)(\bs\d{1,2}\s*[._-]?e\d{1,3}\b|\b\d{1,2}x\d{1,3}\b|\bepisode\b|\bep\.?\s*\d+\b|\bseason\s*\d+\b|\btv\s*shows?\b|\bshows\b|\bseries\b|\bserial\b|\bsitcom\b|\banime\b|\bcartoon\b)"""
    )

    private val movieCueRegex = Regex(
        """(?i)(\bmovies?\b|\bfilms?\b|\bcinema\b|\bfeature\b|\bbluray\b|\bdvdrip\b|\bwebrip\b)"""
    )

    /**
     * Auto-senses whether a device video belongs in Zing TV's TV Shows rotation or its Daily 8:00 PM
     * Movie slot by combining folder/filename cues and video duration.
     * Short clips (< 60s) are strictly excluded from both.
     */
    fun classifyChannelContent(video: VideoItem): ZingTvContentType? {
        if (video.hasKnownDuration && video.durationSec in 1L..59L) {
            return null
        }

        val combinedMeta = buildString {
            append(video.title)
            append(' ')
            append(video.folderName)
            video.relativePath?.let {
                append(' ')
                append(it)
            }
        }
        val hasTvCue = tvCueRegex.containsMatchIn(combinedMeta)
        val hasMovieCue = movieCueRegex.containsMatchIn(combinedMeta)

        if (!video.hasKnownDuration || video.durationSec <= 0L) {
            return when {
                hasTvCue -> ZingTvContentType.TV_SHOW
                hasMovieCue -> ZingTvContentType.MOVIE
                else -> null
            }
        }

        val dur = video.durationSec
        if (dur >= 3600L) {
            // Preserve feature-length items as movies unless explicitly labeled as a series episode
            // (and not labeled as a movie) under 90 minutes.
            return if (hasTvCue && !hasMovieCue && dur < 5400L) {
                ZingTvContentType.TV_SHOW
            } else {
                ZingTvContentType.MOVIE
            }
        }

        if (hasTvCue && dur >= 120L) {
            return ZingTvContentType.TV_SHOW
        }

        if (hasMovieCue && dur >= 2400L) {
            return ZingTvContentType.MOVIE
        }

        if (dur in 900L..3599L) {
            return ZingTvContentType.TV_SHOW
        }

        return null
    }

    /**
     * Classification specifically for manually user-scheduled videos from gallery
     * so any user-chosen show, movie, or video receives a concrete slot duration and break cadence.
     */
    fun classifyForCustomSchedule(video: VideoItem): ZingTvContentType {
        classifyChannelContent(video)?.let { return it }
        val meta = "${video.title} ${video.folderName} ${video.relativePath.orEmpty()}"
        return if ((video.hasKnownDuration && video.durationSec >= 3000L) || movieCueRegex.containsMatchIn(meta)) {
            ZingTvContentType.MOVIE
        } else {
            ZingTvContentType.TV_SHOW
        }
    }

    fun extractChannelLibrary(videos: List<VideoItem>): ZingTvLibrary {
        val tvShows = ArrayList<VideoItem>()
        val movies = ArrayList<VideoItem>()
        val seenIds = HashSet<String>()

        for (video in videos) {
            if (!seenIds.add(video.id)) continue
            when (classifyChannelContent(video)) {
                ZingTvContentType.TV_SHOW -> tvShows.add(video)
                ZingTvContentType.MOVIE -> movies.add(video)
                null -> Unit
            }
        }

        tvShows.sortWith(compareBy<VideoItem> { it.title.lowercase() }.thenBy { it.id })
        movies.sortWith(compareBy<VideoItem> { it.title.lowercase() }.thenBy { it.id })
        return ZingTvLibrary(tvShows = tvShows, movies = movies)
    }

    fun effectiveContentDurationSec(
        video: VideoItem,
        type: ZingTvContentType
    ): Long {
        if (video.hasKnownDuration && video.durationSec > 0L) {
            return video.durationSec
        }
        return when (type) {
            ZingTvContentType.TV_SHOW -> DEFAULT_TV_FALLBACK_SEC
            ZingTvContentType.MOVIE -> DEFAULT_MOVIE_FALLBACK_SEC
        }
    }

    /**
     * Computes commercial break trigger timestamps (in content playback seconds):
     * - ~30-min TV show (1500..2099s): 2 to 3 breaks (~every 8–10 minutes)
     * - Shorter TV show (900..1499s): 2 breaks
     * - Compact episode (180..899s): 1 midpoint break
     * - Feature movie (3600s+): proportional ~9-minute intervals across the runtime
     */
    fun computeBreakPointsSec(contentDurationSec: Long): List<Long> {
        if (contentDurationSec < 180L) return emptyList()
        if (contentDurationSec < 900L) {
            return listOf((contentDurationSec / 2L).coerceIn(1L, contentDurationSec - 1L))
        }
        if (contentDurationSec < 1500L) {
            val first = (contentDurationSec / 3L).coerceIn(1L, contentDurationSec - 2L)
            val second = ((contentDurationSec * 2L) / 3L).coerceIn(first + 1L, contentDurationSec - 1L)
            return listOf(first, second)
        }

        val segmentCount = ((contentDurationSec + 299L) / TARGET_CONTENT_CHUNK_SEC)
            .coerceAtLeast(3L)
            .toInt()

        val result = ArrayList<Long>(segmentCount - 1)
        var prev = 0L
        for (i in 1 until segmentCount) {
            val pt = ((contentDurationSec * i) / segmentCount)
                .coerceIn(prev + 1L, contentDurationSec - (segmentCount - i))
            result.add(pt)
            prev = pt
        }
        return result
    }

    fun computeBreakPointsSecForSchedule(
        contentDurationSec: Long,
        type: ZingTvContentType
    ): List<Long> {
        val raw = computeBreakPointsSec(contentDurationSec)
        if (type != ZingTvContentType.MOVIE || contentDurationSec <= 0L) {
            return raw
        }
        val rawWithBreaksSec = contentDurationSec + raw.size * COMMERCIAL_BREAK_DURATION_SEC
        if (contentDurationSec <= MAX_ALIGNED_MOVIE_SEC && rawWithBreaksSec > MAX_ALIGNED_MOVIE_SEC) {
            val headroomSec = (MAX_ALIGNED_MOVIE_SEC - contentDurationSec).coerceAtLeast(0L)
            val maxBreaks = (headroomSec / COMMERCIAL_BREAK_DURATION_SEC).toInt()
            if (maxBreaks <= 0) return emptyList()
            val result = ArrayList<Long>(maxBreaks)
            var prev = 0L
            for (i in 1..maxBreaks) {
                val pt = ((contentDurationSec * i) / (maxBreaks + 1))
                    .coerceIn(prev + 1L, contentDurationSec - (maxBreaks + 1 - i))
                result.add(pt)
                prev = pt
            }
            return result
        }
        return raw
    }

    fun rawProgramPlusBreaksDurationMs(
        video: VideoItem,
        type: ZingTvContentType
    ): Long {
        val contentSec = effectiveContentDurationSec(video, type)
        val breakCount = computeBreakPointsSecForSchedule(contentSec, type).size
        return contentSec * 1000L + breakCount * COMMERCIAL_BREAK_DURATION_MS
    }

    /**
     * Rounds program + break runtime up to clean 30-minute (:00 / :30) broadcast slots so
     * 20–25 min shows fit neatly into 30-min blocks and movies (up to 3 hours) end on :00 / :30.
     */
    fun totalBroadcastSlotDurationMs(
        video: VideoItem,
        type: ZingTvContentType
    ): Long {
        val contentSec = effectiveContentDurationSec(video, type)
        if (type == ZingTvContentType.TV_SHOW && contentSec in 1L..1740L) {
            return HALF_HOUR_SLOT_MS
        }
        val breakCount = computeBreakPointsSecForSchedule(contentSec, type).size
        val rawTotalSec = (contentSec + breakCount * COMMERCIAL_BREAK_DURATION_SEC).coerceAtLeast(1L)
        val alignedSlotSec = ((rawTotalSec + HALF_HOUR_SLOT_SEC - 1L) / HALF_HOUR_SLOT_SEC)
            .coerceAtLeast(1L) * HALF_HOUR_SLOT_SEC
        return alignedSlotSec * 1000L
    }

    fun resolveActiveWindowAt(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        customSchedules: List<ZingTvScheduledSlot> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): ZingTvActiveWindow? {
        val sortedCustom = if (customSchedules.size <= 1) {
            customSchedules
        } else {
            customSchedules.sortedBy { it.alignedStartEpochMs }
        }

        val activeCustom = sortedCustom.firstOrNull { slot ->
            nowEpochMs >= slot.alignedStartEpochMs && nowEpochMs < slot.endEpochMs
        }
        if (activeCustom != null) {
            return ZingTvActiveWindow(
                startEpochMs = activeCustom.alignedStartEpochMs,
                endEpochMs = activeCustom.endEpochMs,
                program = activeCustom.video,
                contentType = activeCustom.contentType,
                isMovieSlot = activeCustom.contentType == ZingTvContentType.MOVIE,
                isCustomScheduled = true
            )
        }

        val lastCustomEndAnchorMs = sortedCustom
            .filter { it.endEpochMs <= nowEpochMs }
            .maxOfOrNull { it.endEpochMs }

        return resolveBaseWindowAt(
            nowEpochMs = nowEpochMs,
            library = library,
            timeZone = timeZone,
            lastCustomEndAnchorMs = lastCustomEndAnchorMs
        )
    }

    private fun resolveContiguousWindowAt(
        probeEpochMs: Long,
        library: ZingTvLibrary,
        sortedCustom: List<ZingTvScheduledSlot>,
        timeZone: TimeZone
    ): ZingTvActiveWindow? {
        val raw = resolveActiveWindowAt(
            nowEpochMs = probeEpochMs,
            library = library,
            customSchedules = sortedCustom,
            timeZone = timeZone
        ) ?: return null

        if (raw.isCustomScheduled) return raw

        var effectiveEnd = raw.endEpochMs
        val nextCustomStart = sortedCustom
            .firstOrNull { it.alignedStartEpochMs > raw.startEpochMs && it.alignedStartEpochMs < effectiveEnd }
            ?.alignedStartEpochMs
        if (nextCustomStart != null) {
            effectiveEnd = minOf(effectiveEnd, nextCustomStart)
        }

        if (!raw.isMovieSlot && library.movies.isNotEmpty()) {
            val probeCal = Calendar.getInstance(timeZone).apply { timeInMillis = probeEpochMs }
            val todayMovieStart = eightPmEpochMsForDay(probeCal)
            if (todayMovieStart > raw.startEpochMs && todayMovieStart < effectiveEnd) {
                effectiveEnd = todayMovieStart
            } else {
                val nextDayMovieStart = (probeCal.clone() as Calendar).apply {
                    add(Calendar.DAY_OF_YEAR, 1)
                }.let(::eightPmEpochMsForDay)
                if (nextDayMovieStart > raw.startEpochMs && nextDayMovieStart < effectiveEnd) {
                    effectiveEnd = nextDayMovieStart
                }
            }
        }

        return if (effectiveEnd <= raw.startEpochMs) raw else raw.copy(endEpochMs = effectiveEnd)
    }

    /**
     * Builds the 9-item Zing TV guide bar centered around the live broadcast:
     * - 4 already-aired (past) slots,
     * - 1 currently airing (LIVE) slot,
     * - 4 upcoming slots scheduled next.
     */
    fun buildNineItemScheduleBar(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        customSchedules: List<ZingTvScheduledSlot> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<ZingTvGuideEntry> {
        val sortedCustom = if (customSchedules.size <= 1) {
            customSchedules
        } else {
            customSchedules.sortedBy { it.alignedStartEpochMs }
        }

        val liveWindow = resolveContiguousWindowAt(
            probeEpochMs = nowEpochMs,
            library = library,
            sortedCustom = sortedCustom,
            timeZone = timeZone
        ) ?: return emptyList()

        val liveEntry = ZingTvGuideEntry(
            id = "live_${liveWindow.startEpochMs}_${liveWindow.program.id}",
            program = liveWindow.program,
            contentType = liveWindow.contentType,
            startEpochMs = liveWindow.startEpochMs,
            endEpochMs = liveWindow.endEpochMs,
            isPast = false,
            isLiveNow = true,
            isMovieSlot = liveWindow.isMovieSlot,
            isCustomScheduled = liveWindow.isCustomScheduled
        )

        val pastReversed = ArrayList<ZingTvGuideEntry>(4)
        var cursorEnd = liveWindow.startEpochMs
        for (i in 0 until 4) {
            if (cursorEnd <= 1_000L) break
            val probe = (cursorEnd - 1_000L).coerceAtLeast(1_000L)
            val prev = resolveContiguousWindowAt(probe, library, sortedCustom, timeZone) ?: break
            val clampedEnd = minOf(prev.endEpochMs, cursorEnd)
            val clampedStart = prev.startEpochMs.coerceAtMost(clampedEnd - 1_000L)
            if (clampedEnd <= clampedStart) break
            pastReversed.add(
                ZingTvGuideEntry(
                    id = "past_${i}_${clampedStart}_${prev.program.id}",
                    program = prev.program,
                    contentType = prev.contentType,
                    startEpochMs = clampedStart,
                    endEpochMs = clampedEnd,
                    isPast = true,
                    isLiveNow = false,
                    isMovieSlot = prev.isMovieSlot,
                    isCustomScheduled = prev.isCustomScheduled
                )
            )
            cursorEnd = clampedStart
        }

        val upcoming = ArrayList<ZingTvGuideEntry>(4)
        var cursorStart = liveWindow.endEpochMs
        for (i in 0 until 4) {
            val next = resolveContiguousWindowAt(cursorStart, library, sortedCustom, timeZone) ?: break
            val clampedStart = maxOf(next.startEpochMs, cursorStart)
            val clampedEnd = maxOf(next.endEpochMs, clampedStart + 1_000L)
            upcoming.add(
                ZingTvGuideEntry(
                    id = "next_${i}_${clampedStart}_${next.program.id}",
                    program = next.program,
                    contentType = next.contentType,
                    startEpochMs = clampedStart,
                    endEpochMs = clampedEnd,
                    isPast = false,
                    isLiveNow = false,
                    isMovieSlot = next.isMovieSlot,
                    isCustomScheduled = next.isCustomScheduled
                )
            )
            cursorStart = clampedEnd
        }

        return pastReversed.reversed() + liveEntry + upcoming
    }

    fun earliestSchedulableEpochMs(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        customSchedules: List<ZingTvScheduledSlot> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val active = resolveActiveWindowAt(
            nowEpochMs = nowEpochMs,
            library = library,
            customSchedules = customSchedules,
            timeZone = timeZone
        )
        return maxOf(nowEpochMs, active?.endEpochMs ?: nowEpochMs)
    }

    /**
     * Aligns a requested custom schedule timestamp so that:
     * 1. Past or currently airing live broadcasts (including their commercial breaks) are NEVER cut.
     * 2. Existing custom scheduled slots are never overlapped or interrupted.
     * 3. Otherwise honors the user's exact requested start time (to the exact second, e.g. 4:45:00),
     *    letting the regular channel schedule auto-adjust smoothly before and after the slot.
     */
    fun alignCustomSlotStart(
        requestedStartEpochMs: Long,
        newSlotDurationMs: Long,
        nowEpochMs: Long,
        library: ZingTvLibrary,
        existingCustomSlots: List<ZingTvScheduledSlot> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): Long {
        val sortedCustom = existingCustomSlots.sortedBy { it.alignedStartEpochMs }
        val earliestAllowedMs = earliestSchedulableEpochMs(
            nowEpochMs = nowEpochMs,
            library = library,
            customSchedules = sortedCustom,
            timeZone = timeZone
        )
        var candidateMs = maxOf(requestedStartEpochMs, earliestAllowedMs)
        val safeDurationMs = newSlotDurationMs.coerceAtLeast(1_000L)

        for (attempt in 0 until 64) {
            var shifted = false
            for (existing in sortedCustom) {
                val existingStart = existing.alignedStartEpochMs
                val existingEnd = existing.endEpochMs
                if (candidateMs < existingEnd && (candidateMs + safeDurationMs) > existingStart) {
                    candidateMs = maxOf(candidateMs, existingEnd)
                    shifted = true
                    break
                }
            }
            if (!shifted) break
        }
        return candidateMs
    }

    /**
     * Generates clean upcoming schedule times for a selected calendar day, strictly hiding past
     * times and any currently airing live slot window.
     */
    fun upcomingSchedulableSlotTimesForDay(
        dayStartEpochMs: Long,
        newSlotDurationMs: Long,
        nowEpochMs: Long,
        library: ZingTvLibrary,
        existingCustomSlots: List<ZingTvScheduledSlot> = emptyList(),
        timeZone: TimeZone = TimeZone.getDefault(),
        maxSlots: Int = 8
    ): List<Long> {
        val dayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = dayStartEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStart = dayCal.timeInMillis
        val dayEnd = (dayCal.clone() as Calendar).apply {
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis

        val earliestAllowed = earliestSchedulableEpochMs(
            nowEpochMs = nowEpochMs,
            library = library,
            customSchedules = existingCustomSlots,
            timeZone = timeZone
        )
        if (earliestAllowed >= dayEnd) {
            return emptyList()
        }

        val candidates = LinkedHashSet<Long>()
        val seedStart = maxOf(dayStart, earliestAllowed)
        var cursor = alignCustomSlotStart(
            requestedStartEpochMs = seedStart,
            newSlotDurationMs = newSlotDurationMs,
            nowEpochMs = nowEpochMs,
            library = library,
            existingCustomSlots = existingCustomSlots,
            timeZone = timeZone
        )
        if (cursor < dayEnd) {
            candidates.add(cursor)
        }

        // Follow consecutive natural program completion boundaries + key daily hours
        for (i in 0 until maxSlots * 2) {
            if (candidates.size >= maxSlots || cursor >= dayEnd) break
            val w = resolveActiveWindowAt(cursor, library, existingCustomSlots, timeZone)
            val nextProbe = if (w != null && w.endEpochMs > cursor) {
                w.endEpochMs
            } else {
                cursor + 30 * 60_000L
            }
            val alignedNext = alignCustomSlotStart(
                requestedStartEpochMs = nextProbe,
                newSlotDurationMs = newSlotDurationMs,
                nowEpochMs = nowEpochMs,
                library = library,
                existingCustomSlots = existingCustomSlots,
                timeZone = timeZone
            )
            if (alignedNext in earliestAllowed until dayEnd) {
                candidates.add(alignedNext)
            }
            cursor = maxOf(nextProbe, alignedNext)
        }

        val milestoneHours = intArrayOf(9, 12, 15, 18, 20, 22)
        for (hour in milestoneHours) {
            if (candidates.size >= maxSlots + 2) break
            val probeMs = (dayCal.clone() as Calendar).apply {
                set(Calendar.HOUR_OF_DAY, hour)
            }.timeInMillis
            if (probeMs >= earliestAllowed && probeMs < dayEnd) {
                val aligned = alignCustomSlotStart(
                    requestedStartEpochMs = probeMs,
                    newSlotDurationMs = newSlotDurationMs,
                    nowEpochMs = nowEpochMs,
                    library = library,
                    existingCustomSlots = existingCustomSlots,
                    timeZone = timeZone
                )
                if (aligned in earliestAllowed until dayEnd) {
                    candidates.add(aligned)
                }
            }
        }

        return candidates.sorted().take(maxSlots)
    }

    fun resolveAt(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        timeZone: TimeZone = TimeZone.getDefault(),
        customSchedules: List<ZingTvScheduledSlot> = emptyList(),
        activeBreakPromo: ZingTvBreakPromoCampaign? = null
    ): ZingTvBroadcastSnapshot {
        val sortedCustom = if (customSchedules.size <= 1) {
            customSchedules
        } else {
            customSchedules.sortedBy { it.alignedStartEpochMs }
        }

        val activeCustom = sortedCustom.firstOrNull { slot ->
            nowEpochMs >= slot.alignedStartEpochMs && nowEpochMs < slot.endEpochMs
        }
        if (activeCustom != null) {
            val nextAfterCustom = resolveActiveWindowAt(
                nowEpochMs = activeCustom.endEpochMs,
                library = library,
                customSchedules = sortedCustom,
                timeZone = timeZone
            )?.program?.title
            return resolveSlotState(
                program = activeCustom.video,
                contentType = activeCustom.contentType,
                isMovieSlot = activeCustom.contentType == ZingTvContentType.MOVIE,
                elapsedInSlotMs = (nowEpochMs - activeCustom.alignedStartEpochMs).coerceAtLeast(0L),
                upNextTitle = nextAfterCustom,
                alignedSlotDurationMs = activeCustom.totalBroadcastDurationMs,
                slotStartEpochMs = activeCustom.alignedStartEpochMs,
                activeBreakPromo = activeBreakPromo
            )
        }

        val movies = library.movies
        val tvShows = library.tvShows
        val lastCustomEndAnchorMs = sortedCustom
            .filter { it.endEpochMs <= nowEpochMs }
            .maxOfOrNull { it.endEpochMs }

        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
        }
        val today2000Ms = eightPmEpochMsForDay(todayCal)
        val todayMidnightMs = midnightEpochMsForDay(todayCal)
        val todayDayKey = calendarDayKey(todayCal)

        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday2000Ms = eightPmEpochMsForDay(yesterdayCal)
        val yesterdayDayKey = calendarDayKey(yesterdayCal)

        var lastMovieEndAnchorMs: Long? = null

        if (movies.isNotEmpty()) {
            val yesterdayMovie = pickDailyMovie(movies, yesterdayDayKey)
            val yesterdaySlotMs = totalBroadcastSlotDurationMs(yesterdayMovie, ZingTvContentType.MOVIE)
            val yesterdayMovieEndMs = yesterday2000Ms + yesterdaySlotMs
            if (nowEpochMs in yesterday2000Ms until yesterdayMovieEndMs) {
                return resolveSlotState(
                    program = yesterdayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    elapsedInSlotMs = nowEpochMs - yesterday2000Ms,
                    upNextTitle = tvShows.firstOrNull()?.title,
                    alignedSlotDurationMs = yesterdaySlotMs,
                    slotStartEpochMs = yesterday2000Ms,
                    activeBreakPromo = activeBreakPromo
                )
            }

            val todayMovie = pickDailyMovie(movies, todayDayKey)
            val todaySlotMs = totalBroadcastSlotDurationMs(todayMovie, ZingTvContentType.MOVIE)
            val todayMovieEndMs = today2000Ms + todaySlotMs
            if (nowEpochMs in today2000Ms until todayMovieEndMs) {
                return resolveSlotState(
                    program = todayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    elapsedInSlotMs = nowEpochMs - today2000Ms,
                    upNextTitle = tvShows.firstOrNull()?.title,
                    alignedSlotDurationMs = todaySlotMs,
                    slotStartEpochMs = today2000Ms,
                    activeBreakPromo = activeBreakPromo
                )
            }

            lastMovieEndAnchorMs = when {
                nowEpochMs >= todayMovieEndMs -> todayMovieEndMs
                nowEpochMs >= yesterdayMovieEndMs -> yesterdayMovieEndMs
                else -> todayMidnightMs
            }
        }

        // Outside the 8:00 PM movie window: ONLY broadcast TV shows continuously
        if (tvShows.isEmpty()) {
            val nextMovieMs = if (movies.isNotEmpty()) {
                if (nowEpochMs < today2000Ms) {
                    today2000Ms
                } else {
                    Calendar.getInstance(timeZone).apply {
                        timeInMillis = nowEpochMs
                        add(Calendar.DAY_OF_YEAR, 1)
                    }.let(::eightPmEpochMsForDay)
                }
            } else {
                null
            }
            return ZingTvBroadcastSnapshot.NoTvShows(
                isMovieSlot = false,
                moviesAvailableCount = movies.size,
                nextMovieStartEpochMs = nextMovieMs
            )
        }

        val tvSlots = tvShows.map { show ->
            show to totalBroadcastSlotDurationMs(show, ZingTvContentType.TV_SHOW)
        }
        val totalLoopDurationMs = tvSlots.sumOf { it.second }.coerceAtLeast(1000L)
        val baseClockAnchorMs = lastMovieEndAnchorMs ?: todayMidnightMs
        val loopAnchorMs = maxOf(baseClockAnchorMs, lastCustomEndAnchorMs ?: baseClockAnchorMs).coerceAtMost(nowEpochMs)
        val rawElapsedSinceAnchor = (nowEpochMs - loopAnchorMs).coerceAtLeast(0L)
        val completedCycles = rawElapsedSinceAnchor / totalLoopDurationMs
        var cursor = loopAnchorMs + completedCycles * totalLoopDurationMs

        for (idx in tvSlots.indices) {
            val (show, slotDurMs) = tvSlots[idx]
            val slotEnd = cursor + slotDurMs
            if (nowEpochMs < slotEnd || idx == tvSlots.lastIndex) {
                val customNext = sortedCustom.firstOrNull {
                    it.alignedStartEpochMs >= nowEpochMs && it.alignedStartEpochMs <= slotEnd
                }
                val upNext = customNext?.video?.title ?: if (tvShows.size > 1) {
                    tvShows[(idx + 1) % tvShows.size].title
                } else {
                    show.title
                }
                return resolveSlotState(
                    program = show,
                    contentType = ZingTvContentType.TV_SHOW,
                    isMovieSlot = false,
                    elapsedInSlotMs = (nowEpochMs - cursor).coerceIn(0L, slotDurMs - 1L),
                    upNextTitle = upNext,
                    alignedSlotDurationMs = slotDurMs,
                    slotStartEpochMs = cursor,
                    activeBreakPromo = activeBreakPromo
                )
            }
            cursor = slotEnd
        }

        return resolveSlotState(
            program = tvShows.first(),
            contentType = ZingTvContentType.TV_SHOW,
            isMovieSlot = false,
            elapsedInSlotMs = 0L,
            upNextTitle = tvShows.getOrNull(1)?.title ?: tvShows.first().title,
            alignedSlotDurationMs = tvSlots.first().second,
            slotStartEpochMs = nowEpochMs,
            activeBreakPromo = activeBreakPromo
        )
    }

    private fun resolveBaseWindowAt(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        timeZone: TimeZone,
        lastCustomEndAnchorMs: Long?
    ): ZingTvActiveWindow? {
        val movies = library.movies
        val tvShows = library.tvShows

        val todayCal = Calendar.getInstance(timeZone).apply { timeInMillis = nowEpochMs }
        val today2000Ms = eightPmEpochMsForDay(todayCal)
        val todayMidnightMs = midnightEpochMsForDay(todayCal)
        val todayDayKey = calendarDayKey(todayCal)

        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday2000Ms = eightPmEpochMsForDay(yesterdayCal)
        val yesterdayDayKey = calendarDayKey(yesterdayCal)

        var lastMovieEndAnchorMs: Long? = null

        if (movies.isNotEmpty()) {
            val yesterdayMovie = pickDailyMovie(movies, yesterdayDayKey)
            val yesterdaySlotMs = totalBroadcastSlotDurationMs(yesterdayMovie, ZingTvContentType.MOVIE)
            val yesterdayMovieEndMs = yesterday2000Ms + yesterdaySlotMs
            if (nowEpochMs in yesterday2000Ms until yesterdayMovieEndMs) {
                return ZingTvActiveWindow(
                    startEpochMs = yesterday2000Ms,
                    endEpochMs = yesterdayMovieEndMs,
                    program = yesterdayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    isCustomScheduled = false
                )
            }

            val todayMovie = pickDailyMovie(movies, todayDayKey)
            val todaySlotMs = totalBroadcastSlotDurationMs(todayMovie, ZingTvContentType.MOVIE)
            val todayMovieEndMs = today2000Ms + todaySlotMs
            if (nowEpochMs in today2000Ms until todayMovieEndMs) {
                return ZingTvActiveWindow(
                    startEpochMs = today2000Ms,
                    endEpochMs = todayMovieEndMs,
                    program = todayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    isCustomScheduled = false
                )
            }

            lastMovieEndAnchorMs = when {
                nowEpochMs >= todayMovieEndMs -> todayMovieEndMs
                nowEpochMs >= yesterdayMovieEndMs -> yesterdayMovieEndMs
                else -> todayMidnightMs
            }
        }

        if (tvShows.isEmpty()) return null

        val tvSlots = tvShows.map { show ->
            show to totalBroadcastSlotDurationMs(show, ZingTvContentType.TV_SHOW)
        }
        val totalLoopDurationMs = tvSlots.sumOf { it.second }.coerceAtLeast(1000L)
        val baseClockAnchorMs = lastMovieEndAnchorMs ?: todayMidnightMs
        val loopAnchorMs = maxOf(baseClockAnchorMs, lastCustomEndAnchorMs ?: baseClockAnchorMs).coerceAtMost(nowEpochMs)
        val rawElapsedSinceAnchor = (nowEpochMs - loopAnchorMs).coerceAtLeast(0L)
        val completedCycles = rawElapsedSinceAnchor / totalLoopDurationMs
        var cursor = loopAnchorMs + completedCycles * totalLoopDurationMs

        for (idx in tvSlots.indices) {
            val (show, slotDurMs) = tvSlots[idx]
            val slotEnd = cursor + slotDurMs
            if (nowEpochMs < slotEnd || idx == tvSlots.lastIndex) {
                return ZingTvActiveWindow(
                    startEpochMs = cursor,
                    endEpochMs = slotEnd,
                    program = show,
                    contentType = ZingTvContentType.TV_SHOW,
                    isMovieSlot = false,
                    isCustomScheduled = false
                )
            }
            cursor = slotEnd
        }
        return null
    }

    internal fun resolveSlotState(
        program: VideoItem,
        contentType: ZingTvContentType,
        isMovieSlot: Boolean,
        elapsedInSlotMs: Long,
        upNextTitle: String?,
        alignedSlotDurationMs: Long? = null,
        slotStartEpochMs: Long? = null,
        activeBreakPromo: ZingTvBreakPromoCampaign? = null
    ): ZingTvBroadcastSnapshot {
        val contentDurationSec = effectiveContentDurationSec(program, contentType)
        val contentDurationMs = contentDurationSec * 1000L
        val isHalfHourTvSlot = contentType == ZingTvContentType.TV_SHOW &&
            alignedSlotDurationMs == HALF_HOUR_SLOT_MS &&
            contentDurationMs in 180_000L until HALF_HOUR_SLOT_MS

        val breakPointsMs = if (isHalfHourTvSlot) {
            val first = (contentDurationMs / 3L).coerceIn(1_000L, contentDurationMs - 2_000L)
            val second = ((contentDurationMs * 2L) / 3L).coerceIn(first + 1_000L, contentDurationMs - 1_000L)
            listOf(first, second)
        } else {
            computeBreakPointsSecForSchedule(contentDurationSec, contentType).map { it * 1000L }
        }

        val breakDurationsMs: List<Long> = if (isHalfHourTvSlot && breakPointsMs.size == 2) {
            val totalBreakBudgetMs = (HALF_HOUR_SLOT_MS - contentDurationMs).coerceAtLeast(2_000L)
            val firstBreakMs = totalBreakBudgetMs / 2L
            val secondBreakMs = totalBreakBudgetMs - firstBreakMs
            listOf(firstBreakMs, secondBreakMs)
        } else {
            List(breakPointsMs.size) { COMMERCIAL_BREAK_DURATION_MS }
        }

        fun buildCommercialBreakSnapshot(
            pausedContentPositionMs: Long,
            elapsedInBreakMs: Long,
            totalBreakMs: Long,
            breakNumber: Int,
            totalBreaks: Int,
            isClosingInterlude: Boolean
        ): ZingTvBroadcastSnapshot.CommercialBreak {
            val safeTotalBreakMs = totalBreakMs.coerceAtLeast(1_000L)
            val safeElapsedMs = elapsedInBreakMs.coerceIn(0L, safeTotalBreakMs - 1L)
            val remainingBreakMs = (safeTotalBreakMs - safeElapsedMs).coerceIn(1L, safeTotalBreakMs)

            val promoCampaign = activeBreakPromo?.takeIf { campaign ->
                val checkEpochMs = if (slotStartEpochMs != null) slotStartEpochMs + elapsedInSlotMs else campaign.startedAtEpochMs
                campaign.isActiveAt(checkEpochMs)
            }
            val promoPlayableMs = if (promoCampaign != null) {
                promoCampaign.promoDurationMs.coerceIn(1_000L, safeTotalBreakMs)
            } else {
                0L
            }
            val isPromoPlayingNow = promoCampaign != null && safeElapsedMs < promoPlayableMs

            val elapsedAfterPromoMs = (safeElapsedMs - promoPlayableMs).coerceAtLeast(0L)
            val remainingAfterPromoMs = (safeTotalBreakMs - promoPlayableMs).coerceAtLeast(0L)
            val rawTeaserStartMs = if (contentDurationMs >= 20_000L) {
                (contentDurationMs * 88L) / 100L
            } else {
                contentDurationMs / 2L
            }
            val maxTeaserStartMs = (contentDurationMs - BREAK_ENDING_TEASER_DURATION_MS - 4_000L).coerceAtLeast(0L)
            val teaserStartMs = rawTeaserStartMs.coerceIn(0L, maxTeaserStartMs)
            val maxAvailableClipMs = (contentDurationMs - teaserStartMs).coerceAtLeast(1_000L)
            val teaserDurationMs = if (!isClosingInterlude && remainingAfterPromoMs >= 5_000L) {
                minOf(BREAK_ENDING_TEASER_DURATION_MS, maxAvailableClipMs, remainingAfterPromoMs).coerceAtLeast(0L)
            } else {
                0L
            }
            val isTeaserPlayingNow = !isPromoPlayingNow &&
                teaserDurationMs >= 5_000L &&
                elapsedAfterPromoMs < teaserDurationMs
            val teaserPositionMs = if (isTeaserPlayingNow) {
                (teaserStartMs + elapsedAfterPromoMs).coerceIn(0L, contentDurationMs)
            } else {
                teaserStartMs
            }

            return ZingTvBroadcastSnapshot.CommercialBreak(
                program = program,
                contentType = contentType,
                isMovieSlot = isMovieSlot,
                pausedContentPositionMs = pausedContentPositionMs,
                contentDurationMs = contentDurationMs,
                remainingBreakMs = remainingBreakMs,
                breakNumber = breakNumber,
                totalBreaksInProgram = totalBreaks,
                totalBreakDurationMs = safeTotalBreakMs,
                activeBreakPromo = promoCampaign?.video,
                isBreakPromoPlaying = isPromoPlayingNow,
                breakPromoPositionMs = if (isPromoPlayingNow) safeElapsedMs else 0L,
                breakPromoPlayableDurationMs = promoPlayableMs,
                isClosingInterlude = isClosingInterlude,
                endingTeaserStartMs = teaserStartMs,
                endingTeaserDurationMs = teaserDurationMs,
                isEndingTeaserPlaying = isTeaserPlayingNow,
                endingTeaserPositionMs = teaserPositionMs
            )
        }

        var cursorContentMs = 0L
        var cursorSlotMs = 0L
        var completedBreaks = 0
        val totalScheduledBreakMs = breakDurationsMs.sum()
        val hasClosingInterludeBreak = alignedSlotDurationMs != null &&
            alignedSlotDurationMs > contentDurationMs + totalScheduledBreakMs + 1_000L
        val resolvedTotalBreaks = if (hasClosingInterludeBreak) {
            breakPointsMs.size + 1
        } else {
            breakPointsMs.size
        }

        val rawPreBreakTeaserStartMs = if (contentDurationMs >= 20_000L) {
            (contentDurationMs * 88L) / 100L
        } else {
            contentDurationMs / 2L
        }
        val maxPreBreakTeaserStartMs = (contentDurationMs - BREAK_ENDING_TEASER_DURATION_MS - 4_000L).coerceAtLeast(0L)
        val preBreakTeaserStartMs = rawPreBreakTeaserStartMs.coerceIn(0L, maxPreBreakTeaserStartMs)
        val maxPreBreakTeaserClipMs = (contentDurationMs - preBreakTeaserStartMs).coerceAtLeast(1_000L)

        for ((index, breakContentMs) in breakPointsMs.withIndex()) {
            val breakDurationMs = breakDurationsMs[index]
            val chunkMs = (breakContentMs - cursorContentMs).coerceAtLeast(0L)
            if (elapsedInSlotMs < cursorSlotMs + chunkMs) {
                val contentOffsetMs = cursorContentMs + (elapsedInSlotMs - cursorSlotMs)
                val msToBreak = (breakContentMs - contentOffsetMs).coerceAtLeast(0L)
                val effectivePreBreakWindowMs = minOf(PRE_BREAK_BUMPER_WINDOW_MS, chunkMs)
                val isPreBreakActive = msToBreak in 1L..effectivePreBreakWindowMs
                val preBreakTeaserDurMs = if (isPreBreakActive) {
                    minOf(BREAK_ENDING_TEASER_DURATION_MS, maxPreBreakTeaserClipMs).coerceAtLeast(1_000L)
                } else {
                    0L
                }
                val elapsedInPreBreakMs = if (isPreBreakActive) {
                    (effectivePreBreakWindowMs - msToBreak).coerceAtLeast(0L)
                } else {
                    0L
                }
                val preBreakTeaserPosMs = if (isPreBreakActive && preBreakTeaserDurMs > 0L) {
                    (preBreakTeaserStartMs + (elapsedInPreBreakMs % preBreakTeaserDurMs)).coerceIn(0L, contentDurationMs)
                } else {
                    preBreakTeaserStartMs
                }
                return ZingTvBroadcastSnapshot.Playing(
                    program = program,
                    contentType = contentType,
                    isMovieSlot = isMovieSlot,
                    contentPositionMs = contentOffsetMs.coerceIn(0L, contentDurationMs),
                    contentDurationMs = contentDurationMs,
                    upNextTitle = upNextTitle,
                    totalBreaksInProgram = resolvedTotalBreaks,
                    completedBreaksInProgram = completedBreaks,
                    msUntilNextBreak = msToBreak,
                    upcomingBreakIndex = index + 1,
                    isPreBreakBumperActive = isPreBreakActive,
                    upcomingBreakDurationMs = breakDurationMs,
                    preBreakWindowDurationMs = effectivePreBreakWindowMs,
                    preBreakTeaserStartMs = preBreakTeaserStartMs,
                    preBreakTeaserDurationMs = preBreakTeaserDurMs,
                    preBreakTeaserPositionMs = preBreakTeaserPosMs
                )
            }
            cursorSlotMs += chunkMs
            cursorContentMs = breakContentMs

            if (elapsedInSlotMs < cursorSlotMs + breakDurationMs) {
                val elapsedInBreak = elapsedInSlotMs - cursorSlotMs
                val totalBreaks = if (alignedSlotDurationMs != null &&
                    alignedSlotDurationMs > contentDurationMs + totalScheduledBreakMs + 1_000L
                ) {
                    breakPointsMs.size + 1
                } else {
                    breakPointsMs.size
                }
                return buildCommercialBreakSnapshot(
                    pausedContentPositionMs = breakContentMs,
                    elapsedInBreakMs = elapsedInBreak,
                    totalBreakMs = breakDurationMs,
                    breakNumber = index + 1,
                    totalBreaks = totalBreaks,
                    isClosingInterlude = false
                )
            }
            cursorSlotMs += breakDurationMs
            completedBreaks += 1
        }

        val finalChunkMs = (contentDurationMs - cursorContentMs).coerceAtLeast(0L)
        val rawEndSlotMs = cursorSlotMs + finalChunkMs
        val targetSlotEndMs = alignedSlotDurationMs ?: rawEndSlotMs
        if (elapsedInSlotMs >= rawEndSlotMs && targetSlotEndMs > rawEndSlotMs + 1_000L) {
            val closingTotalMs = (targetSlotEndMs - rawEndSlotMs).coerceAtLeast(1_000L)
            val elapsedInClosingBreak = (elapsedInSlotMs - rawEndSlotMs).coerceAtLeast(0L)
            return buildCommercialBreakSnapshot(
                pausedContentPositionMs = contentDurationMs,
                elapsedInBreakMs = elapsedInClosingBreak,
                totalBreakMs = closingTotalMs,
                breakNumber = breakPointsMs.size + 1,
                totalBreaks = breakPointsMs.size + 1,
                isClosingInterlude = true
            )
        }

        val finalOffsetMs = cursorContentMs + (elapsedInSlotMs - cursorSlotMs)
        return ZingTvBroadcastSnapshot.Playing(
            program = program,
            contentType = contentType,
            isMovieSlot = isMovieSlot,
            contentPositionMs = finalOffsetMs.coerceIn(0L, contentDurationMs),
            contentDurationMs = contentDurationMs,
            upNextTitle = upNextTitle,
            totalBreaksInProgram = breakPointsMs.size,
            completedBreaksInProgram = completedBreaks
        )
    }

    fun resolveActivePromoOverlay(
        nowEpochMs: Long,
        customSchedules: List<ZingTvScheduledSlot>
    ): ZingTvPromoOverlayState? {
        val nextPromoSlot = customSchedules
            .filter { it.showPromoAndCountdown && nowEpochMs < it.alignedStartEpochMs }
            .minByOrNull { it.alignedStartEpochMs }
            ?: return null

        val remainingMs = (nextPromoSlot.alignedStartEpochMs - nowEpochMs).coerceAtLeast(0L)
        val durationMs = effectiveContentDurationSec(nextPromoSlot.video, nextPromoSlot.contentType) * 1000L
        val clipOffsetsMs = if (durationMs >= 20_000L) {
            listOf(
                (durationMs * 12L) / 100L,
                (durationMs * 36L) / 100L,
                (durationMs * 60L) / 100L,
                (durationMs * 82L) / 100L
            ).map { it.coerceIn(0L, (durationMs - 4_000L).coerceAtLeast(0L)) }
                .distinct()
        } else {
            listOf(0L)
        }
        return ZingTvPromoOverlayState(
            slotId = nextPromoSlot.id,
            video = nextPromoSlot.video,
            startEpochMs = nextPromoSlot.alignedStartEpochMs,
            remainingMs = remainingMs,
            clipOffsetsMs = clipOffsetsMs
        )
    }

    fun formatPromoCountdown(remainingMs: Long): String {
        val totalSeconds = ((remainingMs.coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
        val days = totalSeconds / 86_400L
        val hours = (totalSeconds % 86_400L) / 3_600L
        val mins = (totalSeconds % 3_600L) / 60L
        val secs = totalSeconds % 60L
        return if (days > 0L) {
            "${days}d %02d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%02d:%02d:%02d".format(hours, mins, secs)
        }
    }

    fun formatBreakCountdown(remainingBreakMs: Long): String {
        val totalSeconds = ((remainingBreakMs.coerceAtLeast(0L) + 999L) / 1000L).coerceAtLeast(0L)
        val mins = totalSeconds / 60L
        val secs = totalSeconds % 60L
        return "%02d:%02d".format(mins, secs)
    }

    fun serializeScheduledSlots(slots: List<ZingTvScheduledSlot>): String {
        val arr = JSONArray()
        for (slot in slots.sortedBy { it.alignedStartEpochMs }) {
            val v = slot.video
            val obj = JSONObject().apply {
                put("id", slot.id)
                put("contentType", slot.contentType.name)
                put("requestedStartEpochMs", slot.requestedStartEpochMs)
                put("alignedStartEpochMs", slot.alignedStartEpochMs)
                put("totalBroadcastDurationMs", slot.totalBroadcastDurationMs)
                put("showPromoAndCountdown", slot.showPromoAndCountdown)
                put("videoId", v.id)
                put("title", v.title)
                put("folderName", v.folderName)
                put("isRecent", v.isRecent)
                put("mediaUrl", v.mediaUrl)
                put("durationSec", v.durationSec)
                put("durationText", v.durationText)
                put("hasKnownDuration", v.hasKnownDuration)
                put("fallbackCaption", v.fallbackCaption)
                put("aspectHintPortrait", v.aspectHintPortrait)
                put("isDeviceVideo", v.isDeviceVideo)
                put("relativePath", v.relativePath ?: JSONObject.NULL)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    fun deserializeScheduledSlots(raw: String?): List<ZingTvScheduledSlot> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            val result = ArrayList<ZingTvScheduledSlot>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val mediaUrl = obj.optString("mediaUrl")
                if (id.isBlank() || mediaUrl.isBlank()) continue

                val typeName = obj.optString("contentType", ZingTvContentType.TV_SHOW.name)
                val type = ZingTvContentType.entries.firstOrNull { it.name == typeName }
                    ?: ZingTvContentType.TV_SHOW

                val videoId = obj.optString("videoId", id)
                val title = obj.optString("title", "Scheduled Broadcast")
                val durSec = obj.optLong("durationSec", 0L).coerceAtLeast(0L)
                val durText = obj.optString("durationText", formatDurationClock(durSec))
                val isDevice = obj.optBoolean("isDeviceVideo", true)
                val hasKnownDuration = obj.optBoolean("hasKnownDuration", durSec > 0L)
                val thumbnail = if (isDevice) {
                    ThumbnailSource.LocalVideoUri(Uri.parse(mediaUrl))
                } else {
                    ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO)
                }
                val relPath = if (obj.isNull("relativePath")) null else obj.optString("relativePath").takeIf { it.isNotBlank() }

                val video = VideoItem(
                    id = videoId,
                    title = title,
                    folderName = obj.optString("folderName", "TV Shows"),
                    isRecent = obj.optBoolean("isRecent", true),
                    durationSec = durSec,
                    durationText = durText,
                    aspectHintPortrait = obj.optBoolean("aspectHintPortrait", false),
                    mediaUrl = mediaUrl,
                    thumbnail = thumbnail,
                    fallbackCaption = obj.optString("fallbackCaption", title),
                    isDeviceVideo = isDevice,
                    hasKnownDuration = hasKnownDuration,
                    relativePath = relPath
                )

                result.add(
                    ZingTvScheduledSlot(
                        id = id,
                        video = video,
                        contentType = type,
                        requestedStartEpochMs = obj.optLong("requestedStartEpochMs", 0L),
                        alignedStartEpochMs = obj.optLong("alignedStartEpochMs", 0L),
                        totalBroadcastDurationMs = obj.optLong(
                            "totalBroadcastDurationMs",
                            totalBroadcastSlotDurationMs(video, type)
                        ).coerceAtLeast(1_000L),
                        showPromoAndCountdown = obj.optBoolean("showPromoAndCountdown", false)
                    )
                )
            }
            result.sortedBy { it.alignedStartEpochMs }
        }.getOrElse { emptyList() }
    }

    fun serializeBreakPromoCampaign(campaign: ZingTvBreakPromoCampaign?): String {
        if (campaign == null) return ""
        val v = campaign.video
        return JSONObject().apply {
            put("id", campaign.id)
            put("promoDurationMs", campaign.promoDurationMs)
            put("startedAtEpochMs", campaign.startedAtEpochMs)
            put("durationDays", campaign.durationDays)
            put("expiresAtEpochMs", campaign.expiresAtEpochMs)
            put("videoId", v.id)
            put("title", v.title)
            put("folderName", v.folderName)
            put("isRecent", v.isRecent)
            put("mediaUrl", v.mediaUrl)
            put("durationSec", v.durationSec)
            put("durationText", v.durationText)
            put("hasKnownDuration", v.hasKnownDuration)
            put("fallbackCaption", v.fallbackCaption)
            put("aspectHintPortrait", v.aspectHintPortrait)
            put("isDeviceVideo", v.isDeviceVideo)
            put("relativePath", v.relativePath ?: JSONObject.NULL)
        }.toString()
    }

    fun deserializeBreakPromoCampaign(raw: String?): ZingTvBreakPromoCampaign? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id")
            val mediaUrl = obj.optString("mediaUrl")
            val durationDays = obj.optInt("durationDays", 0)
            if (id.isBlank() || mediaUrl.isBlank() || durationDays < 1) return null

            val videoId = obj.optString("videoId", id)
            val title = obj.optString("title", "Channel Promo")
            val durSec = obj.optLong("durationSec", 30L).coerceAtLeast(0L)
            val durText = obj.optString("durationText", formatDurationClock(durSec))
            val isDevice = obj.optBoolean("isDeviceVideo", true)
            val hasKnownDuration = obj.optBoolean("hasKnownDuration", durSec > 0L)
            val thumbnail = if (isDevice) {
                ThumbnailSource.LocalVideoUri(Uri.parse(mediaUrl))
            } else {
                ThumbnailSource.CanvasArt(ProceduralScene.GENERIC_VIDEO)
            }
            val relPath = if (obj.isNull("relativePath")) null else obj.optString("relativePath").takeIf { it.isNotBlank() }

            val video = VideoItem(
                id = videoId,
                title = title,
                folderName = obj.optString("folderName", "Promo"),
                isRecent = obj.optBoolean("isRecent", true),
                durationSec = durSec,
                durationText = durText,
                aspectHintPortrait = obj.optBoolean("aspectHintPortrait", false),
                mediaUrl = mediaUrl,
                thumbnail = thumbnail,
                fallbackCaption = obj.optString("fallbackCaption", title),
                isDeviceVideo = isDevice,
                hasKnownDuration = hasKnownDuration,
                relativePath = relPath
            )
            val startedAt = obj.optLong("startedAtEpochMs", 0L)
            val expiresAt = obj.optLong("expiresAtEpochMs", startedAt + durationDays * DAY_MILLIS)
            val promoDurationMs = obj.optLong(
                "promoDurationMs",
                if (durSec > 0L) durSec * 1000L else 30_000L
            ).coerceAtLeast(1_000L)

            ZingTvBreakPromoCampaign(
                id = id,
                video = video,
                promoDurationMs = promoDurationMs,
                startedAtEpochMs = startedAt,
                durationDays = durationDays,
                expiresAtEpochMs = expiresAt
            )
        }.getOrNull()
    }

    private fun pickDailyMovie(movies: List<VideoItem>, dayKey: Long): VideoItem {
        val idx = (((dayKey % movies.size) + movies.size) % movies.size).toInt()
        return movies[idx]
    }

    private fun eightPmEpochMsForDay(source: Calendar): Long {
        return (source.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 20)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun midnightEpochMsForDay(source: Calendar): Long {
        return (source.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun calendarDayKey(cal: Calendar): Long {
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        return year.toLong() * 400L + dayOfYear.toLong()
    }
}
