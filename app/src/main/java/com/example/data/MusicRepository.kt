package com.example.data

import com.example.data.local.AppPreferencesStore
import com.example.data.local.FavoriteDao
import com.example.data.local.FavoriteSongEntity
import com.example.data.local.PlayHistoryDao
import com.example.data.local.PlayHistoryEntity
import com.example.data.local.PlaylistDao
import com.example.data.local.PlaylistEntity
import com.example.data.scanner.LocalMusicScanner
import com.example.model.AccentPreset
import com.example.model.AlbumGroup
import com.example.model.AppPreferences
import com.example.model.AppThemeMode
import com.example.model.ArtistGroup
import com.example.model.FolderGroup
import com.example.model.GenreGroup
import com.example.model.LocalMix
import com.example.model.PlaylistWithSongs
import com.example.model.RecentHistoryItem
import com.example.model.RepeatMode
import com.example.model.Song
import com.example.model.SortOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.util.Locale

data class SearchResults(
    val songs: List<Song> = emptyList(),
    val artists: List<ArtistGroup> = emptyList(),
    val albums: List<AlbumGroup> = emptyList(),
    val folders: List<FolderGroup> = emptyList()
) {
    val isEmpty: Boolean
        get() = songs.isEmpty() && artists.isEmpty() && albums.isEmpty() && folders.isEmpty()
}

