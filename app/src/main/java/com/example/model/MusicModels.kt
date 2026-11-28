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
    val songs: List<Song>
) {
    val songCount: Int get() = songs.size
    val totalDurationMs: Long get() = songs.sumOf { it.durationMs }
    val artworkUri: Uri? get() = songs.firstOrNull()?.albumArtUri
}

data class RecentHistoryItem(
    val song: Song,
    val playedAt: Long,
    val playCount: Int
)

enum class BottomNavTab(val label: String) {
    HOME("Home"),
    EXPLORE("Explore"),
    LIBRARY("Library"),
    DOWNLOADS("Downloads"),
    PROFILE("Profile")
}

enum class LibraryCategoryTab(val label: String) {
    SONGS("All Songs"),
    PLAYLISTS("Playlists"),
    FAVORITES("Favorites"),
    ALBUMS("Albums"),
    ARTISTS("Artists"),
    FOLDERS("Folders"),
    RECENTLY_PLAYED("Recently Played")
}

enum class SortOption(val label: String) {
    TITLE_ASC("A to Z"),
    TITLE_DESC("Z to A"),
    RECENTLY_ADDED("Recently Added"),
    RECENTLY_PLAYED("Recently Played"),
    DURATION_DESC("Duration"),
    ARTIST_ASC("Artist"),
    ALBUM_ASC("Album");

    companion object {
        fun fromName(name: String?): SortOption =
            entries.firstOrNull { it.name == name } ?: TITLE_ASC
    }
}

enum class RepeatMode(val label: String) {
    OFF("Repeat Off"),
    ALL("Repeat All"),
    ONE("Repeat One");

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

enum class AppThemeMode(val label: String, val subtitle: String) {
    OBSIDIAN_BLACK("Obsidian Dark", "Pure black OLED dark purple UI"),
    MIDNIGHT_SLATE("Midnight Slate", "Deep midnight navy dark UI"),
    CRISP_LIGHT("Crisp Light", "Clean bright daytime surface"),
    SYSTEM("Follow System", "Match Android system appearance");

    val isDarkPreference: Boolean
        get() = this == OBSIDIAN_BLACK || this == MIDNIGHT_SLATE

    companion object {
        fun fromName(name: String?): AppThemeMode =
            entries.firstOrNull { it.name == name } ?: OBSIDIAN_BLACK
    }
}

enum class AccentPreset(val label: String) {
    ROYAL_PURPLE("Royal Purple"),
    ELECTRIC_BLUE("Electric Blue"),
    CYAN_PULSE("Cyan Pulse"),
    EMERALD_WAVE("Emerald Wave");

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
    val autoScanOnLaunch: Boolean = true,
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
