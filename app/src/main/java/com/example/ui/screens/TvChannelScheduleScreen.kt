package com.example.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.VideoItem
import com.example.model.ZingTvContentType
import com.example.model.ZingTvScheduledSlot
import com.example.model.ZingTvScheduler
import com.example.ui.ZingUiState
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
import com.example.ui.theme.VioletBright
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun TvChannelScheduleOverlay(
    uiState: ZingUiState,
    nowEpochMs: Long,
    timeZone: TimeZone,
    onClose: () -> Unit,
    onImportGalleryUri: (Uri, (VideoItem) -> Unit) -> Unit,
    onScheduleVideo: (VideoItem, Long) -> ZingTvScheduledSlot?,
    onRemoveScheduledSlot: (String) -> Unit
) {
    val context = LocalContext.current
    val customSlots = uiState.preferences.zingTvScheduledSlots
    val library = uiState.zingTvLibrary

    val galleryCandidates = remember(uiState.tvShowVideos, uiState.movieVideos, uiState.videos) {
        val seen = HashSet<String>()
        buildList {
            for (v in uiState.movieVideos + uiState.tvShowVideos + uiState.videos) {
                if (seen.add(v.id)) add(v)
            }
        }
    }

    var pickedCustomVideo by remember { mutableStateOf<VideoItem?>(null) }
    var selectedVideoId by remember(galleryCandidates) {
        mutableStateOf(pickedCustomVideo?.id ?: galleryCandidates.firstOrNull()?.id)
    }
    val selectedVideo: VideoItem? = pickedCustomVideo
        ?.takeIf { it.id == selectedVideoId }
        ?: galleryCandidates.firstOrNull { it.id == selectedVideoId }
        ?: galleryCandidates.firstOrNull()

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportGalleryUri(uri) { imported ->
                pickedCustomVideo = imported
                selectedVideoId = imported.id
            }
        }
    }

    val selectedContentType = remember(selectedVideo) {
        selectedVideo?.let(ZingTvScheduler::classifyForCustomSchedule) ?: ZingTvContentType.TV_SHOW
    }
    val selectedSlotDurationMs = remember(selectedVideo, selectedContentType) {
        if (selectedVideo != null) {
            ZingTvScheduler.totalBroadcastSlotDurationMs(selectedVideo, selectedContentType)
        } else {
            1_800_000L
        }
    }

    val activeWindow = uiState.zingTvActiveWindow ?: remember(nowEpochMs, library, customSlots, timeZone) {
        ZingTvScheduler.resolveActiveWindowAt(nowEpochMs, library, customSlots, timeZone)
    }
    val earliestAllowedMs = remember(nowEpochMs, library, customSlots, timeZone) {
        ZingTvScheduler.earliestSchedulableEpochMs(nowEpochMs, library, customSlots, timeZone)
    }

    val todayStartMs = remember(nowEpochMs, timeZone) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = nowEpochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var selectedDayOffset by remember { mutableIntStateOf(0) }
    val selectedDayStartMs = remember(todayStartMs, selectedDayOffset, timeZone) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = todayStartMs
            add(Calendar.DAY_OF_YEAR, selectedDayOffset.coerceAtLeast(0))
        }.timeInMillis
    }

    val upcomingDaySlots = remember(
        selectedDayStartMs,
        selectedSlotDurationMs,
        nowEpochMs,
        library,
        customSlots,
        timeZone
    ) {
        ZingTvScheduler.upcomingSchedulableSlotTimesForDay(
            dayStartEpochMs = selectedDayStartMs,
            newSlotDurationMs = selectedSlotDurationMs,
            nowEpochMs = nowEpochMs,
            library = library,
            existingCustomSlots = customSlots,
            timeZone = timeZone
        )
    }

    var requestedTargetMs by remember(selectedDayStartMs, earliestAllowedMs) {
        mutableLongStateOf(
            upcomingDaySlots.firstOrNull() ?: maxOf(selectedDayStartMs, earliestAllowedMs)
        )
    }

    LaunchedEffect(upcomingDaySlots, earliestAllowedMs) {
        if (requestedTargetMs < earliestAllowedMs && upcomingDaySlots.isNotEmpty()) {
            requestedTargetMs = upcomingDaySlots.first()
        }
    }

    val alignedPreviewMs = remember(
        requestedTargetMs,
        selectedSlotDurationMs,
        nowEpochMs,
        library,
        customSlots,
        timeZone
    ) {
        ZingTvScheduler.alignCustomSlotStart(
            requestedStartEpochMs = requestedTargetMs,
            newSlotDurationMs = selectedSlotDurationMs,
            nowEpochMs = nowEpochMs,
            library = library,
            existingCustomSlots = customSlots,
            timeZone = timeZone
        )
    }

    val timeFmt = remember(timeZone) {
        SimpleDateFormat("h:mm a", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val dateTimeFmt = remember(timeZone) {
        SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val dayChipFmt = remember(timeZone) {
        SimpleDateFormat("MMM d", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val upcomingScheduledList = remember(customSlots, nowEpochMs) {
        customSlots.filter { it.endEpochMs > nowEpochMs }.sortedBy { it.alignedStartEpochMs }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBase.copy(alpha = 0.99f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("tv_channel_schedule_overlay"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("tv_schedule_close_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = TextWhite
                    )
                }
                Icon(
                    imageVector = Icons.Filled.LiveTv,
                    contentDescription = null,
                    tint = CyanAccent,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.tv_channel_schedule_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize()
                .testTag("tv_schedule_list"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Active broadcast lock status (past and active time slots hidden / protected from override)
            item(key = "active_lock_banner") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSlate)
                        .border(1.dp, GoldHdLight.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                        .testTag("tv_schedule_active_lock_card"),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lock,
                            contentDescription = null,
                            tint = GoldHdLight,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (activeWindow != null) {
                                "Airing Now: ${activeWindow.program.title}"
                            } else {
                                "Zing TV Live Broadcast"
                            },
                            color = TextWhite,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = if (activeWindow != null) {
                            "Active slot finishes at ${timeFmt.format(Date(activeWindow.endEpochMs))}. Past and currently airing times are hidden so your program never cuts an airing show."
                        } else {
                            "Only upcoming time slots can be scheduled. New schedules align cleanly without cutting active videos."
                        },
                        color = TextSlate,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            // Step 1: Select Video (Movie / TV Show) from Device Gallery
            item(key = "pick_video_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSlate)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "1. Pick Video from Gallery",
                                color = TextWhite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                            Text(
                                text = "Select a movie, TV show, or browse gallery",
                                color = TextSlate,
                                fontSize = 11.5.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(IndigoCore)
                                .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                .clickable {
                                    mediaPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                }
                                .padding(horizontal = 12.dp, vertical = 8.dp)
                                .testTag("tv_schedule_browse_gallery_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PhotoLibrary,
                                    contentDescription = "Browse gallery video",
                                    tint = TextWhite,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Gallery",
                                    color = TextWhite,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    val selectableList = remember(pickedCustomVideo, galleryCandidates) {
                        buildList {
                            pickedCustomVideo?.let { add(it) }
                            galleryCandidates.forEach { candidate ->
                                if (candidate.id != pickedCustomVideo?.id) add(candidate)
                            }
                        }
                    }

                    if (selectableList.isEmpty()) {
                        Text(
                            text = "Tap Gallery above to choose a video to broadcast on Zing TV.",
                            color = TextSlate,
                            fontSize = 12.5.sp
                        )
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(selectableList, key = { it.id }) { video ->
                                val isSelected = selectedVideo?.id == video.id
                                val isMovie = ZingTvScheduler.classifyForCustomSchedule(video) == ZingTvContentType.MOVIE
                                Column(
                                    modifier = Modifier
                                        .width(170.dp)
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (isSelected) IndigoDeep else CardDark)
                                        .border(
                                            1.dp,
                                            if (isSelected) CyanAccent else SubtleStroke,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .clickable { selectedVideoId = video.id }
                                        .padding(10.dp)
                                        .testTag("tv_schedule_video_item_${video.id}"),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isMovie) Icons.Filled.Movie else Icons.Filled.LiveTv,
                                            contentDescription = null,
                                            tint = if (isSelected) CyanAccent else GoldHdLight,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = if (isMovie) "MOVIE" else "TV SHOW",
                                            color = if (isSelected) CyanAccent else GoldHdLight,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                    Text(
                                        text = video.title,
                                        color = TextWhite,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = video.durationText,
                                        color = TextSlate,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Step 2: Choose Upcoming Date & Cut-Free Time Slot
            item(key = "pick_datetime_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSlate)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2. Target Date & Upcoming Time",
                            color = TextWhite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable {
                                    val cal = Calendar.getInstance(timeZone).apply {
                                        timeInMillis = selectedDayStartMs
                                    }
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            val chosenDayMs = Calendar.getInstance(timeZone).apply {
                                                set(year, month, dayOfMonth, 0, 0, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            val diffDays = ((chosenDayMs - todayStartMs) / 86_400_000L)
                                                .toInt()
                                                .coerceAtLeast(0)
                                            selectedDayOffset = diffDays
                                            val chosenCal = Calendar.getInstance(timeZone).apply {
                                                timeInMillis = requestedTargetMs
                                            }
                                            val targetCal = Calendar.getInstance(timeZone).apply {
                                                set(
                                                    year,
                                                    month,
                                                    dayOfMonth,
                                                    chosenCal.get(Calendar.HOUR_OF_DAY),
                                                    chosenCal.get(Calendar.MINUTE),
                                                    0
                                                )
                                                set(Calendar.MILLISECOND, 0)
                                            }
                                            requestedTargetMs = maxOf(targetCal.timeInMillis, earliestAllowedMs)
                                        },
                                        cal.get(Calendar.YEAR),
                                        cal.get(Calendar.MONTH),
                                        cal.get(Calendar.DAY_OF_MONTH)
                                    ).apply {
                                        datePicker.minDate = todayStartMs
                                    }.show()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("tv_schedule_pick_date_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "Choose target date",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text("Date", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Upcoming Dates Only (Today .. +5 Days; past dates hidden)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(6) { offset ->
                            val chipMs = Calendar.getInstance(timeZone).apply {
                                timeInMillis = todayStartMs
                                add(Calendar.DAY_OF_YEAR, offset)
                            }.timeInMillis
                            val label = when (offset) {
                                0 -> "Today"
                                1 -> "Tomorrow"
                                else -> dayChipFmt.format(Date(chipMs))
                            }
                            val selected = selectedDayOffset == offset
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) IndigoCore else CardDark)
                                    .border(1.dp, if (selected) CyanAccent else SubtleStroke, RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedDayOffset = offset
                                        val prevTime = Calendar.getInstance(timeZone).apply {
                                            timeInMillis = requestedTargetMs
                                        }
                                        val nextCal = Calendar.getInstance(timeZone).apply {
                                            timeInMillis = chipMs
                                            set(Calendar.HOUR_OF_DAY, prevTime.get(Calendar.HOUR_OF_DAY))
                                            set(Calendar.MINUTE, prevTime.get(Calendar.MINUTE))
                                        }
                                        requestedTargetMs = maxOf(nextCal.timeInMillis, earliestAllowedMs)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("tv_schedule_date_chip_$offset"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Open Upcoming Slots (Active/Past Hidden)",
                            color = TextSlate,
                            fontSize = 11.5.sp
                        )
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable {
                                    val cal = Calendar.getInstance(timeZone).apply {
                                        timeInMillis = alignedPreviewMs
                                    }
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            val chosen = Calendar.getInstance(timeZone).apply {
                                                timeInMillis = selectedDayStartMs
                                                set(Calendar.HOUR_OF_DAY, hourOfDay)
                                                set(Calendar.MINUTE, minute)
                                                set(Calendar.SECOND, 0)
                                                set(Calendar.MILLISECOND, 0)
                                            }.timeInMillis
                                            requestedTargetMs = maxOf(chosen, earliestAllowedMs)
                                        },
                                        cal.get(Calendar.HOUR_OF_DAY),
                                        cal.get(Calendar.MINUTE),
                                        false
                                    ).show()
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("tv_schedule_pick_time_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = "Choose target time",
                                    tint = CyanAccent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text("Custom Time", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (upcomingDaySlots.isEmpty()) {
                        Text(
                            text = "Today's active broadcast finishes after midnight — pick Tomorrow or another upcoming date.",
                            color = GoldHdLight,
                            fontSize = 12.sp
                        )
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            itemsIndexed(upcomingDaySlots) { idx, slotMs ->
                                val selected = kotlin.math.abs(alignedPreviewMs - slotMs) < 30_000L
                                val prefix = if (selectedDayOffset == 0 && idx == 0 && activeWindow != null) {
                                    "After Show • "
                                } else {
                                    ""
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) VioletBright.copy(alpha = 0.28f) else CardDark)
                                        .border(
                                            1.dp,
                                            if (selected) CyanAccent else SubtleStroke,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { requestedTargetMs = slotMs }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("tv_schedule_slot_chip_$idx"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$prefix${timeFmt.format(Date(slotMs))}",
                                        color = TextWhite,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }

                    // Live Aligned Broadcast Window Readout
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CardDark)
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Aligned Air Time: ${dateTimeFmt.format(Date(alignedPreviewMs))} – ${timeFmt.format(Date(alignedPreviewMs + selectedSlotDurationMs))}",
                            color = CyanAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("tv_schedule_aligned_preview")
                        )
                        if (alignedPreviewMs > requestedTargetMs + 60_000L) {
                            Text(
                                text = "Shifted after active broadcast finishes so nothing plays cut in half.",
                                color = GoldHdLight,
                                fontSize = 11.sp
                            )
                        } else {
                            Text(
                                text = "Plays in full without interrupting any live broadcast, then returns smoothly to regular TV.",
                                color = TextSlate,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val targetVideo = selectedVideo ?: return@Button
                            onScheduleVideo(targetVideo, requestedTargetMs)
                        },
                        enabled = selectedVideo != null,
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .testTag("tv_schedule_confirm_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedVideo != null) {
                                "Schedule \"${selectedVideo.title}\" on Zing TV"
                            } else {
                                "Select a Video to Schedule"
                            },
                            color = TextWhite,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Section 3: Scheduled Queue
            if (upcomingScheduledList.isNotEmpty()) {
                item(key = "scheduled_list_header") {
                    Text(
                        text = "Upcoming Channel Schedule (${upcomingScheduledList.size})",
                        color = TextWhite,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                items(upcomingScheduledList, key = { it.id }) { slot ->
                    val isCurrentlyAiring = nowEpochMs in slot.alignedStartEpochMs until slot.endEpochMs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardSlate)
                            .border(
                                1.dp,
                                if (isCurrentlyAiring) CyanAccent else SubtleStroke,
                                RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                            .testTag("tv_schedule_upcoming_item_${slot.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = slot.video.title,
                                color = TextWhite,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dateTimeFmt.format(Date(slot.alignedStartEpochMs))} – ${timeFmt.format(Date(slot.endEpochMs))}",
                                color = CyanAccent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (isCurrentlyAiring) {
                            Text(
                                text = "AIRING NOW",
                                color = GoldHdLight,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        } else {
                            IconButton(
                                onClick = { onRemoveScheduledSlot(slot.id) },
                                modifier = Modifier.testTag("tv_schedule_remove_${slot.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = "Cancel scheduled broadcast",
                                    tint = TextSlate
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
