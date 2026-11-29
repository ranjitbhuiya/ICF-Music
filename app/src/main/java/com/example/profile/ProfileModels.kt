package com.example.profile

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AccountRole(val wireValue: String) {
    NORMAL_USER("NORMAL_USER"),
    OWNER("OWNER");

    val isOwner: Boolean get() = this == OWNER

    companion object {
        fun fromWire(value: String?): AccountRole =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: NORMAL_USER
    }
}

enum class ProfileAccountMode {
    NONE,
    LOCAL,
    GOOGLE
}

data class LocalUserProfile(
    val id: String = "",
    val fullName: String = "",
    val username: String = "",
    val dobEpochMs: Long = 0L,
    val city: String = "",
    val photoPath: String? = null,
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L
) {
    val isConfigured: Boolean
        get() = fullName.isNotBlank() && username.isNotBlank()
}

@Keep
@IgnoreExtraProperties
data class CloudUserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val fullName: String = "",
    val username: String = "",
    val email: String = "",
    val googleAccountId: String = "",
    val photoUrl: String = "",
    val customPhotoUrl: String = "",
    val city: String = "",
    val dobEpochMs: Long = 0L,
    val accountType: String = "GOOGLE",
    val role: String = AccountRole.NORMAL_USER.wireValue,
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null
)

data class ActiveProfileUiState(
    val mode: ProfileAccountMode = ProfileAccountMode.NONE,
    val role: AccountRole = AccountRole.NORMAL_USER,
    val localProfile: LocalUserProfile? = null,
    val registeredLocalUsernames: Set<String> = emptySet(),
    val googleUid: String? = null,
    val googleAccountId: String = "",
    val googleEmail: String? = null,
    val googleFullName: String? = null,
    val googleUsername: String = "",
    val googlePhotoUrl: String? = null,
    val googleCustomPhotoUrl: String? = null,
    val googleLocalPhotoPath: String? = null,
    val googleCity: String = "",
    val googleDobEpochMs: Long = 0L,
    val isAuthLoading: Boolean = false,
    val isSavingProfile: Boolean = false,
    val isDeletingAccount: Boolean = false,
    val sessionExpiredNotice: Boolean = false
) {
    val isGoogleConnected: Boolean get() = mode == ProfileAccountMode.GOOGLE && !googleUid.isNullOrBlank()
    val hasLocalProfile: Boolean get() = localProfile?.isConfigured == true
    val isVerifiedOwner: Boolean get() = isGoogleConnected && role == AccountRole.OWNER

    val effectiveFullName: String
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleFullName?.takeIf { it.isNotBlank() }
                ?: googleEmail?.substringBefore('@')?.takeIf { it.isNotBlank() }
                ?: "ICF Listener"
            ProfileAccountMode.LOCAL -> localProfile?.fullName?.takeIf { it.isNotBlank() }
                ?: "ICF Listener"
            ProfileAccountMode.NONE -> "ICF Listener"
        }

    val effectiveUsername: String
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleUsername
            ProfileAccountMode.LOCAL -> localProfile?.username.orEmpty()
            ProfileAccountMode.NONE -> ""
        }

    val effectiveCity: String
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleCity
            ProfileAccountMode.LOCAL -> localProfile?.city.orEmpty()
            ProfileAccountMode.NONE -> ""
        }

    val effectiveDobEpochMs: Long
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleDobEpochMs
            ProfileAccountMode.LOCAL -> localProfile?.dobEpochMs ?: 0L
            ProfileAccountMode.NONE -> 0L
        }

    val effectiveLocalPhotoPath: String?
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleLocalPhotoPath
            ProfileAccountMode.LOCAL -> localProfile?.photoPath
            ProfileAccountMode.NONE -> null
        }

    val effectiveRemotePhotoUrl: String?
        get() = when (mode) {
            ProfileAccountMode.GOOGLE -> googleCustomPhotoUrl?.takeIf { it.isNotBlank() }
                ?: googlePhotoUrl?.takeIf { it.isNotBlank() }
            else -> null
        }
}

sealed interface UsernameValidationResult {
    data object Valid : UsernameValidationResult
    data object Blank : UsernameValidationResult
    data object TooShortOrLong : UsernameValidationResult
    data object InvalidCharacters : UsernameValidationResult
    data object AlreadyTaken : UsernameValidationResult
}

object ProfileValidators {
    const val MIN_USERNAME_LENGTH = 3
    const val MAX_USERNAME_LENGTH = 24
    const val MAX_FULL_NAME_LENGTH = 80
    const val MAX_CITY_LENGTH = 80
    const val MIN_DOB_EPOCH_MS = -2208988800000L // 1900-01-01
    const val MAX_DOB_EPOCH_MS = 4102444800000L  // 2100-01-01

    private val USERNAME_REGEX = Regex("^[a-zA-Z0-9._]{3,24}$")
    private val HTTPS_REGEX = Regex("^https://[^\\s]+$")

    fun normalizeUsername(raw: String): String = raw.trim().removePrefix("@").lowercase(Locale.US)

    fun validateLocalUsername(
        raw: String,
        existingTakenUsernames: Set<String>,
        currentProfileUsername: String? = null
    ): UsernameValidationResult {
        val cleaned = normalizeUsername(raw)
        if (cleaned.isEmpty()) return UsernameValidationResult.Blank
        if (cleaned.length < MIN_USERNAME_LENGTH || cleaned.length > MAX_USERNAME_LENGTH) {
            return UsernameValidationResult.TooShortOrLong
        }
        if (!USERNAME_REGEX.matches(cleaned)) {
            return UsernameValidationResult.InvalidCharacters
        }
        val currentNormalized = currentProfileUsername?.let { normalizeUsername(it) }.orEmpty()
        val conflict = existingTakenUsernames.any { taken ->
            val t = normalizeUsername(taken)
            t == cleaned && t != currentNormalized
        }
        if (conflict) return UsernameValidationResult.AlreadyTaken
        return UsernameValidationResult.Valid
    }

    fun validateOptionalGoogleUsername(raw: String): UsernameValidationResult {
        val cleaned = normalizeUsername(raw)
        if (cleaned.isEmpty()) return UsernameValidationResult.Valid
        if (cleaned.length < MIN_USERNAME_LENGTH || cleaned.length > MAX_USERNAME_LENGTH) {
            return UsernameValidationResult.TooShortOrLong
        }
        if (!USERNAME_REGEX.matches(cleaned)) {
            return UsernameValidationResult.InvalidCharacters
        }
        return UsernameValidationResult.Valid
    }

    fun isValidFullName(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.isNotEmpty() && trimmed.length <= MAX_FULL_NAME_LENGTH
    }

    fun isValidCity(raw: String): Boolean = raw.trim().length <= MAX_CITY_LENGTH

    fun isValidDobEpochMs(dobEpochMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (dobEpochMs == 0L) return true
        return dobEpochMs in MIN_DOB_EPOCH_MS..minOf(nowMs, MAX_DOB_EPOCH_MS)
    }

    fun sanitizeOptionalHttpsUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (trimmed.isNotEmpty() && trimmed.length <= 1024 && HTTPS_REGEX.matches(trimmed)) {
            trimmed
        } else {
            ""
        }
    }

    fun formatDobDisplay(dobEpochMs: Long): String {
        if (dobEpochMs == 0L) return ""
        val formatter = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return formatter.format(Date(dobEpochMs))
    }
}
