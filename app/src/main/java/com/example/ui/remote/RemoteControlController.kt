package com.example.ui.remote

import android.view.KeyEvent
import androidx.compose.runtime.Immutable
import com.example.ROUTE_OTT_APP
import com.example.ROUTE_PLAYER
import com.example.ROUTE_SHORTS
import com.example.ROUTE_TIKTOK
import com.example.ROUTE_YOUTUBE
import com.example.ROUTE_ZING_KIDS
import com.example.ROUTE_ZING_TV
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RemoteStripAction(
    val id: String,
    val label: String
) {
    HOME("home", "Home"),
    VIDEOS("videos", "Videos"),
    FOLDERS("folders", "Folders"),
    SHORTS("shorts", "Shorts"),
    ZING_TV("zing_tv", "Zing TV"),
    MENU("menu", "Menu"),
    TV_SCHEDULE("tv_schedule", "Schedule"),
    DOWNLOADS("downloads", "Downloads"),
    SETTINGS("settings", "Settings"),
    TRASH("trash", "Trash"),
    YOUTUBE("youtube", "YouTube"),
    TIKTOK("tiktok", "TikTok"),
    SEARCH("search", "Search"),
    OPEN_FOCUSED("open_focused", "Select"),
    BACK("back", "Back"),

    // Zing TV actions
    TV_LIVE("tv_live", "LIVE"),
    TV_FULLSCREEN("tv_fullscreen", "Full Screen"),
    TV_EXIT_FULLSCREEN("tv_exit_fullscreen", "Guide View"),
    TV_ROTATE("tv_rotate", "16:9 / 9:16"),
    TV_GUIDE_UP("tv_guide_up", "Guide Up"),
    TV_GUIDE_DOWN("tv_guide_down", "Guide Down"),

    // Playback / Volume actions
    PLAY_PAUSE("play_pause", "Play/Pause"),
    PREV_ITEM("prev_item", "Prev"),
    NEXT_ITEM("next_item", "Next"),
    SEEK_BACK_10("seek_back_10", "-10s"),
    SEEK_FWD_10("seek_fwd_10", "+10s"),
    VOL_DOWN("vol_down", "Vol -"),
    VOL_UP("vol_up", "Vol +"),
    ROTATE_SCREEN("rotate_screen", "Rotate"),
    SPEED("speed", "Speed"),
    ASPECT("aspect", "Aspect"),
    LOCK("lock", "Lock"),
    MUTE_AUDIO("mute_audio", "Audio"),
    AUTO_SCROLL("auto_scroll", "Auto Scroll"),

    // Menu / Schedule / Dialog actions
    NAV_UP("nav_up", "Up"),
    NAV_DOWN("nav_down", "Down"),
    NAV_LEFT("nav_left", "Left"),
    NAV_RIGHT("nav_right", "Right"),
    CONFIRM("confirm", "OK / Confirm"),
    GALLERY_PICK("gallery_pick", "Gallery"),
    DOWNLOADER_OPEN("downloader_open", "Downloader"),
    REFRESH_VIDEOS("refresh_videos", "Refresh")
}

@Immutable
data class RemoteMenuEntry(
    val id: String,
    val label: String,
    val subtitle: String = ""
)

val REMOTE_HOME_MENU_ENTRIES = listOf(
    RemoteMenuEntry("refresh", "Refresh Videos", "Rescan device library"),
    RemoteMenuEntry("tv_schedule", "TV Channel Schedule", "Schedule gallery videos on Zing TV"),
    RemoteMenuEntry("youtube", "YouTube Browser", "Browse & download YouTube videos"),
    RemoteMenuEntry("tiktok", "TikTok Browser", "Browse & download TikTok videos"),
    RemoteMenuEntry("downloader", "Video Downloader", "Paste direct or social URL"),
    RemoteMenuEntry("downloads", "Downloads Manager", "Queue & completed files"),
    RemoteMenuEntry("trash", "Trash / Recovery", "Recover or permanently remove videos"),
    RemoteMenuEntry("settings", "Player Settings", "Playback, updates & folder options")
)

