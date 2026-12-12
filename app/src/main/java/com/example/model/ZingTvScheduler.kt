package com.example.model

import java.util.Calendar
import java.util.TimeZone

enum class ZingTvContentType {
    TV_SHOW,
    MOVIE
}

data class ZingTvLibrary(
    val tvShows: List<VideoItem>,
    val movies: List<VideoItem>
)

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
        val completedBreaksInProgram: Int
    ) : ZingTvBroadcastSnapshot

    data class CommercialBreak(
        val program: VideoItem,
        val contentType: ZingTvContentType,
        override val isMovieSlot: Boolean,
        val pausedContentPositionMs: Long,
        val contentDurationMs: Long,
        val remainingBreakMs: Long,
        val breakNumber: Int,
        val totalBreaksInProgram: Int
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
    private const val TARGET_CONTENT_CHUNK_SEC: Long = 540L // ~9 minutes between commercial breaks
    private const val DEFAULT_TV_FALLBACK_SEC: Long = 1800L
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

    fun totalBroadcastSlotDurationMs(
        video: VideoItem,
        type: ZingTvContentType
    ): Long {
        val contentSec = effectiveContentDurationSec(video, type)
        val breakCount = computeBreakPointsSec(contentSec).size
        return contentSec * 1000L + breakCount * COMMERCIAL_BREAK_DURATION_MS
    }

    fun resolveAt(
        nowEpochMs: Long,
        library: ZingTvLibrary,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ZingTvBroadcastSnapshot {
        val movies = library.movies
        val tvShows = library.tvShows

        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
        }
        val today2000Ms = eightPmEpochMsForDay(todayCal)
        val todayDayKey = calendarDayKey(todayCal)

        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val yesterday2000Ms = eightPmEpochMsForDay(yesterdayCal)
        val yesterdayDayKey = calendarDayKey(yesterdayCal)

        var lastMovieEndAnchorMs: Long? = null

        if (movies.isNotEmpty()) {
            // Check yesterday's 8:00 PM movie in case a long feature runs past midnight
            val yesterdayMovie = pickDailyMovie(movies, yesterdayDayKey)
            val yesterdaySlotMs = totalBroadcastSlotDurationMs(yesterdayMovie, ZingTvContentType.MOVIE)
            val yesterdayMovieEndMs = yesterday2000Ms + yesterdaySlotMs
            if (nowEpochMs in yesterday2000Ms until yesterdayMovieEndMs) {
                return resolveSlotState(
                    program = yesterdayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    elapsedInSlotMs = nowEpochMs - yesterday2000Ms,
                    upNextTitle = tvShows.firstOrNull()?.title
                )
            }

            // Check today's 8:00 PM (20:00) movie window
            val todayMovie = pickDailyMovie(movies, todayDayKey)
            val todaySlotMs = totalBroadcastSlotDurationMs(todayMovie, ZingTvContentType.MOVIE)
            val todayMovieEndMs = today2000Ms + todaySlotMs
            if (nowEpochMs in today2000Ms until todayMovieEndMs) {
                return resolveSlotState(
                    program = todayMovie,
                    contentType = ZingTvContentType.MOVIE,
                    isMovieSlot = true,
                    elapsedInSlotMs = nowEpochMs - today2000Ms,
                    upNextTitle = tvShows.firstOrNull()?.title
                )
            }

            lastMovieEndAnchorMs = when {
                nowEpochMs >= todayMovieEndMs -> todayMovieEndMs
                nowEpochMs >= yesterdayMovieEndMs -> yesterdayMovieEndMs
                else -> 0L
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
        val loopAnchorMs = (lastMovieEndAnchorMs ?: 0L).coerceAtMost(nowEpochMs)
        val rawElapsedSinceAnchor = (nowEpochMs - loopAnchorMs).coerceAtLeast(0L)
        var loopPosMs = rawElapsedSinceAnchor % totalLoopDurationMs

        for (idx in tvSlots.indices) {
            val (show, slotDurMs) = tvSlots[idx]
            if (loopPosMs < slotDurMs || idx == tvSlots.lastIndex) {
                val upNext = if (tvShows.size > 1) {
                    tvShows[(idx + 1) % tvShows.size].title
                } else {
                    show.title
                }
                return resolveSlotState(
                    program = show,
                    contentType = ZingTvContentType.TV_SHOW,
                    isMovieSlot = false,
                    elapsedInSlotMs = loopPosMs.coerceIn(0L, slotDurMs - 1L),
                    upNextTitle = upNext
                )
            }
            loopPosMs -= slotDurMs
        }

        return resolveSlotState(
            program = tvShows.first(),
            contentType = ZingTvContentType.TV_SHOW,
            isMovieSlot = false,
            elapsedInSlotMs = 0L,
            upNextTitle = tvShows.getOrNull(1)?.title ?: tvShows.first().title
        )
    }

    private fun resolveSlotState(
        program: VideoItem,
        contentType: ZingTvContentType,
        isMovieSlot: Boolean,
        elapsedInSlotMs: Long,
        upNextTitle: String?
    ): ZingTvBroadcastSnapshot {
        val contentDurationSec = effectiveContentDurationSec(program, contentType)
        val contentDurationMs = contentDurationSec * 1000L
        val breakPointsMs = computeBreakPointsSec(contentDurationSec).map { it * 1000L }

        var cursorContentMs = 0L
        var cursorSlotMs = 0L
        var completedBreaks = 0

        for ((index, breakContentMs) in breakPointsMs.withIndex()) {
            val chunkMs = (breakContentMs - cursorContentMs).coerceAtLeast(0L)
            if (elapsedInSlotMs < cursorSlotMs + chunkMs) {
                val contentOffsetMs = cursorContentMs + (elapsedInSlotMs - cursorSlotMs)
                return ZingTvBroadcastSnapshot.Playing(
                    program = program,
                    contentType = contentType,
                    isMovieSlot = isMovieSlot,
                    contentPositionMs = contentOffsetMs.coerceIn(0L, contentDurationMs),
                    contentDurationMs = contentDurationMs,
                    upNextTitle = upNextTitle,
                    totalBreaksInProgram = breakPointsMs.size,
                    completedBreaksInProgram = completedBreaks
                )
            }
            cursorSlotMs += chunkMs
            cursorContentMs = breakContentMs

            if (elapsedInSlotMs < cursorSlotMs + COMMERCIAL_BREAK_DURATION_MS) {
                val remainingBreakMs = (cursorSlotMs + COMMERCIAL_BREAK_DURATION_MS - elapsedInSlotMs)
                    .coerceIn(1L, COMMERCIAL_BREAK_DURATION_MS)
                return ZingTvBroadcastSnapshot.CommercialBreak(
                    program = program,
                    contentType = contentType,
                    isMovieSlot = isMovieSlot,
                    pausedContentPositionMs = breakContentMs,
                    contentDurationMs = contentDurationMs,
                    remainingBreakMs = remainingBreakMs,
                    breakNumber = index + 1,
                    totalBreaksInProgram = breakPointsMs.size
                )
            }
            cursorSlotMs += COMMERCIAL_BREAK_DURATION_MS
            completedBreaks += 1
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

    fun formatBreakCountdown(remainingBreakMs: Long): String {
        val totalSeconds = ((remainingBreakMs.coerceAtLeast(0L) + 999L) / 1000L)
            .coerceIn(0L, COMMERCIAL_BREAK_DURATION_SEC)
        val mins = totalSeconds / 60L
        val secs = totalSeconds % 60L
        return "%02d:%02d".format(mins, secs)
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

    private fun calendarDayKey(cal: Calendar): Long {
        val year = cal.get(Calendar.YEAR)
        val dayOfYear = cal.get(Calendar.DAY_OF_YEAR)
        return year.toLong() * 400L + dayOfYear.toLong()
    }
}