class MusicRepository(
    private val scanner: LocalMusicScanner,
    private val favoriteDao: FavoriteDao,
    private val playlistDao: PlaylistDao,
    private val playHistoryDao: PlayHistoryDao,
    private val preferencesStore: AppPreferencesStore
) {
    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())
    val allSongs: StateFlow<List<Song>> = _allSongs.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    val favoriteIds: Flow<Set<Long>> = favoriteDao.observeFavoriteIds().map { it.toSet() }
    val favoriteIdsOrdered: Flow<List<Long>> = favoriteDao.observeFavoriteIds()
    val playHistoryEntities: Flow<List<PlayHistoryEntity>> = playHistoryDao.observeHistory()
    val preferences: Flow<AppPreferences> = preferencesStore.preferencesFlow

    val playlistsWithSongs: Flow<List<PlaylistWithSongs>> = combine(
        playlistDao.observePlaylists(),
        playlistDao.observeAllPlaylistSongs(),
        _allSongs
    ) { playlists, crossRefs, songs ->
        val songsById = songs.associateBy { it.id }
        val refsByPlaylist = crossRefs.groupBy { it.playlistId }
        playlists.map { playlist ->
            val orderedSongs = refsByPlaylist[playlist.id]
                .orEmpty()
                .sortedBy { it.position }
                .mapNotNull { songsById[it.songId] }
            PlaylistWithSongs(
                id = playlist.id,
                name = playlist.name,
                createdAt = playlist.createdAt,
                updatedAt = playlist.updatedAt,
                songs = orderedSongs,
                customArtworkPath = playlist.customArtworkPath
            )
        }
    }

    val recentHistory: Flow<List<RecentHistoryItem>> = combine(
        playHistoryEntities,
        _allSongs
    ) { history, songs ->
        val songsById = songs.associateBy { it.id }
        history.mapNotNull { item ->
            songsById[item.songId]?.let { song ->
                RecentHistoryItem(
                    song = song,
                    playedAt = item.playedAt,
                    playCount = item.playCount
                )
            }
        }
    }

    fun observeMediaStoreChanges(): Flow<Unit> = scanner.observeMediaStoreChanges()

    suspend fun rescanLibrary(): List<Song> {
        _isScanning.value = true
        return try {
            val scanned = scanner.scanDeviceAudio()
            _allSongs.value = scanned
            scanned
        } finally {
            _isScanning.value = false
        }
    }

    fun clearLoadedLibrary() {
        _allSongs.value = emptyList()
    }

    suspend fun toggleFavorite(songId: Long): Boolean {
        return if (favoriteDao.isFavorite(songId)) {
            favoriteDao.removeFavorite(songId)
            false
        } else {
            favoriteDao.addFavorite(FavoriteSongEntity(songId = songId))
            true
        }
    }

    suspend fun createPlaylist(name: String, customArtworkPath: String? = null): Long? {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return null
        return playlistDao.insertPlaylist(
            PlaylistEntity(name = trimmed, customArtworkPath = customArtworkPath)
        )
    }

    suspend fun renamePlaylist(playlistId: Long, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return false
        playlistDao.renamePlaylist(playlistId, trimmed)
        return true
    }

    suspend fun updatePlaylistArtwork(playlistId: Long, artworkPath: String?): String? {
        val previousPath = playlistDao.getPlaylistById(playlistId)?.customArtworkPath
        playlistDao.updatePlaylistArtwork(playlistId, artworkPath)
        return previousPath
    }

    suspend fun deletePlaylist(playlistId: Long): String? {
        val previousPath = playlistDao.getPlaylistById(playlistId)?.customArtworkPath
        playlistDao.deletePlaylist(playlistId)
        return previousPath
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) {
        playlistDao.addSongsToPlaylist(playlistId, listOf(songId))
    }

    suspend fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        playlistDao.addSongsToPlaylist(playlistId, songIds)
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
        val remaining = playlistDao.getPlaylistSongs(playlistId).map { it.songId }
        playlistDao.reorderSongs(playlistId, remaining)
    }

    suspend fun moveSongInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        val current = playlistDao.getPlaylistSongs(playlistId).map { it.songId }.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val moved = current.removeAt(fromIndex)
        current.add(toIndex, moved)
        playlistDao.reorderSongs(playlistId, current)
    }

    suspend fun recordSongPlayed(songId: Long) {
        playHistoryDao.recordPlay(songId)
    }

    suspend fun clearPlayHistory() {
        playHistoryDao.clearAll()
    }

    suspend fun setThemeMode(mode: AppThemeMode) = preferencesStore.setThemeMode(mode)

    suspend fun setAccentPreset(preset: AccentPreset) = preferencesStore.setAccentPreset(preset)

    suspend fun setDefaultSort(sortOption: SortOption) = preferencesStore.setDefaultSort(sortOption)

    suspend fun setListenerName(name: String) = preferencesStore.setListenerName(name)

    suspend fun setProfilePhotoPath(path: String?) = preferencesStore.setProfilePhotoPath(path)

    suspend fun setAppLanguageTag(languageTag: String) = preferencesStore.setAppLanguageTag(languageTag)

    suspend fun setAutoScanOnLaunch(enabled: Boolean) = preferencesStore.setAutoScanOnLaunch(enabled)

    suspend fun savePlaybackState(
        songId: Long,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        queueSongIds: List<Long>
    ) = preferencesStore.savePlaybackState(
        songId = songId,
        positionMs = positionMs,
        shuffleEnabled = shuffleEnabled,
        repeatMode = repeatMode,
        queueSongIds = queueSongIds
    )

    companion object {
        fun sortSongs(
            songs: List<Song>,
            sortOption: SortOption,
            historyTimestamps: Map<Long, Long>
        ): List<Song> {
            return when (sortOption) {
                SortOption.TITLE_ASC -> songs.sortedBy { it.title.lowercase(Locale.US) }
                SortOption.TITLE_DESC -> songs.sortedByDescending { it.title.lowercase(Locale.US) }
                SortOption.RECENTLY_ADDED -> songs.sortedByDescending { it.dateAddedSec }
                SortOption.RECENTLY_PLAYED -> songs.sortedWith(
                    compareByDescending<Song> { historyTimestamps[it.id] ?: -1L }
                        .thenBy { it.title.lowercase(Locale.US) }
                )
                SortOption.DURATION_DESC -> songs.sortedByDescending { it.durationMs }
                SortOption.ARTIST_ASC -> songs.sortedWith(
                    compareBy<Song> { it.artist.lowercase(Locale.US) }
                        .thenBy { it.title.lowercase(Locale.US) }
                )
                SortOption.ALBUM_ASC -> songs.sortedWith(
                    compareBy<Song> { it.album.lowercase(Locale.US) }
                        .thenBy { it.title.lowercase(Locale.US) }
                )
            }
        }

        fun filterAndSortSongs(
            songs: List<Song>,
            query: String,
            sortOption: SortOption,
            historyTimestamps: Map<Long, Long> = emptyMap(),
            favoriteIds: Set<Long> = emptySet(),
            favoritesOnly: Boolean = false,
            downloadsOnly: Boolean = false,
            longTracksOnly: Boolean = false,
            folderPathFilter: String? = null
        ): List<Song> {
            val trimmedQuery = query.trim().lowercase(Locale.US)
            val filtered = songs.filter { song ->
                val matchesFav = !favoritesOnly || song.id in favoriteIds
                val matchesDownloads = !downloadsOnly || song.isInDownloadsFolder
                val matchesLong = !longTracksOnly || song.durationMs >= 180_000L
                val matchesFolder = folderPathFilter.isNullOrBlank() || song.folderPath == folderPathFilter
                val matchesQuery = trimmedQuery.isBlank() ||
                    song.title.lowercase(Locale.US).contains(trimmedQuery) ||
                    song.artist.lowercase(Locale.US).contains(trimmedQuery) ||
                    song.album.lowercase(Locale.US).contains(trimmedQuery) ||
                    song.folderName.lowercase(Locale.US).contains(trimmedQuery) ||
                    song.genre.lowercase(Locale.US).contains(trimmedQuery)
                matchesFav && matchesDownloads && matchesLong && matchesFolder && matchesQuery
            }
            return sortSongs(filtered, sortOption, historyTimestamps)
        }

        fun groupByAlbums(songs: List<Song>): List<AlbumGroup> {
            return songs
                .groupBy { it.albumId to it.album }
                .map { (key, albumSongs) ->
                    val first = albumSongs.first()
                    AlbumGroup(
                        albumId = key.first,
                        name = key.second,
                        artist = first.artist,
                        artworkUri = first.albumArtUri,
                        songs = albumSongs.sortedBy { it.title.lowercase(Locale.US) }
                    )
                }
                .sortedBy { it.name.lowercase(Locale.US) }
        }

        fun groupByArtists(songs: List<Song>): List<ArtistGroup> {
            return songs
                .groupBy { it.artist }
                .map { (artistName, artistSongs) ->
                    ArtistGroup(
                        name = artistName,
                        artworkUri = artistSongs.firstOrNull()?.albumArtUri,
                        songs = artistSongs.sortedBy { it.title.lowercase(Locale.US) },
                        albumCount = artistSongs.map { it.album }.distinct().size
                    )
                }
                .sortedBy { it.name.lowercase(Locale.US) }
        }

        fun groupByFolders(songs: List<Song>): List<FolderGroup> {
            return songs
                .groupBy { it.folderPath }
                .map { (path, folderSongs) ->
                    val first = folderSongs.first()
                    FolderGroup(
                        folderName = first.folderName,
                        folderPath = path,
                        artworkUri = first.albumArtUri,
                        songs = folderSongs.sortedBy { it.title.lowercase(Locale.US) }
                    )
                }
                .sortedBy { it.folderName.lowercase(Locale.US) }
        }

        fun groupByGenres(songs: List<Song>): List<GenreGroup> {
            return songs
                .filter { it.genre.isNotBlank() }
                .groupBy { it.genre.trim() }
                .map { (genreName, genreSongs) ->
                    GenreGroup(
                        name = genreName,
                        artworkUri = genreSongs.firstOrNull()?.albumArtUri,
                        songs = genreSongs.sortedBy { it.title.lowercase(Locale.US) }
                    )
                }
                .sortedByDescending { it.songCount }
        }

        fun filterDownloadedSongs(songs: List<Song>): List<Song> {
            return songs
                .filter { it.isInDownloadsFolder }
                .sortedByDescending { it.dateAddedSec }
        }

        fun buildLocalMixes(
            allSongs: List<Song>,
            favoriteSongs: List<Song>,
            recentHistory: List<RecentHistoryItem>,
            folders: List<FolderGroup>
        ): List<LocalMix> {
            if (allSongs.isEmpty()) return emptyList()
            val mixes = mutableListOf<LocalMix>()

            val mostPlayed = recentHistory
                .sortedByDescending { it.playCount }
                .map { it.song }
                .take(20)
            if (mostPlayed.isNotEmpty()) {
                mixes.add(
                    LocalMix(
                        id = "mix_most_played",
                        title = "Most Played Mix",
                        subtitle = "${mostPlayed.size} tracks on repeat",
                        artworkUri = mostPlayed.first().albumArtUri,
                        songs = mostPlayed
                    )
                )
            }

            val freshFinds = allSongs.sortedByDescending { it.dateAddedSec }.take(20)
            if (freshFinds.isNotEmpty()) {
                mixes.add(
                    LocalMix(
                        id = "mix_fresh_local",
                        title = "Fresh on Device",
                        subtitle = "${freshFinds.size} newly added offline tracks",
                        artworkUri = freshFinds.first().albumArtUri,
                        songs = freshFinds
                    )
                )
            }

            if (favoriteSongs.isNotEmpty()) {
                mixes.add(
                    LocalMix(
                        id = "mix_favorites",
                        title = "Favorites Mix",
                        subtitle = "${favoriteSongs.size} loved songs",
                        artworkUri = favoriteSongs.first().albumArtUri,
                        songs = favoriteSongs
                    )
                )
            }

            val longSessions = allSongs.sortedByDescending { it.durationMs }.take(15)
            if (longSessions.isNotEmpty()) {
                mixes.add(
                    LocalMix(
                        id = "mix_deep_listen",
                        title = "Extended Sessions",
                        subtitle = "${longSessions.size} longest local tracks",
                        artworkUri = longSessions.first().albumArtUri,
                        songs = longSessions
                    )
                )
            }

            val topFolder = folders.maxByOrNull { it.songCount }
            if (topFolder != null && topFolder.songCount >= 2) {
                mixes.add(
                    LocalMix(
                        id = "mix_top_folder",
                        title = "${topFolder.folderName} Mix",
                        subtitle = "${topFolder.songCount} tracks from your top folder",
                        artworkUri = topFolder.artworkUri,
                        songs = topFolder.songs
                    )
                )
            }

            return mixes
        }

        fun searchLibrary(
            query: String,
            songs: List<Song>,
            artists: List<ArtistGroup>,
            albums: List<AlbumGroup>,
            folders: List<FolderGroup>
        ): SearchResults {
            val trimmed = query.trim().lowercase(Locale.US)
            if (trimmed.isBlank()) return SearchResults()

            val matchedSongs = songs.filter { song ->
                song.title.lowercase(Locale.US).contains(trimmed) ||
                    song.artist.lowercase(Locale.US).contains(trimmed) ||
                    song.album.lowercase(Locale.US).contains(trimmed) ||
                    song.folderName.lowercase(Locale.US).contains(trimmed) ||
                    song.folderPath.lowercase(Locale.US).contains(trimmed) ||
                    song.genre.lowercase(Locale.US).contains(trimmed)
            }
            val matchedArtists = artists.filter { it.name.lowercase(Locale.US).contains(trimmed) }
            val matchedAlbums = albums.filter {
                it.name.lowercase(Locale.US).contains(trimmed) ||
                    it.artist.lowercase(Locale.US).contains(trimmed)
            }
            val matchedFolders = folders.filter {
                it.folderName.lowercase(Locale.US).contains(trimmed) ||
                    it.folderPath.lowercase(Locale.US).contains(trimmed)
            }
            return SearchResults(
                songs = matchedSongs,
                artists = matchedArtists,
                albums = matchedAlbums,
                folders = matchedFolders
            )
        }
    }
}
