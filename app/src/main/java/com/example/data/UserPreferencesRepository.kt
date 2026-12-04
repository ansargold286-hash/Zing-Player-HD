package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AspectMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.zingDataStore: DataStore<Preferences> by preferencesDataStore(name = "zing_player_prefs")

data class UserPreferences(
    val favoriteIds: Set<String> = emptySet(),
    val playlistIds: List<String> = listOf("nature", "dubai", "car"),
    val grantedFolderUris: Set<String> = emptySet(),
    val savedGalleryUris: Set<String> = emptySet(),
    val defaultAspectMode: AspectMode = AspectMode.AUTO,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val hardwareDecoderEnabled: Boolean = true,
    val subtitlesDefaultOn: Boolean = false,
    val githubRepoSlug: String = GitHubUpdateChecker.DEFAULT_REPO_SLUG,
    val autoCheckUpdates: Boolean = true
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val FAVORITE_IDS = stringSetPreferencesKey("favorite_ids")
        val PLAYLIST_ORDER = stringPreferencesKey("playlist_order")
        val GRANTED_FOLDER_URIS = stringSetPreferencesKey("granted_folder_uris")
        val SAVED_GALLERY_URIS = stringSetPreferencesKey("saved_gallery_uris")
        val DEFAULT_ASPECT = stringPreferencesKey("default_aspect")
        val DEFAULT_SPEED = floatPreferencesKey("default_speed")
        val AUTO_PLAY_NEXT = booleanPreferencesKey("auto_play_next")
        val HW_DECODER = booleanPreferencesKey("hw_decoder")
        val SUBTITLES_DEFAULT = booleanPreferencesKey("subtitles_default")
        val GITHUB_REPO_SLUG = stringPreferencesKey("github_repo_slug")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
    }

    val preferencesFlow: Flow<UserPreferences> = context.zingDataStore.data.map { prefs ->
        val favorites = prefs[Keys.FAVORITE_IDS] ?: emptySet()
        val playlistRaw = prefs[Keys.PLAYLIST_ORDER]
        val playlist = if (playlistRaw == null) {
            listOf("nature", "dubai", "car")
        } else {
            playlistRaw.split(",").filter { it.isNotBlank() }
        }
        val folderUris = prefs[Keys.GRANTED_FOLDER_URIS] ?: emptySet()
        val galleryUris = prefs[Keys.SAVED_GALLERY_URIS] ?: emptySet()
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

        UserPreferences(
            favoriteIds = favorites,
            playlistIds = playlist,
            grantedFolderUris = folderUris,
            savedGalleryUris = galleryUris,
            defaultAspectMode = aspect,
            defaultPlaybackSpeed = speed,
            autoPlayNext = autoNext,
            hardwareDecoderEnabled = hw,
            subtitlesDefaultOn = ccDefault,
            githubRepoSlug = repoSlug,
            autoCheckUpdates = autoUpdates
        )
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

    suspend fun addGrantedFolderUri(uriString: String) {
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.GRANTED_FOLDER_URIS]?.toMutableSet() ?: mutableSetOf()
            current.add(uriString)
            prefs[Keys.GRANTED_FOLDER_URIS] = current
        }
    }

    suspend fun addSavedGalleryUris(uriStrings: Collection<String>) {
        if (uriStrings.isEmpty()) return
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_GALLERY_URIS]?.toMutableSet() ?: mutableSetOf()
            current.addAll(uriStrings)
            prefs[Keys.SAVED_GALLERY_URIS] = current
        }
    }

    suspend fun removeSavedGalleryUri(uriString: String) {
        context.zingDataStore.edit { prefs ->
            val current = prefs[Keys.SAVED_GALLERY_URIS]?.toMutableSet() ?: return@edit
            current.remove(uriString)
            prefs[Keys.SAVED_GALLERY_URIS] = current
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

    suspend fun togglePlaylistItem(videoId: String) {
        context.zingDataStore.edit { prefs ->
            val current = (prefs[Keys.PLAYLIST_ORDER]?.split(",")?.filter { it.isNotBlank() }
                ?: listOf("nature", "dubai", "car")).toMutableList()
            if (current.contains(videoId)) {
                current.remove(videoId)
            } else {
                current.add(videoId)
            }
            prefs[Keys.PLAYLIST_ORDER] = current.joinToString(",")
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
}
