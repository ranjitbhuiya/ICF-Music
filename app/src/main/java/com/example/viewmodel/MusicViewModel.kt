package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MusicRepository
import com.example.data.SearchResults
import com.example.model.AccentPreset
import com.example.model.AlbumGroup
import com.example.model.AppPreferences
import com.example.model.AppThemeMode
import com.example.model.ArtistGroup
import com.example.model.BottomNavTab
import com.example.model.FolderGroup
import com.example.model.GenreGroup
import com.example.model.LibraryCategoryTab
import com.example.model.LocalMix
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithSongs
import com.example.model.RecentHistoryItem
import com.example.model.Song
import com.example.model.SortOption
import com.example.playback.MusicPlayerController
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppDestination {
    data object RootTabs : AppDestination
    data object Search : AppDestination
    data object RecentHistory : AppDestination
    data object Downloads : AppDestination
    data object AppLanguage : AppDestination
    data object NotificationCenter : AppDestination
    data class NotificationDetail(val notificationId: String) : AppDestination
    data object OwnerAdminPanel : AppDestination
    data class PlayContentDetail(val contentId: String) : AppDestination
    data object OwnerContentDashboard : AppDestination
    data class PlaylistDetail(val playlistId: Long) : AppDestination
    data object MySongs : AppDestination
    data object MyFavorites : AppDestination
    data object MyPlaylists : AppDestination
    data class FolderDetail(val folderPath: String) : AppDestination
    data class ArtistDetail(val artistName: String) : AppDestination
    data class AlbumDetail(val albumId: Long, val albumName: String) : AppDestination
    data class GenreDetail(val genreName: String) : AppDestination
}

