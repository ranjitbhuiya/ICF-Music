package com.example.model

import android.net.Uri
import java.util.Locale

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val contentUri: Uri,
    val albumArtUri: Uri,
    val filePath: String,
    val folderName: String,
    val folderPath: String,
    val fileSizeBytes: Long,
    val dateAddedSec: Long,
    val mimeType: String,
    val displayName: String,
    val genre: String = ""
) {
    val isInDownloadsFolder: Boolean
        get() {
            val pathLower = folderPath.lowercase(Locale.US)
            val folderLower = folderName.lowercase(Locale.US)
            return folderLower == "download" ||
                folderLower == "downloads" ||
                pathLower.contains("/download") ||
                pathLower.contains("downloads/") ||
                pathLower.startsWith("download") ||
                folderLower.contains("telegram") ||
                folderLower.contains("whatsapp") ||
                folderLower.contains("snaptube") ||
                folderLower.contains("vidmate")
        }
}

data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val artworkUri: Uri,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
}

data class ArtistGroup(
    val name: String,
    val artworkUri: Uri?,
    val songs: List<Song>,
    val albumCount: Int
) {
    val songCount: Int get() = songs.size
}

data class FolderGroup(
    val folderName: String,
    val folderPath: String,
    val artworkUri: Uri?,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
}

data class GenreGroup(
    val name: String,
    val artworkUri: Uri?,
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
}

data class LocalMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUri: Uri?,
    val songs: List<Song>
)

data class PlaylistWithSongs(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val songs: List<Song>,
    val customArtworkPath: String? = null
) {
    val songCount: Int get() = songs.size
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
    val artworkUri: Uri? get() = songs.firstOrNull()?.albumArtUri
    val hasCustomArtwork: Boolean
        get() {
            val path = customArtworkPath?.takeIf { it.isNotBlank() } ?: return false
            return java.io.File(path).let { it.exists() && it.isFile && it.length() > 0L }
        }
    val artworkModel: Any?
        get() {
            val path = customArtworkPath?.takeIf { it.isNotBlank() }
            val file = path?.let { java.io.File(it) }
            return if (file != null && file.exists() && file.isFile && file.length() > 0L) file else artworkUri
        }
}

data class RecentHistoryItem(
    val song: Song,
    val playedAt: Long,
    val playCount: Int
)

enum class BottomNavTab(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    HOME("Home", com.example.R.string.nav_home),
    EXPLORE("Explore", com.example.R.string.nav_explore),
    LIBRARY("Library", com.example.R.string.nav_library),
    PLAY("Play", com.example.R.string.nav_play),
    PROFILE("Profile", com.example.R.string.nav_profile)
}

enum class LibraryCategoryTab(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    SONGS("All Songs", com.example.R.string.tab_all_songs),
    PLAYLISTS("Playlists", com.example.R.string.tab_playlists),
    FAVORITES("Favorites", com.example.R.string.tab_favorites),
    ALBUMS("Albums", com.example.R.string.tab_albums),
    ARTISTS("Artists", com.example.R.string.tab_artists),
    FOLDERS("Folders", com.example.R.string.tab_folders),
    RECENTLY_PLAYED("Recently Played", com.example.R.string.tab_recently_played)
}

enum class SortOption(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    TITLE_ASC("A to Z", com.example.R.string.sort_title_asc),
    TITLE_DESC("Z to A", com.example.R.string.sort_title_desc),
    RECENTLY_ADDED("Recently Added", com.example.R.string.sort_recently_added),
    RECENTLY_PLAYED("Recently Played", com.example.R.string.sort_recently_played),
    DURATION_DESC("Duration", com.example.R.string.sort_duration),
    ARTIST_ASC("Artist", com.example.R.string.sort_artist),
    ALBUM_ASC("Album", com.example.R.string.sort_album);

    companion object {
        fun fromName(name: String?): SortOption =
            entries.firstOrNull { it.name == name } ?: TITLE_ASC
    }
}

