package com.example.profile

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

private val Context.icfLocalProfileDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "icf_local_user_profiles"
)

data class LocalProfileSnapshot(
    val activeProfile: LocalUserProfile? = null,
    val registeredUsernames: Set<String> = emptySet(),
    val googleLocalPhotoByUid: Map<String, String> = emptyMap()
)

class LocalProfileStore(private val context: Context) {

    private object Keys {
        val PROFILE_ID = stringPreferencesKey("local_profile_id")
        val FULL_NAME = stringPreferencesKey("local_full_name")
        val USERNAME = stringPreferencesKey("local_username")
        val DOB_EPOCH_MS = longPreferencesKey("local_dob_epoch_ms")
        val CITY = stringPreferencesKey("local_city")
        val PHOTO_PATH = stringPreferencesKey("local_photo_path")
        val CREATED_AT_MS = longPreferencesKey("local_created_at_ms")
        val UPDATED_AT_MS = longPreferencesKey("local_updated_at_ms")
        val REGISTERED_USERNAMES = stringSetPreferencesKey("registered_local_usernames")
        val GOOGLE_LOCAL_PHOTOS = stringSetPreferencesKey("google_local_photo_entries")
    }

    val snapshotFlow: Flow<LocalProfileSnapshot> = context.icfLocalProfileDataStore.data.map { prefs ->
        val fullName = prefs[Keys.FULL_NAME].orEmpty().trim()
        val username = prefs[Keys.USERNAME].orEmpty().trim()
        val profile = if (fullName.isNotBlank() && username.isNotBlank()) {
            LocalUserProfile(
                id = prefs[Keys.PROFILE_ID]?.takeIf { it.isNotBlank() } ?: "local_primary",
                fullName = fullName,
                username = username,
                dobEpochMs = prefs[Keys.DOB_EPOCH_MS] ?: 0L,
                city = prefs[Keys.CITY].orEmpty().trim(),
                photoPath = prefs[Keys.PHOTO_PATH]?.takeIf { it.isNotBlank() },
                createdAtMs = prefs[Keys.CREATED_AT_MS] ?: 0L,
                updatedAtMs = prefs[Keys.UPDATED_AT_MS] ?: 0L
            )
        } else {
            null
        }
        val usernames = prefs[Keys.REGISTERED_USERNAMES] ?: emptySet()
        val googlePhotos = (prefs[Keys.GOOGLE_LOCAL_PHOTOS] ?: emptySet())
            .mapNotNull { entry ->
                val sep = entry.indexOf('|')
                if (sep <= 0 || sep >= entry.lastIndex) null
                else entry.substring(0, sep) to entry.substring(sep + 1)
            }
            .toMap()

        LocalProfileSnapshot(
            activeProfile = profile,
            registeredUsernames = usernames,
            googleLocalPhotoByUid = googlePhotos
        )
    }

