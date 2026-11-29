package com.example.play

import androidx.annotation.Keep
import androidx.annotation.StringRes
import com.example.R
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

object PlayConstants {
    const val MAX_TITLE_LENGTH = 180
    const val MAX_DESCRIPTION_LENGTH = 4000
    const val MAX_URL_LENGTH = 1024
    const val MAX_DURATION_SEC = 86400
}

enum class PlayContentType(
    val wireValue: String,
    val isVideoType: Boolean,
    val defaultCategory: PlayCategory,
    @StringRes val labelRes: Int
) {
    VIDEO("VIDEO", true, PlayCategory.ENTERTAINMENT, R.string.play_type_video),
    MUSIC_VIDEO("MUSIC_VIDEO", true, PlayCategory.MUSIC_VIDEOS, R.string.play_type_music_video),
    SHORT_VIDEO("SHORT_VIDEO", true, PlayCategory.SHORT_VIDEOS, R.string.play_type_short_video),
    MOVIE_TRAILER("MOVIE_TRAILER", true, PlayCategory.MOVIE_TRAILERS, R.string.play_type_movie_trailer),
    ENTERTAINMENT_VIDEO("ENTERTAINMENT_VIDEO", true, PlayCategory.ENTERTAINMENT, R.string.play_type_entertainment_video),
    DEVOTIONAL_VIDEO("DEVOTIONAL_VIDEO", true, PlayCategory.DEVOTIONAL_VIDEOS, R.string.play_type_devotional_video),
    PROMOTIONAL_POSTER("PROMOTIONAL_POSTER", false, PlayCategory.ANNOUNCEMENTS, R.string.play_type_poster),
    IMAGE_POST("IMAGE_POST", false, PlayCategory.ANNOUNCEMENTS, R.string.play_type_image_post),
    ANNOUNCEMENT_POST("ANNOUNCEMENT_POST", false, PlayCategory.ANNOUNCEMENTS, R.string.play_type_announcement),
    FEATURED_POST("FEATURED_POST", false, PlayCategory.ANNOUNCEMENTS, R.string.play_type_featured_post);

    companion object {
        fun fromWire(value: String?): PlayContentType =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: VIDEO
    }
}

enum class PlayCategory(
    val wireValue: String,
    @StringRes val labelRes: Int
) {
    ENTERTAINMENT("ENTERTAINMENT", R.string.play_cat_entertainment),
    MUSIC_VIDEOS("MUSIC_VIDEOS", R.string.play_cat_music_videos),
    DEVOTIONAL_VIDEOS("DEVOTIONAL_VIDEOS", R.string.play_cat_devotional_videos),
    SHORT_VIDEOS("SHORT_VIDEOS", R.string.play_cat_short_videos),
    MOVIE_TRAILERS("MOVIE_TRAILERS", R.string.play_cat_movie_trailers),
    ANNOUNCEMENTS("ANNOUNCEMENTS", R.string.play_cat_announcements);

    companion object {
        fun fromWire(value: String?): PlayCategory =
            entries.firstOrNull { it.wireValue.equals(value, ignoreCase = true) } ?: ENTERTAINMENT
    }
}

enum class PlayFeedFilter(@StringRes val labelRes: Int) {
    ALL(R.string.play_filter_all),
    FEATURED(R.string.play_section_featured),
    TRENDING(R.string.play_section_trending),
    MUSIC_VIDEOS(R.string.play_cat_music_videos),
    ENTERTAINMENT(R.string.play_cat_entertainment),
    DEVOTIONAL_VIDEOS(R.string.play_cat_devotional_videos),
    SHORT_VIDEOS(R.string.play_cat_short_videos),
    MOVIE_TRAILERS(R.string.play_cat_movie_trailers),
    ANNOUNCEMENTS(R.string.play_cat_announcements)
}

object PlayUrlValidator {
    private val HTTPS_PATTERN = Regex("^https://[^\\s]+$")

    fun isValidOptionalHttpsUrl(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        if (trimmed.length > PlayConstants.MAX_URL_LENGTH) return false
        return HTTPS_PATTERN.matches(trimmed)
    }

    fun sanitizeOptionalHttpsUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        return if (isValidOptionalHttpsUrl(trimmed)) trimmed else ""
    }

    fun isDirectPlayableMediaStream(url: String): Boolean {
        if (url.isBlank() || !isValidOptionalHttpsUrl(url)) return false
        val lower = url.lowercase()
        val pathPart = lower.substringBefore('?')
        return pathPart.endsWith(".mp4") ||
            pathPart.endsWith(".m3u8") ||
            pathPart.endsWith(".webm") ||
            pathPart.endsWith(".mpd") ||
            pathPart.endsWith(".mov") ||
            pathPart.endsWith(".mkv") ||
            lower.contains("firebasestorage.googleapis.com") ||
            lower.contains("storage.googleapis.com")
    }
}

