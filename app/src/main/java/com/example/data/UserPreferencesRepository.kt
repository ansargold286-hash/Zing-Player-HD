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
    val defaultAspectMode: AspectMode = AspectMode.AUTO,
    val defaultPlaybackSpeed: Float = 1.0f,
    val autoPlayNext: Boolean = true,
    val hardwareDecoderEnabled: Boolean = true,
    val subtitlesDefaultOn: Boolean = false,
    val githubRepoSlug: String = GitHubUpdateChecker.DEFAULT_REPO_SLUG,
    val autoCheckUpdates: Boolean = true,
    val hasPromptedMediaPermission: Boolean = false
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

        UserPreferences(
            favoriteIds = favorites,
            defaultAspectMode = aspect,
            defaultPlaybackSpeed = speed,
            autoPlayNext = autoNext,
            hardwareDecoderEnabled = hw,
            subtitlesDefaultOn = ccDefault,
            githubRepoSlug = repoSlug,
            autoCheckUpdates = autoUpdates,
            hasPromptedMediaPermission = hasPromptedPerm
        )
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
}