@Immutable
data class RemoteControlUiState(
    val isRemoteModeActive: Boolean = false,
    val stripSelectedIndex: Int = 0,
    val isFocusInPageContent: Boolean = false,
    val pageFocusIndex: Int = 0,
    val showRemoteMenu: Boolean = false,
    val remoteMenuIndex: Int = 0,
    val zingTvGuideFocusIndex: Int = 4,
    val zingTvOverlayToggleTick: Int = 0,
    val zingTvLiveOverlaySignalTick: Int = 0,
    val zingTvFullscreenSignalTick: Int = 0,
    val zingTvRotateSignalTick: Int = 0,
    val playerRotateSignalTick: Int = 0,
    val scheduleFocusRow: Int = 0, // 0=Video list, 1=Gallery btn, 2=Date chips, 3=Time controls, 4=Promo toggle, 5=Confirm btn
    val scheduleVideoIndex: Int = 0,
    val scheduleDateIndex: Int = 0,
    val scheduleSlotIndex: Int = 0,
    val scheduleGallerySignalTick: Int = 0,
    val schedulePromoToggleSignalTick: Int = 0,
    val scheduleConfirmSignalTick: Int = 0,
    val settingsFocusIndex: Int = 0,
    val popupFocusIndex: Int = 0, // 0=Confirm/OK, 1=Cancel
    val browserScrollSignal: Int = 0, // -1 up, +1 down
    val browserScrollTrigger: Int = 0,
    val lastStatusAnnouncement: String? = null
)

