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
    data class PlaylistDetail(val playlistId: Long) : AppDestination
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

    private val _isFullPlayerOpen = MutableStateFlow(false)
    val isFullPlayerOpen: StateFlow<Boolean> = _isFullPlayerOpen.asStateFlow()

    private val _hasCompletedIntro = MutableStateFlow(false)
    val hasCompletedIntro: StateFlow<Boolean> = _hasCompletedIntro.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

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

    private val historyMap: StateFlow<Map<Long, Long>> = repository.playHistoryEntities
        .map { list -> list.associate { it.songId to it.playedAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    val sortedSongs: StateFlow<List<Song>> = combine(
        repository.allSongs,
        _activeSortOption,
        historyMap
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
            if (showToast) emitMessage("Audio permission is required to scan local music.")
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
                emitMessage(
                    if (songs.isEmpty()) "No local audio files found on device."
                    else "Library updated: ${songs.size} offline track(s) found."
                )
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
            emitMessage("Default sort set to ${option.label}")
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
            emitMessage("No playable tracks in this list.")
            return
        }
        playerController.playSongs(songs, startIndex, sourceLabel, shuffle)
    }

    fun shuffleAndPlay(songs: List<Song>, sourceLabel: String) {
        if (songs.isEmpty()) {
            emitMessage("No playable tracks to shuffle.")
            return
        }
        val randomStart = songs.indices.random()
        playerController.playSongs(songs, randomStart, sourceLabel, shuffle = true)
    }

    fun togglePlayPause() = playerController.togglePlayPause()

    fun seekTo(positionMs: Long) = playerController.seekTo(positionMs)

    fun skipNext() = playerController.skipNext()

    fun skipPrevious() = playerController.skipPrevious()

    fun toggleShuffle() = playerController.toggleShuffle()

    fun cycleRepeatMode() = playerController.cycleRepeatMode()

    fun playNext(song: Song) {
        playerController.playNext(song)
        emitMessage("\"${song.title}\" will play next")
    }

    fun addToQueue(song: Song) {
        playerController.addToQueue(song)
        emitMessage("Added \"${song.title}\" to queue")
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
            emitMessage(
                if (isNowFav) "Added \"${song.title}\" to Favorites"
                else "Removed \"${song.title}\" from Favorites"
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
                emitMessage("Playlist \"${name.trim()}\" created")
            } else {
                emitMessage("Please enter a valid playlist name")
            }
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        viewModelScope.launch {
            if (repository.renamePlaylist(playlistId, newName)) {
                emitMessage("Playlist renamed to \"${newName.trim()}\"")
            }
        }
    }

    fun deletePlaylist(playlistId: Long, name: String) {
        viewModelScope.launch {
            repository.deletePlaylist(playlistId)
            val stack = _backStack.value
            if (stack.lastOrNull() == AppDestination.PlaylistDetail(playlistId)) {
                _backStack.value = stack.dropLast(1)
            }
            emitMessage("Deleted playlist \"$name\"")
        }
    }

    fun addSongToPlaylist(playlistId: Long, playlistName: String, song: Song) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, song.id)
            emitMessage("Added \"${song.title}\" to $playlistName")
        }
    }

    fun addSongsToPlaylist(playlistId: Long, songIds: List<Long>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            repository.addSongsToPlaylist(playlistId, songIds)
            emitMessage("Added ${songIds.size} track(s) to playlist")
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, song: Song) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, song.id)
            emitMessage("Removed \"${song.title}\" from playlist")
        }
    }

    fun moveSongInPlaylist(playlistId: Long, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            repository.moveSongInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    // Settings, Local Profile & History
    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun toggleDarkMode(enabled: Boolean) {
        setThemeMode(if (enabled) AppThemeMode.OBSIDIAN_BLACK else AppThemeMode.CRISP_LIGHT)
    }

    fun setAccentPreset(preset: AccentPreset) {
        viewModelScope.launch { repository.setAccentPreset(preset) }
    }

    fun updateListenerName(name: String) {
        viewModelScope.launch {
            repository.setListenerName(name)
            emitMessage("Profile name updated")
        }
    }

    fun setAutoScanOnLaunch(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoScanOnLaunch(enabled)
            emitMessage(
                if (enabled) "Auto-refresh on library changes enabled"
                else "Auto-refresh paused — use Rescan anytime"
            )
        }
    }

    fun clearPlayHistory() {
        viewModelScope.launch {
            repository.clearPlayHistory()
            emitMessage("Playback history cleared")
        }
    }

    private fun emitMessage(message: String) {
        _snackbarMessages.tryEmit(message)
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
