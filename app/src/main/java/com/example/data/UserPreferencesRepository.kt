package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AspectMode
import com.example.model.ZingKidsPlaylistSchedule
import com.example.model.ZingKidsScheduler
import com.example.model.ZingTvBreakPromoCampaign
import com.example.model.ZingTvScheduledSlot
import com.example.model.ZingTvScheduler
import com.example.ott.OttAppId
import com.example.ott.OttAppManager
import com.example.model.VideoItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private val Context.zingDataStore: DataStore<Preferences> by preferencesDataStore(name = "zing_player_prefs")

data class UserPreferences(
    val favoriteIds: Set<String> = emptySet(),
    val defaultAspectMode: AspectMode = AspectMode.AUTO,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val hardwareDecoderEnabled: Boolean = true,
    val subtitlesDefaultOn: Boolean = false,
    val githubRepoSlug: String = GitHubUpdateChecker.DEFAULT_REPO_SLUG,
    val autoCheckUpdates: Boolean = true,
    val hasPromptedMediaPermission: Boolean = false,
    val savedPositionsSec: Map<String, Long> = emptyMap(),
    val shortsAutoScroll: Boolean = true,
    val deletedVideoIds: Set<String> = emptySet(),
    val permanentlyRemovedIds: Set<String> = emptySet(),
    val lastActiveRouteIsShorts: Boolean = false,
    val lastShortVideoId: String? = null,
    val lastShortPositionMs: Long = 0L,
    val customDownloadTreeUri: String? = null,
    val customDownloadDisplayPath: String? = null,
    val allowWifiDownload: Boolean = true,
    val allowMobileDataDownload: Boolean = true,
    val maxConcurrentDownloads: Int = 3,
    val zingTvScheduledSlots: List<ZingTvScheduledSlot> = emptyList(),
    val zingTvBreakPromo: ZingTvBreakPromoCampaign? = null,
    val zingKidsPlaylistSchedule: ZingKidsPlaylistSchedule? = null,
    val ottCustomStreams: Map<OttAppId, List<VideoItem>> = emptyMap()
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_ids")
        val DEFAULT_ASPECT = stringPreferencesKey("default_aspect")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val HW_DECODER = booleanPreferencesKey("hw_decoder")
        val SUBTITLES_DEFAULT = booleanPreferencesKey("subtitles_default")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val HAS_PROMPTED_MEDIA_PERMISSION = booleanPreferencesKey("has_prompted_media_permission")
        val SAVED_POSITIONS_JSON = stringPreferencesKey("saved_positions_json")
        val SHORTS_AUTO_SCROLL = booleanPreferencesKey("shorts_auto_scroll")
        val DELETED_VIDEO_IDS = stringSetPreferencesKey("deleted_video_ids")
        val PERMANENTLY_REMOVED_IDS = stringSetPreferencesKey("permanently_removed_ids")
        val LAST_ACTIVE_ROUTE_IS_SHORTS = booleanPreferencesKey("last_active_route_is_shorts")
        val LAST_SHORT_VIDEO_ID = stringPreferencesKey("last_short_video_id")
        val LAST_SHORT_POSITION_MS = longPreferencesKey("last_short_position_ms")
        val CUSTOM_DOWNLOAD_TREE_URI = stringPreferencesKey("custom_download_tree_uri")
        val CUSTOM_DOWNLOAD_DISPLAY_PATH = stringPreferencesKey("custom_download_display_path")
        val ALLOW_WIFI_DOWNLOAD = booleanPreferencesKey("allow_wifi_download")
        val ALLOW_MOBILE_DATA_DOWNLOAD = booleanPreferencesKey("allow_mobile_data_download")
        val MAX_CONCURRENT_DOWNLOADS = intPreferencesKey("max_concurrent_downloads")
        val ZING_TV_SCHEDULED_SLOTS_JSON = stringPreferencesKey("zing_tv_scheduled_slots_json")
        val ZING_TV_BREAK_PROMO_JSON = stringPreferencesKey("zing_tv_break_promo_json")
        val ZING_KIDS_PLAYLIST_JSON = stringPreferencesKey("zing_kids_playlist_json")
        val OTT_CUSTOM_STREAMS_JSON = stringPreferencesKey("ott_custom_streams_json")
    }

    val preferencesFlow: Flow<UserPreferences> = context.zingDataStore.data.map { prefs ->
        val favorites = prefs[Keys.FAVORITE_IDS] ?: emptySet()
        val aspect = prefs[Keys.DEFAULT_ASPECT]?.let { saved ->
            AspectMode.entries.firstOrNull { it.name == saved }
        } ?: AspectMode.AUTO
        val speed = prefs[Keys.DEFAULT_SPEED] ?: 1.0f
        val autoNext = prefs[Keys.AUTO_PLAY_NEXT] ?: true
        val hw = prefs[Keys.HW_DECODER] ?: true
        val ccDefault = prefs[Keys.SUBTITLES_DEFAULT] ?: false
        val repoSlug = prefs[Keys.GITHUB_REPO_SLUG]?.takeIf { it.isNotBlank() }
            ?: GitHubUpdateChecker.DEFAULT_REPO_SLUG
        val autoUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true
        val hasPromptedPerm = prefs[Keys.HAS_PROMPTED_MEDIA_PERMISSION] ?: false
        val savedPositions = parseSavedPositions(prefs[Keys.SAVED_POSITIONS_JSON])
        val shortsAutoScroll = prefs[Keys.SHORTS_AUTO_SCROLL] ?: true
        val deletedIds = prefs[Keys.DELETED_VIDEO_IDS] ?: emptySet()
        val removedIds = prefs[Keys.PERMANENTLY_REMOVED_IDS] ?: emptySet()
        val lastIsShorts = prefs[Keys.LAST_ACTIVE_ROUTE_IS_SHORTS] ?: false
        val lastShortId = prefs[Keys.LAST_SHORT_VIDEO_ID]?.takeIf { it.isNotBlank() }
        val lastShortPosMs = (prefs[Keys.LAST_SHORT_POSITION_MS] ?: 0L).coerceAtLeast(0L)
        val customDownloadTreeUri = prefs[Keys.CUSTOM_DOWNLOAD_TREE_URI]?.takeIf { it.isNotBlank() }
        val customDownloadDisplayPath = prefs[Keys.CUSTOM_DOWNLOAD_DISPLAY_PATH]?.takeIf { it.isNotBlank() }
        val allowWifiDownload = prefs[Keys.ALLOW_WIFI_DOWNLOAD] ?: true
        val allowMobileDataDownload = prefs[Keys.ALLOW_MOBILE_DATA_DOWNLOAD] ?: true
        val maxConcurrentDownloads = (prefs[Keys.MAX_CONCURRENT_DOWNLOADS] ?: 3).coerceIn(1, 6)
        val zingTvScheduledSlots = ZingTvScheduler.deserializeScheduledSlots(
            prefs[Keys.ZING_TV_SCHEDULED_SLOTS_JSON]
        )
        val zingTvBreakPromo = ZingTvScheduler.deserializeBreakPromoCampaign(
            prefs[Keys.ZING_TV_BREAK_PROMO_JSON]
        )
        val zingKidsPlaylistSchedule = ZingKidsScheduler.deserializePlaylistSchedule(
            prefs[Keys.ZING_KIDS_PLAYLIST_JSON]
        )
        val ottCustomStreams = OttAppManager.deserializeCustomStreamsMap(
            prefs[Keys.OTT_CUSTOM_STREAMS_JSON]
        )

        UserPreferences(
            favoriteIds = favorites,
            defaultAspectMode = aspect,
            defaultPlaybackSpeed = speed,
            autoPlayNext = autoNext,
            hardwareDecoderEnabled = hw,
            subtitlesDefaultOn = ccDefault,
            githubRepoSlug = repoSlug,
            autoCheckUpdates = autoUpdates,
            hasPromptedMediaPermission = hasPromptedPerm,
            savedPositionsSec = savedPositions,
            shortsAutoScroll = shortsAutoScroll,
            deletedVideoIds = deletedIds,
            permanentlyRemovedIds = removedIds,
            lastActiveRouteIsShorts = lastIsShorts,
            lastShortVideoId = lastShortId,
            lastShortPositionMs = lastShortPosMs,
            customDownloadTreeUri = customDownloadTreeUri,
            customDownloadDisplayPath = customDownloadDisplayPath,
            allowWifiDownload = allowWifiDownload,
            allowMobileDataDownload = allowMobileDataDownload,
            maxConcurrentDownloads = maxConcurrentDownloads,
            zingTvScheduledSlots = zingTvScheduledSlots,
            zingTvBreakPromo = zingTvBreakPromo,
            zingKidsPlaylistSchedule = zingKidsPlaylistSchedule,
            ottCustomStreams = ottCustomStreams
        )
    }

    suspend fun saveVideoPosition(videoId: String, positionSec: Long) {
        if (videoId.isBlank()) return
        context.zingDataStore.edit { prefs ->
            val map = parseSavedPositions(prefs[Keys.SAVED_POSITIONS_JSON]).toMutableMap()
            if (positionSec <= 0L) {
                map.remove(videoId)
            } else {
                map[videoId] = positionSec
                if (map.size > 200) {
                    val oldestKey = map.keys.firstOrNull()
                    if (oldestKey != null) map.remove(oldestKey)
                }
            }
            val json = JSONObject()
            for ((k, v) in map) {
                json.put(k, v)
            }
            prefs[Keys.SAVED_POSITIONS_JSON] = json.toString()
        }
    }

    suspend fun setShortsAutoScroll(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.SHORTS_AUTO_SCROLL] = enabled
        }
    }

    suspend fun setShortsSession(active: Boolean, videoId: String?, positionMs: Long = 0L) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.LAST_ACTIVE_ROUTE_IS_SHORTS] = active
            if (!videoId.isNullOrBlank()) {
                prefs[Keys.LAST_SHORT_VIDEO_ID] = videoId
                prefs[Keys.LAST_SHORT_POSITION_MS] = positionMs.coerceAtLeast(0L)
            }
        }
    }

    suspend fun moveVideosToDeleted(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.DELETED_VIDEO_IDS]?.toMutableSet() ?: mutableSetOf()
            current.addAll(ids)
            prefs[Keys.DELETED_VIDEO_IDS] = current
        }
    }

    suspend fun recoverDeletedVideos(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.DELETED_VIDEO_IDS]?.toMutableSet() ?: mutableSetOf()
            current.removeAll(ids.toSet())
            prefs[Keys.DELETED_VIDEO_IDS] = current
        }
    }

    suspend fun recoverAllDeletedVideos() {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.DELETED_VIDEO_IDS] = emptySet()
        }
    }

    suspend fun permanentlyRemoveDeletedVideos(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.zingDataStore.edit { prefs ->
            val idSet = ids.toSet()
            val deleted = prefs[Keys.DELETED_VIDEO_IDS]?.toMutableSet() ?: mutableSetOf()
            deleted.removeAll(idSet)
            prefs[Keys.DELETED_VIDEO_IDS] = deleted

            val removed = prefs[Keys.PERMANENTLY_REMOVED_IDS]?.toMutableSet() ?: mutableSetOf()
            removed.addAll(idSet)
            prefs[Keys.PERMANENTLY_REMOVED_IDS] = removed
        }
    }

    suspend fun clearAllDeletedVideos() {
        context.zingDataStore.edit { prefs ->
            val deleted = prefs[Keys.DELETED_VIDEO_IDS] ?: emptySet()
            val removed = prefs[Keys.PERMANENTLY_REMOVED_IDS]?.toMutableSet() ?: mutableSetOf()
            removed.addAll(deleted)
            prefs[Keys.PERMANENTLY_REMOVED_IDS] = removed
            prefs[Keys.DELETED_VIDEO_IDS] = emptySet()
        }
    }

    suspend fun markMediaPermissionPrompted() {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.HAS_PROMPTED_MEDIA_PERMISSION] = true
        }
    }

    suspend fun setGithubRepoSlug(slug: String) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.GITHUB_REPO_SLUG] = slug.trim()
        }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.AUTO_CHECK_UPDATES] = enabled
        }
    }

    suspend fun toggleFavorite(videoId: String) {
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_IDS]?.toMutableSet() ?: mutableSetOf()
            if (!current.add(videoId)) {
                current.remove(videoId)
            }
            prefs[Keys.FAVORITE_IDS] = current
        }
    }

    suspend fun setDefaultAspectMode(mode: AspectMode) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_ASPECT] = mode.name
        }
    }

    suspend fun setDefaultPlaybackSpeed(speed: Float) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SPEED] = speed
        }
    }

    suspend fun setAutoPlayNext(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.AUTO_PLAY_NEXT] = enabled
        }
    }

    suspend fun setHardwareDecoder(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.HW_DECODER] = enabled
        }
    }

    suspend fun setSubtitlesDefault(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.SUBTITLES_DEFAULT] = enabled
        }
    }

    suspend fun setCustomDownloadLocation(treeUri: String?, displayPath: String?) {
        context.zingDataStore.edit { prefs ->
            if (treeUri.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_DOWNLOAD_TREE_URI)
                prefs.remove(Keys.CUSTOM_DOWNLOAD_DISPLAY_PATH)
            } else {
                prefs[Keys.CUSTOM_DOWNLOAD_TREE_URI] = treeUri
                if (!displayPath.isNullOrBlank()) {
                    prefs[Keys.CUSTOM_DOWNLOAD_DISPLAY_PATH] = displayPath
                } else {
                    prefs.remove(Keys.CUSTOM_DOWNLOAD_DISPLAY_PATH)
                }
            }
        }
    }

    suspend fun setAllowWifiDownload(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.ALLOW_WIFI_DOWNLOAD] = enabled
        }
    }

    suspend fun setAllowMobileDataDownload(enabled: Boolean) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.ALLOW_MOBILE_DATA_DOWNLOAD] = enabled
        }
    }

    suspend fun setMaxConcurrentDownloads(limit: Int) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.MAX_CONCURRENT_DOWNLOADS] = limit.coerceIn(1, 6)
        }
    }

    suspend fun saveZingTvScheduledSlots(slots: List<ZingTvScheduledSlot>) {
        context.zingDataStore.edit { prefs ->
            prefs[Keys.ZING_TV_SCHEDULED_SLOTS_JSON] = ZingTvScheduler.serializeScheduledSlots(slots)
        }
    }

    suspend fun saveZingTvBreakPromo(campaign: ZingTvBreakPromoCampaign?) {
        context.zingDataStore.edit { prefs ->
            if (campaign == null) {
                prefs.remove(Keys.ZING_TV_BREAK_PROMO_JSON)
            } else {
                prefs[Keys.ZING_TV_BREAK_PROMO_JSON] = ZingTvScheduler.serializeBreakPromoCampaign(campaign)
            }
        }
    }

    suspend fun saveZingKidsPlaylistSchedule(schedule: ZingKidsPlaylistSchedule?) {
        context.zingDataStore.edit { prefs ->
            if (schedule == null) {
                prefs.remove(Keys.ZING_KIDS_PLAYLIST_JSON)
            } else {
                prefs[Keys.ZING_KIDS_PLAYLIST_JSON] = ZingKidsScheduler.serializePlaylistSchedule(schedule)
            }
        }
    }

    suspend fun saveOttCustomStreams(streams: Map<OttAppId, List<VideoItem>>) {
        context.zingDataStore.edit { prefs ->
            if (streams.isEmpty()) {
                prefs.remove(Keys.OTT_CUSTOM_STREAMS_JSON)
            } else {
                prefs[Keys.OTT_CUSTOM_STREAMS_JSON] = OttAppManager.serializeCustomStreamsMap(streams)
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    suspend fun clearAllPreferencesForTest() {
        context.zingDataStore.edit { prefs ->
            prefs.clear()
        }
    }

    private fun parseSavedPositions(raw: String?): Map<String, Long> {
        if (raw.isNullOrBlank()) return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Long>(obj.length())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val sec = obj.optLong(key, 0L)
                if (sec > 0L) {
                    result[key] = sec
                }
            }
            result
        }.getOrElse { emptyMap() }
    }
}