class RemoteControlController(
    private val clockMsProvider: () -> Long = { System.currentTimeMillis() }
) {
    companion object {
        const val TRIPLE_ZERO_WINDOW_MS = 1_800L
        const val TRIPLE_ZERO_COUNT = 3
    }

    private val _state = MutableStateFlow(RemoteControlUiState())
    val state: StateFlow<RemoteControlUiState> = _state.asStateFlow()

    private val zeroTimestamps = ArrayList<Long>(4)

    fun setRemoteModeActiveForTest(active: Boolean) {
        zeroTimestamps.clear()
        _state.update {
            it.copy(
                isRemoteModeActive = active,
                stripSelectedIndex = 0,
                isFocusInPageContent = false,
                showRemoteMenu = false,
                lastStatusAnnouncement = if (active) "Remote Mode ON • Touch Locked (Press 000 to exit)" else "Touch Mode Restored"
            )
        }
    }

    fun feedZeroKeyPress(): Boolean {
        val now = clockMsProvider()
        while (zeroTimestamps.isNotEmpty() && now - zeroTimestamps.first() > TRIPLE_ZERO_WINDOW_MS) {
            zeroTimestamps.removeAt(0)
        }
        zeroTimestamps.add(now)
        if (zeroTimestamps.size >= TRIPLE_ZERO_COUNT) {
            zeroTimestamps.clear()
            val nextActive = !_state.value.isRemoteModeActive
            _state.update {
                it.copy(
                    isRemoteModeActive = nextActive,
                    stripSelectedIndex = 0,
                    isFocusInPageContent = false,
                    showRemoteMenu = false,
                    pageFocusIndex = 0,
                    popupFocusIndex = 0,
                    lastStatusAnnouncement = if (nextActive) {
                        "Remote Mode ON • Touch Locked (Press 000 to exit)"
                    } else {
                        "Touch Mode Restored"
                    }
                )
            }
            return true
        }
        return false
    }

    fun resetZeroSequence() {
        zeroTimestamps.clear()
    }

    fun openRemoteMenu() {
        _state.update {
            it.copy(
                showRemoteMenu = true,
                remoteMenuIndex = 0,
                isFocusInPageContent = true
            )
        }
    }

    fun closeRemoteMenu() {
        _state.update {
            it.copy(
                showRemoteMenu = false,
                isFocusInPageContent = false
            )
        }
    }

    fun moveRemoteMenu(delta: Int) {
        val count = REMOTE_HOME_MENU_ENTRIES.size
        if (count <= 0) return
        _state.update {
            it.copy(remoteMenuIndex = (it.remoteMenuIndex + delta + count) % count)
        }
    }

    fun moveStripSelection(delta: Int, itemCount: Int) {
        if (itemCount <= 0) return
        _state.update {
            val next = (it.stripSelectedIndex + delta + itemCount) % itemCount
            it.copy(
                stripSelectedIndex = next,
                isFocusInPageContent = false
            )
        }
    }

    fun setFocusInPageContent(inPage: Boolean, maxItems: Int = 1) {
        _state.update {
            it.copy(
                isFocusInPageContent = inPage,
                pageFocusIndex = if (maxItems > 0) it.pageFocusIndex.coerceIn(0, maxItems - 1) else 0
            )
        }
    }

    fun movePageFocus(delta: Int, maxItems: Int) {
        if (maxItems <= 0) return
        _state.update {
            val cur = it.pageFocusIndex.coerceIn(0, maxItems - 1)
            val next = (cur + delta).coerceIn(0, maxItems - 1)
            it.copy(
                isFocusInPageContent = true,
                pageFocusIndex = next
            )
        }
    }

    fun resetPageFocus(index: Int = 0) {
        _state.update {
            it.copy(
                pageFocusIndex = index.coerceAtLeast(0),
                popupFocusIndex = 0
            )
        }
    }

    fun resetStripSelection() {
        _state.update {
            it.copy(stripSelectedIndex = 0)
        }
    }

    fun stepZingTvGuideFocus(delta: Int, itemCount: Int) {
        if (itemCount <= 0) return
        _state.update {
            val next = (it.zingTvGuideFocusIndex + delta).coerceIn(0, itemCount - 1)
            it.copy(zingTvGuideFocusIndex = next)
        }
    }

    fun syncZingTvGuideFocusToLive(liveIndex: Int) {
        if (liveIndex < 0) return
        _state.update { it.copy(zingTvGuideFocusIndex = liveIndex) }
    }

    fun triggerZingTvLiveSignal() {
        _state.update {
            it.copy(zingTvLiveOverlaySignalTick = it.zingTvLiveOverlaySignalTick + 1)
        }
    }

    fun triggerZingTvFullscreenSignal() {
        _state.update {
            it.copy(zingTvFullscreenSignalTick = it.zingTvFullscreenSignalTick + 1)
        }
    }

    fun triggerZingTvRotateSignal() {
        _state.update {
            it.copy(zingTvRotateSignalTick = it.zingTvRotateSignalTick + 1)
        }
    }

    fun triggerPlayerRotateSignal() {
        _state.update {
            it.copy(playerRotateSignalTick = it.playerRotateSignalTick + 1)
        }
    }

    fun stepScheduleFocusRow(delta: Int, maxRow: Int) {
        _state.update {
            val next = (it.scheduleFocusRow + delta).coerceIn(0, maxRow.coerceAtLeast(0))
            it.copy(scheduleFocusRow = next)
        }
    }

    fun stepScheduleHorizontal(delta: Int, videoCount: Int, dateCount: Int, slotCount: Int) {
        _state.update { s ->
            when (s.scheduleFocusRow) {
                0 -> if (videoCount > 0) s.copy(scheduleVideoIndex = (s.scheduleVideoIndex + delta + videoCount) % videoCount) else s
                2 -> if (dateCount > 0) s.copy(scheduleDateIndex = (s.scheduleDateIndex + delta + dateCount) % dateCount) else s
                3 -> if (slotCount > 0) s.copy(scheduleSlotIndex = (s.scheduleSlotIndex + delta + slotCount) % slotCount) else s
                else -> s
            }
        }
    }

    fun triggerScheduleGalleryPick() {
        _state.update { it.copy(scheduleGallerySignalTick = it.scheduleGallerySignalTick + 1) }
    }

    fun triggerSchedulePromoToggle() {
        _state.update { it.copy(schedulePromoToggleSignalTick = it.schedulePromoToggleSignalTick + 1) }
    }

    fun triggerScheduleConfirm() {
        _state.update { it.copy(scheduleConfirmSignalTick = it.scheduleConfirmSignalTick + 1) }
    }

    fun stepSettingsFocus(delta: Int, count: Int) {
        if (count <= 0) return
        _state.update { it.copy(settingsFocusIndex = (it.settingsFocusIndex + delta).coerceIn(0, count - 1)) }
    }

    fun togglePopupFocus() {
        _state.update { it.copy(popupFocusIndex = if (it.popupFocusIndex == 0) 1 else 0) }
    }

    fun triggerBrowserScroll(direction: Int) {
        _state.update {
            it.copy(
                browserScrollSignal = direction,
                browserScrollTrigger = it.browserScrollTrigger + 1
            )
        }
    }

    fun clearStatusAnnouncement() {
        _state.update { it.copy(lastStatusAnnouncement = null) }
    }

    fun isZeroKeyCode(keyCode: Int): Boolean {
        return keyCode == KeyEvent.KEYCODE_0 || keyCode == KeyEvent.KEYCODE_NUMPAD_0
    }
}