enum class RepeatMode(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    OFF("Repeat Off", com.example.R.string.repeat_off),
    ALL("Repeat All", com.example.R.string.repeat_all),
    ONE("Repeat One", com.example.R.string.repeat_one);

    fun next(): RepeatMode = when (this) {
        OFF -> ALL
        ALL -> ONE
        ONE -> OFF
    }

    companion object {
        fun fromName(name: String?): RepeatMode =
            entries.firstOrNull { it.name == name } ?: OFF
    }
}

enum class AppThemeMode(
    val label: String,
    val subtitle: String,
    @androidx.annotation.StringRes val labelRes: Int,
    @androidx.annotation.StringRes val subtitleRes: Int
) {
    OBSIDIAN_BLACK(
        "Obsidian Dark",
        "Pure black OLED dark purple UI",
        com.example.R.string.theme_obsidian_label,
        com.example.R.string.theme_obsidian_sub
    ),
    MIDNIGHT_SLATE(
        "Midnight Slate",
        "Deep midnight navy dark UI",
        com.example.R.string.theme_midnight_label,
        com.example.R.string.theme_midnight_sub
    ),
    CRISP_LIGHT(
        "Crisp Light",
        "Clean bright daytime surface",
        com.example.R.string.theme_light_label,
        com.example.R.string.theme_light_sub
    ),
    SYSTEM(
        "Follow System",
        "Match Android system appearance",
        com.example.R.string.theme_system_label,
        com.example.R.string.theme_system_sub
    );

    val isDarkPreference: Boolean
        get() = this == OBSIDIAN_BLACK || this == MIDNIGHT_SLATE

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: OBSIDIAN_BLACK
    }
}

enum class AccentPreset(val label: String, @androidx.annotation.StringRes val labelRes: Int) {
    ROYAL_PURPLE("Royal Purple", com.example.R.string.accent_royal_purple),
    ELECTRIC_BLUE("Electric Blue", com.example.R.string.accent_electric_blue),
    CYAN_PULSE("Cyan Pulse", com.example.R.string.accent_cyan_pulse),
    EMERALD_WAVE("Emerald Wave", com.example.R.string.accent_emerald_wave);

    companion object {
        fun fromName(name: String?): AccentPreset =
            entries.firstOrNull { it.name == name } ?: ROYAL_PURPLE
    }
}

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentQueueIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val sourceLabel: String = "All Songs",
    val isConnected: Boolean = false,
    val playbackError: String? = null
)

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.OBSIDIAN_BLACK,
    val accentPreset: AccentPreset = AccentPreset.ROYAL_PURPLE,
    val defaultSort: SortOption = SortOption.TITLE_ASC,
    val listenerName: String = "ICF Listener",
    val profilePhotoPath: String? = null,
    val appLanguageTag: String = "",
    val autoScanOnLaunch: Boolean = true,
    val pushNotificationsEnabled: Boolean = true,
    val lastPlayedSongId: Long = -1L,
    val lastPositionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val savedQueueIds: List<Long> = emptyList()
)

fun formatDuration(durationMs: Long): String {
    val safeMs = durationMs.coerceAtLeast(0L)
    val totalSeconds = safeMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    return when {
        mb >= 1.0 -> String.format(Locale.US, "%.2f MB", mb)
        kb >= 1.0 -> String.format(Locale.US, "%.1f KB", kb)
        else -> "$bytes B"
    }
}

fun formatAudioExtension(song: Song): String {
    val fromName = song.displayName.substringAfterLast('.', "").uppercase(Locale.US)
    if (fromName.isNotBlank() && fromName.length <= 5) return fromName
    return when {
        song.mimeType.contains("mpeg", ignoreCase = true) -> "MP3"
        song.mimeType.contains("mp4", ignoreCase = true) -> "M4A"
        song.mimeType.contains("aac", ignoreCase = true) -> "AAC"
        song.mimeType.contains("flac", ignoreCase = true) -> "FLAC"
        song.mimeType.contains("wav", ignoreCase = true) -> "WAV"
        song.mimeType.contains("ogg", ignoreCase = true) -> "OGG"
        song.mimeType.contains("opus", ignoreCase = true) -> "OPUS"
        song.mimeType.contains("wma", ignoreCase = true) -> "WMA"
        else -> "AUDIO"
    }
}
