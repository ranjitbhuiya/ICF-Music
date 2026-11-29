package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.AccentPreset
import com.example.model.AppPreferences
import com.example.model.AppThemeMode
import com.example.model.RepeatMode
import com.example.model.SortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.icfPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "icf_music_preferences"
)

class AppPreferencesStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val DEFAULT_SORT = stringPreferencesKey("default_sort")
        val LISTENER_NAME = stringPreferencesKey("listener_name")
        val PROFILE_PHOTO_PATH = stringPreferencesKey("profile_photo_path")
        val APP_LANGUAGE_TAG = stringPreferencesKey("app_language_tag")
        val AUTO_SCAN_ON_LAUNCH = booleanPreferencesKey("auto_scan_on_launch")
        val PUSH_NOTIFICATIONS_ENABLED = booleanPreferencesKey("push_notifications_enabled")
        val DEVICE_INSTALL_ID = stringPreferencesKey("device_install_id")
        val LAST_SONG_ID = longPreferencesKey("last_song_id")
        val LAST_POSITION_MS = longPreferencesKey("last_position_ms")
        val SHUFFLE_ENABLED = booleanPreferencesKey("shuffle_enabled")
        val REPEAT_MODE = stringPreferencesKey("repeat_mode")
        val SAVED_QUEUE_IDS = stringPreferencesKey("saved_queue_ids")
    }

    val preferencesFlow: Flow<AppPreferences> = context.icfPreferencesDataStore.data.map { prefs ->
        val rawQueue = prefs[Keys.SAVED_QUEUE_IDS].orEmpty()
        val parsedQueue = if (rawQueue.isBlank()) {
            emptyList()
        } else {
            rawQueue.split(',').mapNotNull { it.trim().toLongOrNull() }
        }
        AppPreferences(
            themeMode = AppThemeMode.fromName(prefs[Keys.THEME_MODE]),
            accentPreset = AccentPreset.fromName(prefs[Keys.ACCENT_PRESET]),
            defaultSort = SortOption.fromName(prefs[Keys.DEFAULT_SORT]),
            listenerName = prefs[Keys.LISTENER_NAME]?.takeIf { it.isNotBlank() } ?: "ICF Listener",
            profilePhotoPath = prefs[Keys.PROFILE_PHOTO_PATH]?.takeIf { it.isNotBlank() },
            appLanguageTag = com.example.localization.LanguageManager.normalizeLanguageTag(
                prefs[Keys.APP_LANGUAGE_TAG]
            ),
            autoScanOnLaunch = prefs[Keys.AUTO_SCAN_ON_LAUNCH] ?: true,
            pushNotificationsEnabled = prefs[Keys.PUSH_NOTIFICATIONS_ENABLED] ?: true,
            lastPlayedSongId = prefs[Keys.LAST_SONG_ID] ?: -1L,
            lastPositionMs = prefs[Keys.LAST_POSITION_MS] ?: 0L,
            shuffleEnabled = prefs[Keys.SHUFFLE_ENABLED] ?: false,
            repeatMode = RepeatMode.fromName(prefs[Keys.REPEAT_MODE]),
            savedQueueIds = parsedQueue
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun setAccentPreset(preset: AccentPreset) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.ACCENT_PRESET] = preset.name
        }
    }

    suspend fun setDefaultSort(sortOption: SortOption) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.DEFAULT_SORT] = sortOption.name
        }
    }

    suspend fun setListenerName(name: String) {
        val cleaned = name.trim().ifBlank { "ICF Listener" }
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.LISTENER_NAME] = cleaned
        }
    }

    suspend fun setProfilePhotoPath(path: String?) {
        context.icfPreferencesDataStore.edit { prefs ->
            if (path.isNullOrBlank()) {
                prefs.remove(Keys.PROFILE_PHOTO_PATH)
            } else {
                prefs[Keys.PROFILE_PHOTO_PATH] = path
            }
        }
    }

    suspend fun setAppLanguageTag(languageTag: String) {
        val normalized = com.example.localization.LanguageManager.normalizeLanguageTag(languageTag)
        com.example.localization.LanguageManager.saveBootstrapLanguageTag(context, normalized)
        com.example.localization.LanguageManager.syncPlatformLocaleManager(context, normalized)
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE_TAG] = normalized
        }
    }

    suspend fun setAutoScanOnLaunch(enabled: Boolean) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.AUTO_SCAN_ON_LAUNCH] = enabled
        }
    }

    suspend fun setPushNotificationsEnabled(enabled: Boolean) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.PUSH_NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun getOrCreateDeviceInstallId(): String {
        var resolved = ""
        context.icfPreferencesDataStore.edit { prefs ->
            val existing = prefs[Keys.DEVICE_INSTALL_ID]
            if (!existing.isNullOrBlank()) {
                resolved = existing
            } else {
                val generated = "dev_" + java.util.UUID.randomUUID().toString().replace("-", "").take(24)
                prefs[Keys.DEVICE_INSTALL_ID] = generated
                resolved = generated
            }
        }
        return resolved
    }

    suspend fun savePlaybackState(
        songId: Long,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        queueSongIds: List<Long>
    ) {
        context.icfPreferencesDataStore.edit { prefs ->
            prefs[Keys.LAST_SONG_ID] = songId
            prefs[Keys.LAST_POSITION_MS] = positionMs.coerceAtLeast(0L)
            prefs[Keys.SHUFFLE_ENABLED] = shuffleEnabled
            prefs[Keys.REPEAT_MODE] = repeatMode.name
            prefs[Keys.SAVED_QUEUE_IDS] = queueSongIds.take(200).joinToString(",")
        }
    }
}