fun buildStripActionsForContext(
    route: String?,
    isZingTvFullscreen: Boolean,
    isZingTvPlaying: Boolean,
    hasZingTvGuide: Boolean,
    isRemoteMenuOpen: Boolean,
    hasPopupOpen: Boolean,
    hasScheduleOpen: Boolean,
    hasSettingsOpen: Boolean,
    hasDownloadsOpen: Boolean,
    hasDownloaderOpen: Boolean,
    hasDeletedOpen: Boolean
): List<RemoteStripAction> {
    if (isRemoteMenuOpen) {
        return listOf(
            RemoteStripAction.NAV_UP,
            RemoteStripAction.NAV_DOWN,
            RemoteStripAction.CONFIRM,
            RemoteStripAction.BACK
        )
    }
    if (hasPopupOpen) {
        return listOf(
            RemoteStripAction.NAV_LEFT,
            RemoteStripAction.NAV_RIGHT,
            RemoteStripAction.CONFIRM,
            RemoteStripAction.BACK
        )
    }
    if (hasScheduleOpen) {
        return listOf(
            RemoteStripAction.NAV_UP,
            RemoteStripAction.NAV_DOWN,
            RemoteStripAction.NAV_LEFT,
            RemoteStripAction.NAV_RIGHT,
            RemoteStripAction.GALLERY_PICK,
            RemoteStripAction.CONFIRM,
            RemoteStripAction.BACK
        )
    }
    if (hasSettingsOpen || hasDownloadsOpen || hasDownloaderOpen || hasDeletedOpen) {
        return listOf(
            RemoteStripAction.NAV_UP,
            RemoteStripAction.NAV_DOWN,
            RemoteStripAction.CONFIRM,
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.BACK
        )
    }

    return when (route) {
        ROUTE_ZING_TV, ROUTE_ZING_KIDS -> buildList {
            if (isZingTvPlaying) {
                add(RemoteStripAction.TV_LIVE)
                add(if (isZingTvFullscreen) RemoteStripAction.TV_EXIT_FULLSCREEN else RemoteStripAction.TV_FULLSCREEN)
                add(RemoteStripAction.TV_ROTATE)
            }
            add(RemoteStripAction.VOL_DOWN)
            add(RemoteStripAction.VOL_UP)
            if (!isZingTvFullscreen && hasZingTvGuide) {
                add(RemoteStripAction.TV_GUIDE_UP)
                add(RemoteStripAction.TV_GUIDE_DOWN)
            }
            add(RemoteStripAction.BACK)
        }
        ROUTE_PLAYER -> listOf(
            RemoteStripAction.PLAY_PAUSE,
            RemoteStripAction.PREV_ITEM,
            RemoteStripAction.NEXT_ITEM,
            RemoteStripAction.SEEK_BACK_10,
            RemoteStripAction.SEEK_FWD_10,
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.ROTATE_SCREEN,
            RemoteStripAction.SPEED,
            RemoteStripAction.ASPECT,
            RemoteStripAction.LOCK,
            RemoteStripAction.BACK
        )
        ROUTE_SHORTS -> listOf(
            RemoteStripAction.PLAY_PAUSE,
            RemoteStripAction.PREV_ITEM,
            RemoteStripAction.NEXT_ITEM,
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.MUTE_AUDIO,
            RemoteStripAction.SPEED,
            RemoteStripAction.AUTO_SCROLL,
            RemoteStripAction.BACK
        )
        ROUTE_YOUTUBE, ROUTE_TIKTOK -> listOf(
            RemoteStripAction.NAV_UP,
            RemoteStripAction.NAV_DOWN,
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.DOWNLOADS,
            RemoteStripAction.SETTINGS,
            RemoteStripAction.BACK
        )
        ROUTE_OTT_APP -> listOf(
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.BACK
        )
        else -> listOf(
            RemoteStripAction.HOME,
            RemoteStripAction.VIDEOS,
            RemoteStripAction.FOLDERS,
            RemoteStripAction.SHORTS,
            RemoteStripAction.ZING_TV,
            RemoteStripAction.MENU,
            RemoteStripAction.TV_SCHEDULE,
            RemoteStripAction.DOWNLOADS,
            RemoteStripAction.SETTINGS,
            RemoteStripAction.SEARCH,
            RemoteStripAction.VOL_DOWN,
            RemoteStripAction.VOL_UP,
            RemoteStripAction.BACK
        )
    }
}