@OptIn(FlowPreview::class)
class MusicViewModel(
    private val repository: MusicRepository,
    private val playerController: MusicPlayerController
) : ViewModel() {

    private val _hasAudioPermission = MutableStateFlow(false)
    val hasAudioPermission: StateFlow<Boolean> = _hasAudioPermission.asStateFlow()

    private val _selectedBottomTab = MutableStateFlow(BottomNavTab.HOME)
    val selectedBottomTab: StateFlow<BottomNavTab> = _selectedBottomTab.asStateFlow()

    private val _selectedLibraryTab = MutableStateFlow(LibraryCategoryTab.SONGS)
    val selectedLibraryTab: StateFlow<LibraryCategoryTab> = _selectedLibraryTab.asStateFlow()

    private val _showDownloadsFolderOnly = MutableStateFlow(true)
    val showDownloadsFolderOnly: StateFlow<Boolean> = _showDownloadsFolderOnly.asStateFlow()

    private val _activeSortOption = MutableStateFlow(SortOption.TITLE_ASC)
    val activeSortOption: StateFlow<SortOption> = _activeSortOption.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _backStack = MutableStateFlow<List<AppDestination>>(listOf(AppDestination.RootTabs))
    val currentDestination: StateFlow<AppDestination> = _backStack
        .map { it.lastOrNull() ?: AppDestination.RootTabs }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppDestination.RootTabs)

    val backStackDepth: StateFlow<Int> = _backStack
        .map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    private val _isFullPlayerOpen = MutableStateFlow(false)
    val isFullPlayerOpen: StateFlow<Boolean> = _isFullPlayerOpen.asStateFlow()

    private val _hasCompletedIntro = MutableStateFlow(false)
    val hasCompletedIntro: StateFlow<Boolean> = _hasCompletedIntro.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<com.example.localization.UiText>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<com.example.localization.UiText> = _snackbarMessages.asSharedFlow()

    val isScanning: StateFlow<Boolean> = repository.isScanning

    val preferences: StateFlow<AppPreferences> = repository.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AppPreferences()
    )

    val playbackState: StateFlow<PlaybackUiState> = playerController.uiState

    val favoriteIds: StateFlow<Set<Long>> = repository.favoriteIds.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptySet()
    )

    val historyTimestamps: StateFlow<Map<Long, Long>> = repository.playHistoryEntities
        .map { list -> list.associate { it.songId to it.playedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val sortedSongs: StateFlow<List<Song>> = combine(
        repository.allSongs,
        _activeSortOption,
        historyTimestamps
    ) { songs, sortOption, history ->
        MusicRepository.sortSongs(songs, sortOption, history)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyAddedSongs: StateFlow<List<Song>> = repository.allSongs
        .map { songs -> songs.sortedByDescending { it.dateAddedSec } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<Song>> = combine(
        repository.allSongs,
        repository.favoriteIdsOrdered
    ) { songs, orderedFavIds ->
        val byId = songs.associateBy { it.id }
        orderedFavIds.mapNotNull { byId[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val playlists: StateFlow<List<PlaylistWithSongs>> = repository.playlistsWithSongs.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val albums: StateFlow<List<AlbumGroup>> = repository.allSongs
        .map { songs -> MusicRepository.groupByAlbums(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val artists: StateFlow<List<ArtistGroup>> = repository.allSongs
        .map { songs -> MusicRepository.groupByArtists(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val folders: StateFlow<List<FolderGroup>> = repository.allSongs
        .map { songs -> MusicRepository.groupByFolders(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val genres: StateFlow<List<GenreGroup>> = repository.allSongs
        .map { songs -> MusicRepository.groupByGenres(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedSongs: StateFlow<List<Song>> = repository.allSongs
        .map { songs -> MusicRepository.filterDownloadedSongs(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val downloadedFolders: StateFlow<List<FolderGroup>> = downloadedSongs
        .map { songs -> MusicRepository.groupByFolders(songs) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentHistory: StateFlow<List<RecentHistoryItem>> = repository.recentHistory.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val recommendedMixes: StateFlow<List<LocalMix>> = combine(
        repository.allSongs,
        favoriteSongs,
        recentHistory,
        folders
    ) { all, favs, history, folderList ->
        MusicRepository.buildLocalMixes(all, favs, history, folderList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val searchResults: StateFlow<SearchResults> = combine(
        _searchQuery,
        sortedSongs,
        artists,
        albums,
        folders
    ) { query, songs, artistList, albumList, folderList ->
        MusicRepository.searchLibrary(query, songs, artistList, albumList, folderList)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchResults())

    private var didInitializeSession = false
    private var mediaStoreObserverStarted = false

    init {
        playerController.connect()
        viewModelScope.launch {
            val prefs = repository.preferences.first()
            _activeSortOption.value = prefs.defaultSort
        }
        viewModelScope.launch {
            playerController.uiState.collect { state ->
                val err = state.playbackError
                if (err != null) {
                    emitMessage(err)
                    playerController.clearError()
                }
            }
        }
    }

    fun onPermissionStatusUpdated(granted: Boolean) {
        val previouslyGranted = _hasAudioPermission.value
        _hasAudioPermission.value = granted
        if (granted) {
            startMediaStoreObserverIfNeeded()
            if (!previouslyGranted || repository.allSongs.value.isEmpty()) {
                rescanLibrary(showToast = false)
            }
        } else {
            repository.clearLoadedLibrary()
        }
    }

    private fun startMediaStoreObserverIfNeeded() {
        if (mediaStoreObserverStarted) return
        mediaStoreObserverStarted = true
        viewModelScope.launch {
            repository.observeMediaStoreChanges()
                .debounce(900L)
                .collect {
                    if (_hasAudioPermission.value && preferences.value.autoScanOnLaunch) {
                        repository.rescanLibrary()
                    }
                }
        }
    }

    fun rescanLibrary(showToast: Boolean = true) {
        if (!_hasAudioPermission.value) {
            if (showToast) emitRes(com.example.R.string.msg_audio_perm_required)
            return
        }
        viewModelScope.launch {
            val songs = repository.rescanLibrary()
            if (!didInitializeSession && songs.isNotEmpty()) {
                didInitializeSession = true
                val prefs = repository.preferences.first()
                playerController.restoreSessionIfIdle(
                    availableSongs = songs,
                    lastSongId = prefs.lastPlayedSongId,
                    lastPositionMs = prefs.lastPositionMs,
                    shuffleEnabled = prefs.shuffleEnabled,
                    repeatMode = prefs.repeatMode,
                    savedQueueIds = prefs.savedQueueIds
                )
            }
            if (showToast) {
                if (songs.isEmpty()) {
                    emitRes(com.example.R.string.msg_no_local_audio_found)
                } else {
                    emitRes(com.example.R.string.msg_library_updated, songs.size)
                }
            }
        }
    }

    fun selectBottomTab(tab: BottomNavTab) {
        _selectedBottomTab.value = tab
        if (_backStack.value.size > 1) {
            if (_backStack.value.lastOrNull() is AppDestination.Search) {
                _searchQuery.value = ""
            }
            _backStack.value = listOf(AppDestination.RootTabs)
        }
    }

    fun selectLibraryTab(tab: LibraryCategoryTab) {
        _selectedLibraryTab.value = tab
    }

    fun setShowDownloadsFolderOnly(downloadsOnly: Boolean) {
        _showDownloadsFolderOnly.value = downloadsOnly
    }

    fun setSortOption(option: SortOption, persistAsDefault: Boolean = false) {
        _activeSortOption.value = option
        if (persistAsDefault) {
            viewModelScope.launch { repository.setDefaultSort(option) }
            emitRes(com.example.R.string.msg_default_sort_set, option.label)
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun navigateTo(destination: AppDestination) {
        val current = _backStack.value.lastOrNull()
        if (current == destination) return
        _backStack.value = _backStack.value + destination
    }

    fun navigateBack(): Boolean {
        if (_isFullPlayerOpen.value) {
            _isFullPlayerOpen.value = false
            return true
        }
        val stack = _backStack.value
        if (stack.size > 1) {
            val popped = stack.last()
            if (popped is AppDestination.Search) {
                _searchQuery.value = ""
            }
            _backStack.value = stack.dropLast(1)
            return true
        }
        if (_selectedBottomTab.value != BottomNavTab.HOME) {
            _selectedBottomTab.value = BottomNavTab.HOME
            return true
        }
        return false
    }

    fun openFullPlayer() {
        _hasCompletedIntro.value = true
        if (playbackState.value.currentSong != null) {
            _isFullPlayerOpen.value = true
        }
    }

    fun closeFullPlayer() {
        _isFullPlayerOpen.value = false
    }

    fun markIntroCompleted() {
        _hasCompletedIntro.value = true
    }

    // Playback Controls
    fun playSongList(songs: List<Song>, startIndex: Int, sourceLabel: String, shuffle: Boolean? = null) {
        if (songs.isEmpty()) {
            emitRes(com.example.R.string.msg_no_playable_tracks)
            return
        }
        playerController.playSongs(songs, startIndex, sourceLabel, shuffle)
    }

    fun shuffleAndPlay(songs: List<Song>, sourceLabel: String) {
        if (songs.isEmpty()) {
            emitRes(com.example.R.string.msg_no_playable_shuffle)
            return
        }
        val randomStart = songs.indices.random()
        playerController.playSongs(songs, randomStart, sourceLabel, shuffle = true)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun pausePlaybackIfPlaying() {
        if (playbackState.value.isPlaying) {
            playerController.togglePlayPause()
        }
    }

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun skipNext() = playerController.skipNext()

    fun skipPrevious() = playerController.skipPrevious()

    fun toggleShuffle() = playerController.toggleShuffle()

    fun cycleRepeatMode() = playerController.cycleRepeatMode()

    fun playNext(song: Song) {
        playerController.playNext(song)
        emitRes(com.example.R.string.msg_play_next_added, song.title)
    }

    fun addToQueue(song: Song) {
        playerController.addToQueue(song)
        emitRes(com.example.R.string.msg_added_to_queue, song.title)
    }

    fun jumpToQueueIndex(index: Int) = playerController.jumpToQueueIndex(index)

    fun removeFromQueue(index: Int) = playerController.removeFromQueue(index)

    fun moveQueueItem(fromIndex: Int, toIndex: Int) = playerController.moveQueueItem(fromIndex, toIndex)

    fun getVolumeFraction(): Float = playerController.getMusicVolumeFraction()

    fun setVolumeFraction(fraction: Float) = playerController.setMusicVolumeFraction(fraction)

    // Favorites
    fun toggleFavorite(song: Song) {
        viewModelScope.launch {
            val isNowFav = repository.toggleFavorite(song.id)
            emitRes(
                if (isNowFav) com.example.R.string.msg_added_to_favorites
                else com.example.R.string.msg_removed_from_favorites,
                song.title
            )
        }
    }

    // Playlists
    fun createPlaylist(name: String, initialSongId: Long? = null) {
        viewModelScope.launch {
            val newId = repository.createPlaylist(name)
            if (newId != null) {
                if (initialSongId != null) {
                    repository.addSongToPlaylist(newId, initialSongId)
                }
                emitRes(com.example.R.string.msg_playlist_created, name.trim())
            } else {
                emitRes(com.example.R.string.msg_playlist_invalid_name)
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            if (repository.renamePlaylist(playlistId, newName)) {
                emitRes(com.example.R.string.msg_playlist_renamed, newName.trim())
            }
        }
    }

    fun deletePlaylist(
        playlistId: Long,
        name: String,
        onCleanupArtwork: (String?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val previousArtwork = repository.deletePlaylist(playlistId)
            onCleanupArtwork(previousArtwork)
            val stack = _backStack.value
            if (stack.lastOrNull() == AppDestination.PlaylistDetail(playlistId)) {
                _backStack.value = stack.dropLast(1)
            }
            emitRes(com.example.R.string.msg_playlist_deleted, name)
        }
    }

    fun updatePlaylistArtwork(
        playlistId: Long,
        newArtworkPath: String?,
        onCleanupOldArtwork: (String?) -> Unit = {}
    ) {
        viewModelScope.launch {
            val oldPath = repository.updatePlaylistArtwork(playlistId, newArtworkPath)
            if (!oldPath.isNullOrBlank() && oldPath != newArtworkPath) {
                onCleanupOldArtwork(oldPath)
            }
            emitRes(
                if (newArtworkPath.isNullOrBlank()) com.example.R.string.msg_playlist_artwork_removed
                else com.example.R.string.msg_playlist_artwork_updated
            )
        }
    }

    fun addSongToPlaylist(playlistId: Long, playlistName: String, song: Song) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, song.id)
            emitRes(com.example.R.string.msg_song_added_to_playlist, song.title, playlistName)
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            repository.addSongsToPlaylist(playlistId, songIds)
            emitRes(com.example.R.string.msg_songs_added_to_playlist, songIds.size)
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, song.id)
            emitRes(com.example.R.string.msg_song_removed_from_playlist, song.title)
        }
    }

    fun moveSongInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.moveSongInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    // Settings, Local Profile, App Language & History
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun toggleDarkMode(enabled: Boolean) {
        setThemeMode(if (enabled) AppThemeMode.OBSIDIAN_BLACK else AppThemeMode.CRISP_LIGHT)
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { repository.setAccentPreset(preset) }
    }

    fun setAppLanguage(languageTag: String) {
        val normalized = com.example.localization.LanguageManager.normalizeLanguageTag(languageTag)
        viewModelScope.launch {
            repository.setAppLanguageTag(normalized)
            val matched = com.example.localization.LanguageManager.findLanguage(normalized)
            if (matched != null) {
                emitRes(com.example.R.string.language_updated_toast, matched.nativeName)
            } else {
                emitRes(com.example.R.string.language_updated_system_toast)
            }
        }
    }

    fun updateListenerName(name: String) {
        viewModelScope.launch {
            repository.setListenerName(name)
            emitRes(com.example.R.string.msg_profile_name_updated)
        }
    }

    fun updateProfilePhoto(photoPath: String) {
        viewModelScope.launch {
            repository.setProfilePhotoPath(photoPath)
            emitRes(com.example.R.string.msg_profile_photo_saved)
        }
    }

    fun removeProfilePhoto(onDeleteFile: (String?) -> Unit) {
        viewModelScope.launch {
            val existing = preferences.value.profilePhotoPath
            onDeleteFile(existing)
            repository.setProfilePhotoPath(null)
            emitRes(com.example.R.string.msg_profile_photo_removed)
        }
    }

    fun setAutoScanOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoScanOnLaunch(enabled)
            emitRes(
                if (enabled) com.example.R.string.msg_auto_refresh_enabled
                else com.example.R.string.msg_auto_refresh_paused
            )
        }
    }

    fun clearPlayHistory() {
        viewModelScope.launch {
            repository.clearPlayHistory()
            emitRes(com.example.R.string.msg_history_cleared)
        }
    }

    fun showMessage(message: String) {
        emitMessage(message)
    }

    private fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(com.example.localization.UiText.DynamicString(message))
    }

    private fun emitRes(@androidx.annotation.StringRes resId: Int, vararg args: Any) {
        _snackbarMessages.tryEmit(com.example.localization.UiText.StringResource(resId, args.toList()))
    }

    class Factory(
        private val repository: MusicRepository,
        private val playerController: MusicPlayerController
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MusicViewModel(repository, playerController) as T
        }
    }
}
