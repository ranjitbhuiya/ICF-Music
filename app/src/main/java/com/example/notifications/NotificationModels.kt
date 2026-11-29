package com.example.notifications

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.example.data.local.LocalNotificationEntity
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

object NotificationConstants {
    const val BROADCAST_TOPIC = "icf_music_all_users"
    const val OWNER_EMAIL = "care.ranjitbhuiya@gmail.com"
    const val ANNOUNCEMENTS_CHANNEL_ID = "icf_music_announcements"
    const val EXTRA_OPEN_NOTIFICATION_ID = "com.icfmusic.player.EXTRA_OPEN_NOTIFICATION_ID"
    const val MAX_TITLE_LENGTH = 160
    const val MAX_MESSAGE_LENGTH = 4000
    const val MAX_VERSION_LENGTH = 40
    const val MAX_UPDATE_INFO_LENGTH = 1000
    const val MAX_URL_LENGTH = 512
}

enum class NotificationCategory(
    val wireValue: String,
    @StringRes val labelRes: Int
) {
    NEW_APP_UPDATE("NEW_APP_UPDATE", R.string.notif_cat_app_update),
    NEW_FEATURES("NEW_FEATURES", R.string.notif_cat_new_features),
    BUG_FIXES("BUG_FIXES", R.string.notif_cat_bug_fixes),
    IMPORTANT_ANNOUNCEMENT("IMPORTANT_ANNOUNCEMENT", R.string.notif_cat_important),
    MAINTENANCE_ALERT("MAINTENANCE_ALERT", R.string.notif_cat_maintenance),
    DEVELOPER_NEWS("DEVELOPER_NEWS", R.string.notif_cat_developer_news);

    companion object {
        fun fromWire(value: String?): NotificationCategory =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) }
                ?: IMPORTANT_ANNOUNCEMENT
    }
}

enum class DeliveryStatus(
    val wireValue: String,
    @StringRes val labelRes: Int
) {
    QUEUED("QUEUED", R.string.notif_status_queued),
    SENT("SENT", R.string.notif_status_sent),
    SCHEDULED("SCHEDULED", R.string.notif_status_scheduled),
    FAILED("FAILED", R.string.notif_status_failed);

    companion object {
        fun fromWire(value: String?): DeliveryStatus =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: QUEUED
    }
}

enum class NotificationFilter(@StringRes val labelRes: Int) {
    ALL(R.string.notif_filter_all),
    UNREAD(R.string.notif_filter_unread),
    READ(R.string.notif_filter_read)
}

object NotificationUrlValidator {
    private val HTTPS_PATTERN = Regex("^https://[^\\s]+$")

    fun isValidOptionalHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.length > NotificationConstants.MAX_URL_LENGTH) return false
        return HTTPS_PATTERN.matches(trimmed)
    }

    fun sanitizeOptionalHttpsUrl(rawUrl: String?): String {
        val trimmed = rawUrl?.trim().orEmpty()
        return if (isValidOptionalHttpsUrl(trimmed)) trimmed else ""
    }
}

@Keep
@IgnoreExtraProperties
data class CloudAnnouncement(
    @DocumentId val id: String = "",
    val title: String = "",
    val message: String = "",
    val category: String = NotificationCategory.IMPORTANT_ANNOUNCEMENT.wireValue,
    val imageUrl: String = "",
    val releaseVersion: String = "",
    val updateInfo: String = "",
    val updateUrl: String = "",
    val targetTopic: String = NotificationConstants.BROADCAST_TOPIC,
    val deliveryStatus: String = DeliveryStatus.QUEUED.wireValue,
    val published: Boolean = true,
    val authorUid: String = "",
    val authorEmail: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null,
    val scheduledAtMs: Long = 0L,
    val deliveredCount: Long = 0L,
    val failedTokenCount: Long = 0L
)

data class NotificationItem(
    val id: String,
    val title: String,
    val message: String,
    val category: NotificationCategory,
    val imageUrl: String = "",
    val releaseVersion: String = "",
    val updateInfo: String = "",
    val updateUrl: String = "",
    val targetTopic: String = NotificationConstants.BROADCAST_TOPIC,
    val deliveryStatus: DeliveryStatus = DeliveryStatus.SENT,
    val createdAtMs: Long = 0L,
    val receivedAtMs: Long = 0L,
    val isRead: Boolean = false
) {
    val displayTimestampMs: Long
        get() = if (createdAtMs > 0L) createdAtMs else receivedAtMs

    val hasValidUpdateLink: Boolean
        get() = updateUrl.isNotBlank() && NotificationUrlValidator.isValidOptionalHttpsUrl(updateUrl)

    val hasValidImageUrl: Boolean
        get() = imageUrl.isNotBlank() && NotificationUrlValidator.isValidOptionalHttpsUrl(imageUrl)
}

fun LocalNotificationEntity.toUiModel(): NotificationItem = NotificationItem(
    id = id,
    title = title,
    message = message,
    category = NotificationCategory.fromWire(category),
    imageUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(imageUrl),
    releaseVersion = releaseVersion,
    updateInfo = updateInfo,
    updateUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(updateUrl),
    targetTopic = targetTopic,
    deliveryStatus = DeliveryStatus.fromWire(deliveryStatus),
    createdAtMs = createdAtMs,
    receivedAtMs = receivedAtMs,
    isRead = isRead
)

data class NotificationComposeDraft(
    val title: String = "",
    val message: String = "",
    val category: NotificationCategory = NotificationCategory.NEW_APP_UPDATE,
    val imageUrl: String = "",
    val releaseVersion: String = "",
    val updateInfo: String = "",
    val updateUrl: String = "",
    val scheduleEnabled: Boolean = false,
    val scheduleDelayMinutes: Int = 30
)

data class AuthAccountState(
    val uid: String? = null,
    val email: String? = null,
    val displayName: String? = null,
    val photoUrl: String? = null,
    val emailVerified: Boolean = false,
    val isVerifiedOwner: Boolean = false,
    val isAuthLoading: Boolean = false
) {
    val isSignedIn: Boolean get() = !uid.isNullOrBlank()
}