    suspend fun saveLocalProfile(
        fullName: String,
        username: String,
        dobEpochMs: Long,
        city: String,
        photoPath: String?
    ): Result<LocalUserProfile> {
        val cleanedName = fullName.trim()
        val normalizedUsername = ProfileValidators.normalizeUsername(username)
        val cleanedCity = city.trim()

        if (!ProfileValidators.isValidFullName(cleanedName)) {
            return Result.failure(IllegalArgumentException("Please enter your full name."))
        }
        if (!ProfileValidators.isValidCity(cleanedCity)) {
            return Result.failure(IllegalArgumentException("City name is too long."))
        }
        if (!ProfileValidators.isValidDobEpochMs(dobEpochMs)) {
            return Result.failure(IllegalArgumentException("Please select a valid date of birth."))
        }

        val current = snapshotFlow.first()
        val currentUsername = current.activeProfile?.username
        when (
            ProfileValidators.validateLocalUsername(
                raw = normalizedUsername,
                existingTakenUsernames = current.registeredUsernames,
                currentProfileUsername = currentUsername
            )
        ) {
            UsernameValidationResult.Blank ->
                return Result.failure(IllegalArgumentException("Username is required."))
            UsernameValidationResult.TooShortOrLong ->
                return Result.failure(IllegalArgumentException("Username must be 3–24 characters."))
            UsernameValidationResult.InvalidCharacters ->
                return Result.failure(
                    IllegalArgumentException("Username can only contain letters, numbers, dots, and underscores.")
                )
            UsernameValidationResult.AlreadyTaken ->
                return Result.failure(IllegalArgumentException("That username is already taken on this device."))
            UsernameValidationResult.Valid -> Unit
        }

        val now = System.currentTimeMillis()
        val existingId = current.activeProfile?.id?.takeIf { it.isNotBlank() }
            ?: "local_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val createdAt = current.activeProfile?.createdAtMs?.takeIf { it > 0L } ?: now
        val saved = LocalUserProfile(
            id = existingId,
            fullName = cleanedName,
            username = normalizedUsername,
            dobEpochMs = dobEpochMs,
            city = cleanedCity,
            photoPath = photoPath?.takeIf { it.isNotBlank() },
            createdAtMs = createdAt,
            updatedAtMs = now
        )

        context.icfLocalProfileDataStore.edit { prefs ->
            prefs[Keys.PROFILE_ID] = saved.id
            prefs[Keys.FULL_NAME] = saved.fullName
            prefs[Keys.USERNAME] = saved.username
            prefs[Keys.DOB_EPOCH_MS] = saved.dobEpochMs
            prefs[Keys.CITY] = saved.city
            if (saved.photoPath != null) {
                prefs[Keys.PHOTO_PATH] = saved.photoPath
            } else {
                prefs.remove(Keys.PHOTO_PATH)
            }
            prefs[Keys.CREATED_AT_MS] = saved.createdAtMs
            prefs[Keys.UPDATED_AT_MS] = saved.updatedAtMs

            val updatedUsernames = (prefs[Keys.REGISTERED_USERNAMES] ?: emptySet()).toMutableSet()
            if (!currentUsername.isNullOrBlank()) {
                updatedUsernames.remove(ProfileValidators.normalizeUsername(currentUsername))
            }
            updatedUsernames.add(normalizedUsername)
            prefs[Keys.REGISTERED_USERNAMES] = updatedUsernames
        }

        return Result.success(saved)
    }

    suspend fun updateLocalPhotoPath(photoPath: String?) {
        context.icfLocalProfileDataStore.edit { prefs ->
            if (photoPath.isNullOrBlank()) {
                prefs.remove(Keys.PHOTO_PATH)
            } else {
                prefs[Keys.PHOTO_PATH] = photoPath
            }
            prefs[Keys.UPDATED_AT_MS] = System.currentTimeMillis()
        }
    }

    suspend fun deleteLocalProfile(): String? {
        var oldPhotoPath: String? = null
        context.icfLocalProfileDataStore.edit { prefs ->
            oldPhotoPath = prefs[Keys.PHOTO_PATH]
            val oldUsername = prefs[Keys.USERNAME]
            prefs.remove(Keys.PROFILE_ID)
            prefs.remove(Keys.FULL_NAME)
            prefs.remove(Keys.USERNAME)
            prefs.remove(Keys.DOB_EPOCH_MS)
            prefs.remove(Keys.CITY)
            prefs.remove(Keys.PHOTO_PATH)
            prefs.remove(Keys.CREATED_AT_MS)
            prefs.remove(Keys.UPDATED_AT_MS)
            if (!oldUsername.isNullOrBlank()) {
                val updated = (prefs[Keys.REGISTERED_USERNAMES] ?: emptySet()).toMutableSet()
                updated.remove(ProfileValidators.normalizeUsername(oldUsername))
                prefs[Keys.REGISTERED_USERNAMES] = updated
            }
        }
        return oldPhotoPath
    }

    suspend fun setGoogleAccountLocalPhotoPath(uid: String, photoPath: String?) {
        if (uid.isBlank()) return
        context.icfLocalProfileDataStore.edit { prefs ->
            val existing = (prefs[Keys.GOOGLE_LOCAL_PHOTOS] ?: emptySet())
                .filterNot { it.startsWith("$uid|") }
                .toMutableSet()
            if (!photoPath.isNullOrBlank()) {
                existing.add("$uid|$photoPath")
            }
            prefs[Keys.GOOGLE_LOCAL_PHOTOS] = existing
        }
    }

    suspend fun reserveUsernameForTesting(username: String) {
        val norm = ProfileValidators.normalizeUsername(username)
        if (norm.isBlank()) return
        context.icfLocalProfileDataStore.edit { prefs ->
            val updated = (prefs[Keys.REGISTERED_USERNAMES] ?: emptySet()).toMutableSet()
            updated.add(norm)
            prefs[Keys.REGISTERED_USERNAMES] = updated
        }
    }
}
