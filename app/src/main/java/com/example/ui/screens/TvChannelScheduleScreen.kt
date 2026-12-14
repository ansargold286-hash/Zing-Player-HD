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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.VideoItem
import com.example.model.ZingTvBreakPromoCampaign
import com.example.model.ZingTvContentType
import com.example.model.ZingTvScheduledSlot
import com.example.model.ZingTvScheduler
import com.example.ui.ZingUiState
import com.example.ui.components.rememberZingScreenProfile
import com.example.ui.remote.RemoteControlUiState
import com.example.ui.theme.CardDark
import com.example.ui.theme.CardSlate
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.GoldHdLight
import com.example.ui.theme.IndigoCore
import com.example.ui.theme.IndigoDeep
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SubtleStroke
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextWhite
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
    onScheduleVideo: (VideoItem, Long, Boolean) -> ZingTvScheduledSlot?,
    onRemoveScheduledSlot: (String) -> Unit,
    onScheduleBreakPromo: (VideoItem, Int) -> ZingTvBreakPromoCampaign? = { _, _ -> null },
    onClearBreakPromo: () -> Unit = {},
    remoteUiState: RemoteControlUiState = RemoteControlUiState()
) {
    val profile = rememberZingScreenProfile()
    val context = LocalContext.current
    val customSlots = uiState.preferences.zingTvScheduledSlots
    val library = uiState.zingTvLibrary
    val activeBreakPromo = uiState.preferences.zingTvBreakPromo?.takeIf { it.isActiveAt(nowEpochMs) }

    var showPromoCampaignPanel by remember { mutableStateOf(false) }
    var pickedPromoVideo by remember { mutableStateOf<VideoItem?>(null) }
    var selectedPromoVideoId by remember(activeBreakPromo?.video?.id) {
        mutableStateOf(activeBreakPromo?.video?.id)
    }
    var selectedPromoDaysPreset by remember { mutableIntStateOf(activeBreakPromo?.durationDays ?: 1) }
    var isCustomPromoDaysSelected by remember {
        val d = activeBreakPromo?.durationDays ?: 1
        mutableStateOf(d != 1 && d != 3 && d != 7 && d != 30)
    }
    var customPromoDaysInput by remember {
        mutableStateOf((activeBreakPromo?.durationDays ?: 5).coerceAtLeast(1).toString())
    }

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

    val promoMediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportGalleryUri(uri) { imported ->
                pickedPromoVideo = imported
                selectedPromoVideoId = imported.id
                showPromoCampaignPanel = true
            }
        }
    }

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

    val promoCandidateList = remember(pickedPromoVideo, galleryCandidates, activeBreakPromo) {
        buildList {
            pickedPromoVideo?.let { add(it) }
            activeBreakPromo?.video?.let { promoVid ->
                if (none { it.id == promoVid.id }) add(promoVid)
            }
            galleryCandidates.forEach { candidate ->
                if (none { it.id == candidate.id }) add(candidate)
            }
        }
    }
    val selectedPromoVideo: VideoItem? = pickedPromoVideo
        ?.takeIf { it.id == selectedPromoVideoId }
        ?: promoCandidateList.firstOrNull { it.id == selectedPromoVideoId }
        ?: promoCandidateList.firstOrNull()
    val effectivePromoDays = if (isCustomPromoDaysSelected) {
        (customPromoDaysInput.toIntOrNull() ?: 1).coerceIn(1, 3650)
    } else {
        selectedPromoDaysPreset.coerceIn(1, 3650)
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

    // Custom HH:MM:SS + AM/PM state seeded right after the currently busy broadcast window
    val initialCal = remember(earliestAllowedMs, timeZone) {
        Calendar.getInstance(timeZone).apply {
            timeInMillis = earliestAllowedMs
        }
    }
    var hourInput by remember {
        mutableStateOf(
            "%02d".format(
                Locale.US,
                initialCal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
            )
        )
    }
    var minuteInput by remember {
        mutableStateOf("%02d".format(Locale.US, initialCal.get(Calendar.MINUTE)))
    }
    var secondInput by remember {
        mutableStateOf("%02d".format(Locale.US, initialCal.get(Calendar.SECOND)))
    }
    var isPm by remember {
        mutableStateOf(initialCal.get(Calendar.AM_PM) == Calendar.PM)
    }
    var showPromoAndCountdown by remember { mutableStateOf(false) }

    fun applyEpochToTimeFields(epochMs: Long) {
        val c = Calendar.getInstance(timeZone).apply { timeInMillis = epochMs }
        val dayDiff = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis.let { ((it - todayStartMs) / 86_400_000L).toInt().coerceAtLeast(0) }
        selectedDayOffset = dayDiff
        hourInput = "%02d".format(Locale.US, c.get(Calendar.HOUR).let { if (it == 0) 12 else it })
        minuteInput = "%02d".format(Locale.US, c.get(Calendar.MINUTE))
        secondInput = "%02d".format(Locale.US, c.get(Calendar.SECOND))
        isPm = c.get(Calendar.AM_PM) == Calendar.PM
    }

    fun computeTargetEpochMs(
        dayBaseMs: Long,
        hText: String,
        mText: String,
        sText: String,
        pmFlag: Boolean
    ): Long {
        val parsedHour = (hText.toIntOrNull() ?: 12).coerceIn(1, 12)
        val parsedMin = (mText.toIntOrNull() ?: 0).coerceIn(0, 59)
        val parsedSec = (sText.toIntOrNull() ?: 0).coerceIn(0, 59)
        val hour24 = when {
            pmFlag && parsedHour < 12 -> parsedHour + 12
            !pmFlag && parsedHour == 12 -> 0
            else -> parsedHour
        }
        return Calendar.getInstance(timeZone).apply {
            timeInMillis = dayBaseMs
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, parsedMin)
            set(Calendar.SECOND, parsedSec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    var requestedTargetMs by remember {
        mutableLongStateOf(earliestAllowedMs)
    }

    LaunchedEffect(selectedDayStartMs, hourInput, minuteInput, secondInput, isPm) {
        requestedTargetMs = computeTargetEpochMs(
            dayBaseMs = selectedDayStartMs,
            hText = hourInput,
            mText = minuteInput,
            sText = secondInput,
            pmFlag = isPm
        )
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

    val timeSecFmt = remember(timeZone) {
        SimpleDateFormat("h:mm:ss a", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val dateTimeSecFmt = remember(timeZone) {
        SimpleDateFormat("MMM d, h:mm:ss a", Locale.getDefault()).apply { this.timeZone = timeZone }
    }
    val dayChipFmt = remember(timeZone) {
        SimpleDateFormat("MMM d", Locale.getDefault()).apply { this.timeZone = timeZone }
    }

    val upcomingScheduledList = remember(customSlots, nowEpochMs) {
        customSlots.filter { it.endEpochMs > nowEpochMs }.sortedBy { it.alignedStartEpochMs }
    }

    val selectableList = remember(pickedCustomVideo, galleryCandidates) {
        buildList {
            pickedCustomVideo?.let { add(it) }
            galleryCandidates.forEach { candidate ->
                if (candidate.id != pickedCustomVideo?.id) add(candidate)
            }
        }
    }

    LaunchedEffect(remoteUiState.isRemoteModeActive, remoteUiState.scheduleVideoIndex, selectableList.size) {
        if (remoteUiState.isRemoteModeActive && selectableList.isNotEmpty()) {
            val idx = remoteUiState.scheduleVideoIndex.coerceIn(0, selectableList.lastIndex)
            selectedVideoId = selectableList[idx].id
        }
    }

    LaunchedEffect(remoteUiState.isRemoteModeActive, remoteUiState.scheduleDateIndex) {
        if (remoteUiState.isRemoteModeActive) {
            val offset = remoteUiState.scheduleDateIndex.coerceIn(0, 5)
            if (selectedDayOffset != offset) {
                selectedDayOffset = offset
            }
        }
    }

    LaunchedEffect(remoteUiState.isRemoteModeActive, remoteUiState.scheduleSlotIndex) {
        if (remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 3) {
            val steppedMs = earliestAllowedMs + remoteUiState.scheduleSlotIndex * 60_000L
            applyEpochToTimeFields(steppedMs)
        }
    }

    LaunchedEffect(remoteUiState.scheduleGallerySignalTick) {
        if (remoteUiState.scheduleGallerySignalTick > 0) {
            mediaPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
            )
        }
    }

    LaunchedEffect(remoteUiState.schedulePromoToggleSignalTick) {
        if (remoteUiState.schedulePromoToggleSignalTick > 0) {
            showPromoAndCountdown = !showPromoAndCountdown
        }
    }

    LaunchedEffect(remoteUiState.scheduleConfirmSignalTick) {
        if (remoteUiState.scheduleConfirmSignalTick > 0) {
            val targetVideo = selectedVideo
            if (targetVideo != null) {
                onScheduleVideo(targetVideo, requestedTargetMs, showPromoAndCountdown)
            }
        }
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
                .widthIn(max = profile.maxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = profile.horizontalPadding, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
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
                    modifier = Modifier.size((20f * profile.iconScale).dp)
                )
                Text(
                    text = stringResource(R.string.tv_channel_schedule_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            showPromoCampaignPanel -> IndigoCore
                            activeBreakPromo != null -> IndigoDeep
                            else -> CardSlate
                        }
                    )
                    .border(
                        width = if (showPromoCampaignPanel || activeBreakPromo != null) 1.5.dp else 1.dp,
                        color = when {
                            showPromoCampaignPanel -> CyanAccent
                            activeBreakPromo != null -> GoldHdLight
                            else -> SubtleStroke
                        },
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { showPromoCampaignPanel = !showPromoCampaignPanel }
                    .padding(horizontal = 11.dp, vertical = 8.dp)
                    .testTag("tv_schedule_promo_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Campaign,
                        contentDescription = stringResource(R.string.tv_schedule_promo_button),
                        tint = if (activeBreakPromo != null || showPromoCampaignPanel) GoldHdLight else CyanAccent,
                        modifier = Modifier.size(17.dp)
                    )
                    Text(
                        text = if (activeBreakPromo != null) {
                            "${stringResource(R.string.tv_schedule_promo_button)} (${activeBreakPromo.remainingDaysRoundedUp(nowEpochMs)}d)"
                        } else {
                            stringResource(R.string.tv_schedule_promo_button)
                        },
                        color = TextWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = profile.maxContentWidth)
                .fillMaxSize()
                .testTag("tv_schedule_list"),
            contentPadding = PaddingValues(horizontal = profile.horizontalPadding, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Currently Airing Live Status Only (No pre-built future slot chips)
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
                            "Busy until ${timeSecFmt.format(Date(activeWindow.endEpochMs))}. Future times after this live show are open—enter any custom time (HH:MM:SS) below without cutting the active video."
                        } else {
                            "Enter any upcoming custom date & time (HH:MM:SS) below. Zing TV adjusts smoothly around your schedule."
                        },
                        color = TextSlate,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }

            // Dedicated Commercial Break Promo Campaign Panel (opened via "Promo" button)
            if (showPromoCampaignPanel) {
                item(key = "break_promo_campaign_panel") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(CardSlate)
                            .border(1.5.dp, GoldHdLight.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                            .padding(14.dp)
                            .testTag("tv_schedule_promo_panel"),
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Campaign,
                                        contentDescription = null,
                                        tint = GoldHdLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.tv_promo_panel_title),
                                        color = TextWhite,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = "Plays at the start of every commercial break while the break timer runs silently behind it.",
                                    color = TextSlate,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IndigoCore)
                                    .border(1.dp, CyanAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                    .clickable {
                                        promoMediaPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                                    .testTag("tv_promo_browse_gallery_button"),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = "Pick promo video from gallery",
                                        tint = TextWhite,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text("Gallery", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (activeBreakPromo != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(IndigoDeep.copy(alpha = 0.72f))
                                    .border(1.dp, CyanAccent.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                                    .testTag("tv_promo_active_status"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "Active: ${activeBreakPromo.video.title}",
                                        color = TextWhite,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${activeBreakPromo.durationDays}d campaign • Ends ${dateTimeSecFmt.format(Date(activeBreakPromo.expiresAtEpochMs))}",
                                        color = CyanAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardDark)
                                        .border(1.dp, SubtleStroke, RoundedCornerShape(8.dp))
                                        .clickable { onClearBreakPromo() }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("tv_promo_clear_button"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Stop",
                                        color = GoldHdLight,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        if (promoCandidateList.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tv_promo_video_list")
                            ) {
                                items(promoCandidateList, key = { "promo_${it.id}" }) { video ->
                                    val isSelected = selectedPromoVideo?.id == video.id
                                    Column(
                                        modifier = Modifier
                                            .width(156.dp)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) IndigoDeep else CardDark)
                                            .border(
                                                1.dp,
                                                if (isSelected) GoldHdLight else SubtleStroke,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .clickable { selectedPromoVideoId = video.id }
                                            .padding(9.dp)
                                            .testTag("tv_promo_video_item_${video.id}"),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = video.title,
                                            color = TextWhite,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = video.durationText,
                                            color = if (isSelected) GoldHdLight else TextSlate,
                                            fontSize = 10.5.sp
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Tap Gallery above to choose a promo or ad video.",
                                color = TextSlate,
                                fontSize = 12.sp
                            )
                        }

                        Text(
                            text = "Campaign Duration (Days)",
                            color = TextWhite,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        val durationPresets = listOf(
                            1 to "1 Day",
                            3 to "3 Days",
                            7 to "1 Week",
                            30 to "1 Month"
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(durationPresets, key = { it.first }) { (days, label) ->
                                val selected = !isCustomPromoDaysSelected && selectedPromoDaysPreset == days
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (selected) IndigoCore else CardDark)
                                        .border(
                                            1.dp,
                                            if (selected) GoldHdLight else SubtleStroke,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            isCustomPromoDaysSelected = false
                                            selectedPromoDaysPreset = days
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("tv_promo_days_$days"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            item(key = "custom_days") {
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isCustomPromoDaysSelected) IndigoCore else CardDark)
                                        .border(
                                            1.dp,
                                            if (isCustomPromoDaysSelected) GoldHdLight else SubtleStroke,
                                            RoundedCornerShape(10.dp)
                                        )
                                        .clickable { isCustomPromoDaysSelected = true }
                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                        .testTag("tv_promo_days_custom"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Custom", color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (isCustomPromoDaysSelected) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(CardDark)
                                    .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Days:",
                                    color = TextSlate,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardSlate)
                                        .clickable {
                                            val cur = (customPromoDaysInput.toIntOrNull() ?: 1).coerceIn(1, 3650)
                                            customPromoDaysInput = (cur - 1).coerceAtLeast(1).toString()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("tv_promo_custom_days_minus"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Remove,
                                        contentDescription = "Decrease promo days",
                                        tint = TextWhite,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                BasicTextField(
                                    value = customPromoDaysInput,
                                    onValueChange = { raw ->
                                        customPromoDaysInput = raw.filter(Char::isDigit).take(4)
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    cursorBrush = SolidColor(GoldHdLight),
                                    textStyle = TextStyle(
                                        color = TextWhite,
                                        fontFamily = OutfitFontFamily,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        textAlign = TextAlign.Center
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardSlate)
                                        .padding(vertical = 7.dp, horizontal = 8.dp)
                                        .testTag("tv_promo_custom_days_input")
                                )
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(CardSlate)
                                        .clickable {
                                            val cur = (customPromoDaysInput.toIntOrNull() ?: 1).coerceIn(1, 3650)
                                            customPromoDaysInput = (cur + 1).coerceAtMost(3650).toString()
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("tv_promo_custom_days_plus"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Add,
                                        contentDescription = "Increase promo days",
                                        tint = CyanAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Runs for $effectivePromoDays day${if (effectivePromoDays == 1) "" else "s"} across every commercial break (auto-expires ${dateTimeSecFmt.format(Date(nowEpochMs + effectivePromoDays.toLong() * ZingTvScheduler.DAY_MILLIS))}).",
                            color = CyanAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )

                        Button(
                            onClick = {
                                val target = selectedPromoVideo ?: return@Button
                                onScheduleBreakPromo(target, effectivePromoDays)
                            },
                            enabled = selectedPromoVideo != null,
                            colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("tv_promo_save_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = null,
                                tint = GoldHdLight,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (selectedPromoVideo != null) {
                                    "Activate Promo (${effectivePromoDays}d): ${selectedPromoVideo.title}"
                                } else {
                                    "Select a Promo Video"
                                },
                                color = TextWhite,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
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
                        val galleryFocused = remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 1
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(IndigoCore)
                                .border(
                                    width = if (galleryFocused) 2.5.dp else 1.dp,
                                    color = if (galleryFocused) GoldHdLight else CyanAccent.copy(alpha = 0.5f),
                                    shape = RoundedCornerShape(10.dp)
                                )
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

            // Step 2: Custom Date, Custom Time (HH:MM:SS), and Optional Promo Toggle
            item(key = "pick_datetime_section") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(CardSlate)
                        .border(1.dp, SubtleStroke, RoundedCornerShape(14.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "2. Set Custom Date & Time",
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

                    // Upcoming Dates Only (Today .. +5 Days)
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
                            val remoteFocused = remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 2 && selected
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) IndigoCore else CardDark)
                                    .border(
                                        width = if (remoteFocused) 2.dp else 1.dp,
                                        color = if (remoteFocused) GoldHdLight else if (selected) CyanAccent else SubtleStroke,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedDayOffset = offset }
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .testTag("tv_schedule_date_chip_$offset"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(label, color = TextWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Custom User Time Header + Clock Shortcut (No Pre-Built Future Slots)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Custom Start Time (HH : MM : SS)",
                                color = TextWhite,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Enter your exact hours, minutes & seconds (e.g. 04:45:00)",
                                color = TextSlate,
                                fontSize = 11.sp
                            )
                        }
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CardDark)
                                .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
                                .clickable {
                                    val cal = Calendar.getInstance(timeZone).apply {
                                        timeInMillis = maxOf(requestedTargetMs, earliestAllowedMs)
                                    }
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            val h12 = when {
                                                hourOfDay == 0 -> 12
                                                hourOfDay > 12 -> hourOfDay - 12
                                                else -> hourOfDay
                                            }
                                            hourInput = "%02d".format(Locale.US, h12)
                                            minuteInput = "%02d".format(Locale.US, minute)
                                            secondInput = "00"
                                            isPm = hourOfDay >= 12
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
                                Text("Clock", color = TextWhite, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // HH : MM : SS Steppers & Direct Input + AM/PM Toggle
                    val timeFocused = remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 3
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(CardDark)
                            .border(
                                width = if (timeFocused) 2.dp else 1.dp,
                                color = if (timeFocused) GoldHdLight else SubtleStroke,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TimeUnitSegment(
                            label = "HR",
                            valueText = hourInput,
                            inputTag = "tv_schedule_hour_input",
                            minusTag = "tv_schedule_hour_minus",
                            plusTag = "tv_schedule_hour_plus",
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(2)
                                val num = digits.toIntOrNull()
                                if (num != null && num in 13..23) {
                                    hourInput = "%02d".format(Locale.US, num - 12)
                                    isPm = true
                                } else {
                                    hourInput = digits
                                }
                            },
                            onStep = { delta ->
                                val cur = (hourInput.toIntOrNull() ?: 12).coerceIn(1, 12)
                                val next = ((cur - 1 + delta + 12) % 12) + 1
                                hourInput = "%02d".format(Locale.US, next)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(":", color = CyanAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        TimeUnitSegment(
                            label = "MIN",
                            valueText = minuteInput,
                            inputTag = "tv_schedule_minute_input",
                            minusTag = "tv_schedule_minute_minus",
                            plusTag = "tv_schedule_minute_plus",
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(2)
                                val num = digits.toIntOrNull()
                                minuteInput = if (num != null && num > 59) "59" else digits
                            },
                            onStep = { delta ->
                                val cur = (minuteInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                                val next = (cur + delta + 60) % 60
                                minuteInput = "%02d".format(Locale.US, next)
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(":", color = CyanAccent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        TimeUnitSegment(
                            label = "SEC",
                            valueText = secondInput,
                            inputTag = "tv_schedule_second_input",
                            minusTag = "tv_schedule_second_minus",
                            plusTag = "tv_schedule_second_plus",
                            onValueChange = { raw ->
                                val digits = raw.filter(Char::isDigit).take(2)
                                val num = digits.toIntOrNull()
                                secondInput = if (num != null && num > 59) "59" else digits
                            },
                            onStep = { delta ->
                                val cur = (secondInput.toIntOrNull() ?: 0).coerceIn(0, 59)
                                val next = (cur + delta + 60) % 60
                                secondInput = "%02d".format(Locale.US, next)
                            },
                            modifier = Modifier.weight(1f)
                        )

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(IndigoDeep)
                                .border(1.dp, CyanAccent.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                                .clickable { isPm = !isPm }
                                .padding(horizontal = 10.dp, vertical = 12.dp)
                                .testTag("tv_schedule_ampm_toggle"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isPm) "PM" else "AM",
                                color = TextWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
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
                            text = "Air Time: ${dateTimeSecFmt.format(Date(alignedPreviewMs))} – ${timeSecFmt.format(Date(alignedPreviewMs + selectedSlotDurationMs))}",
                            color = CyanAccent,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("tv_schedule_aligned_preview")
                        )
                        if (alignedPreviewMs > requestedTargetMs + 1_000L) {
                            Text(
                                text = "Shifted cleanly after the busy broadcast finishes so nothing gets cut in half.",
                                color = GoldHdLight,
                                fontSize = 11.sp
                            )
                        } else {
                            Text(
                                text = "Regular Zing TV auto-adjusts smoothly before & after this custom slot.",
                                color = TextSlate,
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Optional Checkbox/Toggle: Corner Promo Preview Clips + Countdown Timer (Default OFF)
                    val promoFocused = remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 4
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (showPromoAndCountdown) IndigoDeep.copy(alpha = 0.6f) else CardDark)
                            .border(
                                width = if (promoFocused) 2.5.dp else 1.dp,
                                color = when {
                                    promoFocused -> GoldHdLight
                                    showPromoAndCountdown -> CyanAccent
                                    else -> SubtleStroke
                                },
                                shape = RoundedCornerShape(12.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp)
                            .testTag("tv_schedule_promo_toggle_row"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Checkbox(
                            checked = showPromoAndCountdown,
                            onCheckedChange = { showPromoAndCountdown = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = CyanAccent,
                                uncheckedColor = TextSlate,
                                checkmarkColor = ObsidianBase
                            ),
                            modifier = Modifier.testTag("tv_schedule_promo_checkbox")
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { showPromoAndCountdown = !showPromoAndCountdown }
                                .padding(vertical = 2.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Timer,
                                    contentDescription = null,
                                    tint = if (showPromoAndCountdown) CyanAccent else GoldHdLight,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = stringResource(R.string.tv_schedule_promo_toggle_label),
                                    color = TextWhite,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = stringResource(R.string.tv_schedule_promo_toggle_desc),
                                color = TextSlate,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    val confirmFocused = remoteUiState.isRemoteModeActive && remoteUiState.scheduleFocusRow == 5
                    Button(
                        onClick = {
                            val targetVideo = selectedVideo ?: return@Button
                            onScheduleVideo(targetVideo, requestedTargetMs, showPromoAndCountdown)
                        },
                        enabled = selectedVideo != null,
                        colors = ButtonDefaults.buttonColors(containerColor = IndigoCore),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .then(
                                if (confirmFocused) {
                                    Modifier.border(2.5.dp, GoldHdLight, RoundedCornerShape(12.dp))
                                } else {
                                    Modifier
                                }
                            )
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = slot.video.title,
                                    color = TextWhite,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (slot.showPromoAndCountdown) {
                                    Text(
                                        text = "PROMO + TIMER",
                                        color = GoldHdLight,
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(GoldHdLight.copy(alpha = 0.14f))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${dateTimeSecFmt.format(Date(slot.alignedStartEpochMs))} – ${timeSecFmt.format(Date(slot.endEpochMs))}",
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

@Composable
private fun TimeUnitSegment(
    label: String,
    valueText: String,
    inputTag: String,
    minusTag: String,
    plusTag: String,
    onValueChange: (String) -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(CardSlate)
            .border(1.dp, SubtleStroke, RoundedCornerShape(10.dp))
            .padding(horizontal = 4.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = TextSlate,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .clickable { onStep(1) }
                .padding(vertical = 4.dp)
                .testTag(plusTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Increase $label",
                tint = CyanAccent,
                modifier = Modifier.size(16.dp)
            )
        }
        BasicTextField(
            value = valueText,
            onValueChange = onValueChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            cursorBrush = SolidColor(CyanAccent),
            textStyle = TextStyle(
                color = TextWhite,
                fontFamily = OutfitFontFamily,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(CardDark)
                .padding(vertical = 6.dp, horizontal = 4.dp)
                .testTag(inputTag)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(6.dp))
                .clickable { onStep(-1) }
                .padding(vertical = 4.dp)
                .testTag(minusTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Remove,
                contentDescription = "Decrease $label",
                tint = TextSlate,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