@Keep
@IgnoreExtraProperties
data class CloudPlayContent(
    @DocumentId val id: String = "",
    val title: String = "",
    val description: String = "",
    val contentType: String = PlayContentType.VIDEO.wireValue,
    val category: String = PlayCategory.ENTERTAINMENT.wireValue,
    val streamUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Long = 0L,
    val featured: Boolean = false,
    val trending: Boolean = false,
    val likesEnabled: Boolean = true,
    val likeCount: Long = 0L,
    val viewCount: Long = 0L,
    val published: Boolean = false,
    val authorUid: String = "",
    val authorEmail: String = "",
    @ServerTimestamp val createdAt: Date? = null,
    @ServerTimestamp val updatedAt: Date? = null,
    val publishedAtMs: Long = 0L
)

data class PlayContentItem(
    val id: String,
    val title: String,
    val description: String,
    val contentType: PlayContentType,
    val category: PlayCategory,
    val streamUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSec: Long = 0L,
    val featured: Boolean = false,
    val trending: Boolean = false,
    val likesEnabled: Boolean = true,
    val likeCount: Long = 0L,
    val viewCount: Long = 0L,
    val published: Boolean = true,
    val authorEmail: String = "",
    val createdAtMs: Long = 0L,
    val publishedAtMs: Long = 0L
) {
    val sortTimestampMs: Long
        get() = when {
            publishedAtMs > 0L -> publishedAtMs
            createdAtMs > 0L -> createdAtMs
            else -> 0L
        }

    val isVideo: Boolean
        get() = contentType.isVideoType || streamUrl.isNotBlank()

    val hasValidStreamUrl: Boolean
        get() = streamUrl.isNotBlank() && PlayUrlValidator.isValidOptionalHttpsUrl(streamUrl)

    val hasValidThumbnailUrl: Boolean
        get() = thumbnailUrl.isNotBlank() && PlayUrlValidator.isValidOptionalHttpsUrl(thumbnailUrl)

    val isDirectPlayableStream: Boolean
        get() = PlayUrlValidator.isDirectPlayableMediaStream(streamUrl)
}

fun CloudPlayContent.toUiModel(): PlayContentItem = PlayContentItem(
    id = id,
    title = title,
    description = description,
    contentType = PlayContentType.fromWire(contentType),
    category = PlayCategory.fromWire(category),
    streamUrl = PlayUrlValidator.sanitizeOptionalHttpsUrl(streamUrl),
    thumbnailUrl = PlayUrlValidator.sanitizeOptionalHttpsUrl(thumbnailUrl),
    durationSec = durationSec.coerceAtLeast(0L),
    featured = featured,
    trending = trending,
    likesEnabled = likesEnabled,
    likeCount = likeCount.coerceAtLeast(0L),
    viewCount = viewCount.coerceAtLeast(0L),
    published = published,
    authorEmail = authorEmail,
    createdAtMs = createdAt?.time ?: 0L,
    publishedAtMs = publishedAtMs.coerceAtLeast(0L)
)

data class PlayContentDraft(
    val editingId: String? = null,
    val title: String = "",
    val description: String = "",
    val contentType: PlayContentType = PlayContentType.MUSIC_VIDEO,
    val category: PlayCategory = PlayCategory.MUSIC_VIDEOS,
    val streamUrl: String = "",
    val thumbnailUrl: String = "",
    val durationSecText: String = "",
    val featured: Boolean = false,
    val trending: Boolean = false,
    val likesEnabled: Boolean = true,
    val sendPushNotification: Boolean = false,
    val notificationBody: String = ""
)

sealed interface PlayFeedUiState {
    data object SignedOut : PlayFeedUiState
    data object Loading : PlayFeedUiState
    data class Loaded(val items: List<PlayContentItem>) : PlayFeedUiState
    data class Error(val message: String) : PlayFeedUiState
}

fun formatPlayDuration(durationSec: Long): String {
    if (durationSec <= 0L) return ""
    val hours = durationSec / 3600L
    val mins = (durationSec % 3600L) / 60L
    val secs = durationSec % 60L
    return if (hours > 0L) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", hours, mins, secs)
    } else {
        String.format(java.util.Locale.US, "%d:%02d", mins, secs)
    }
}
