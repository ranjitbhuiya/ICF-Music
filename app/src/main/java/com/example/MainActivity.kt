package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import com.example.data.local.PlaylistArtworkStorageManager
import com.example.data.local.ProfilePhotoStorageManager
import com.example.localization.LanguageManager
import com.example.model.BottomNavTab
import com.example.model.LibraryCategoryTab
import com.example.model.PlaylistWithSongs
import com.example.model.Song
import com.example.playback.IcfMusicPlaybackService
import com.example.ui.components.AddSongsPickerDialog
import com.example.ui.components.AddToPlaylistBottomSheet
import com.example.ui.components.IcfBottomNavigationBar
import com.example.ui.components.PersistentMiniPlayer
import com.example.ui.components.PlaylistNameDialog
import com.example.ui.components.ProfilePhotoCropperScreen
import com.example.ui.components.ProfilePhotoViewerOverlay
import com.example.ui.components.QueueBottomSheet
import com.example.ui.components.SongOptionsBottomSheet
import com.example.ui.components.SortOptionsBottomSheet
import com.example.ui.components.TrackDetailsDialog
import com.example.ui.screens.AlbumDetailScreen
import com.example.ui.screens.ArtistDetailScreen
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExploreOfflineScreen
import com.example.ui.screens.FolderDetailScreen
import com.example.ui.screens.FullPlayerScreen
import com.example.ui.screens.GenreDetailScreen
import com.example.ui.screens.HomeHubScreen
import com.example.ui.screens.HomeLibraryScreen
import com.example.ui.screens.IntroSplashScreen
import com.example.notifications.NotificationConstants
import com.example.ui.screens.LanguageSelectionScreen
import com.example.ui.screens.MyFavoritesScreen
import com.example.ui.screens.MyPlaylistsScreen
import com.example.ui.screens.MySongsScreen
import com.example.ui.screens.NotificationCenterScreen
import com.example.ui.screens.NotificationDetailScreen
import com.example.ui.screens.OwnerAdminNotificationScreen
import com.example.ui.screens.OwnerContentDashboardScreen
import com.example.ui.screens.PlayContentDetailScreen
import com.example.ui.screens.PlayHubScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.screens.RecentHistoryScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.quickshare.QuickShareHost
import com.example.ui.theme.IcfMusicTheme
import com.example.viewmodel.AppDestination
import com.example.viewmodel.MusicViewModel
import com.example.viewmodel.NotificationViewModel
import com.example.viewmodel.PlayViewModel
import com.example.viewmodel.QuickShareViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MusicViewModel by viewModels {
        val app = application as IcfMusicApplication
        MusicViewModel.Factory(app.repository, app.playerController)
    }

    private val quickShareViewModel: QuickShareViewModel by viewModels {
        val app = application as IcfMusicApplication
        QuickShareViewModel.Factory(
            appContext = app,
            transferHistoryDao = app.database.transferHistoryDao(),
            onAudioFilesReceived = { viewModel.rescanLibrary(showToast = true) }
        )
    }

    private val notificationViewModel: NotificationViewModel by viewModels {
        val app = application as IcfMusicApplication
        NotificationViewModel.Factory(
            appContext = app,
            notificationDao = app.database.notificationDao(),
            preferencesStore = app.preferencesStore,
            authManager = app.ownerAuthManager,
            cloudRepository = app.notificationCloudRepository
        )
    }

    private val playViewModel: PlayViewModel by viewModels {
        val app = application as IcfMusicApplication
        PlayViewModel.Factory(
            appContext = app,
            authManager = app.ownerAuthManager,
            playRepository = app.playContentRepository,
            notificationCloudRepository = app.notificationCloudRepository
        )
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LanguageManager.wrapContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntentExtras(intent)

        setContent {
            val preferences by viewModel.preferences.collectAsStateWithLifecycle()
            val baseContext = LocalContext.current
            val systemConfig = LocalConfiguration.current
            val localizedContext = remember(preferences.appLanguageTag, systemConfig) {
                LanguageManager.createLocalizedContext(baseContext, preferences.appLanguageTag)
            }
            val localizedConfig = remember(localizedContext) {
                localizedContext.resources.configuration
            }
            val layoutDirection = remember(preferences.appLanguageTag) {
                if (LanguageManager.isRtlLanguage(preferences.appLanguageTag)) {
                    LayoutDirection.Rtl
                } else {
                    LayoutDirection.Ltr
                }
            }

            CompositionLocalProvider(
                LocalContext provides localizedContext,
                LocalConfiguration provides localizedConfig,
                LocalLayoutDirection provides layoutDirection,
                LocalActivityResultRegistryOwner provides this@MainActivity,
                LocalOnBackPressedDispatcherOwner provides this@MainActivity,
                LocalLifecycleOwner provides this@MainActivity,
                LocalViewModelStoreOwner provides this@MainActivity
            ) {
                IcfMusicTheme(
                    themeMode = preferences.themeMode,
                    accentPreset = preferences.accentPreset
                ) {
                    IcfMusicAppRoot(
                        activityContext = this@MainActivity,
                        viewModel = viewModel,
                        quickShareViewModel = quickShareViewModel,
                        notificationViewModel = notificationViewModel,
                        playViewModel = playViewModel
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntentExtras(intent)
    }

    private fun handleIntentExtras(intent: Intent?) {
        if (intent?.getBooleanExtra(IcfMusicPlaybackService.EXTRA_OPEN_FULL_PLAYER, false) == true) {
            viewModel.openFullPlayer()
        }
        val openNotificationId = intent?.getStringExtra(NotificationConstants.EXTRA_OPEN_NOTIFICATION_ID)
        if (!openNotificationId.isNullOrBlank()) {
            viewModel.markIntroCompleted()
            viewModel.closeFullPlayer()
            viewModel.navigateTo(AppDestination.NotificationDetail(openNotificationId))
        }
    }
}

private fun requiredAudioPermission(): String {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
}

private fun Context.hasAudioReadPermission(): Boolean {
    return ContextCompat.checkSelfPermission(
        this,
        requiredAudioPermission()
    ) == PackageManager.PERMISSION_GRANTED
}

private fun Context.openAppSettings() {
    runCatching {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }
}

@Composable
fun IcfMusicAppRoot(
    activityContext: Context,
    viewModel: MusicViewModel,
    quickShareViewModel: QuickShareViewModel,
    notificationViewModel: NotificationViewModel,
    playViewModel: PlayViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val hasAudioPermission by viewModel.hasAudioPermission.collectAsStateWithLifecycle()
    val isScanning by viewModel.isScanning.collectAsStateWithLifecycle()
    val selectedBottomTab by viewModel.selectedBottomTab.collectAsStateWithLifecycle()
    val selectedLibraryTab by viewModel.selectedLibraryTab.collectAsStateWithLifecycle()
    val showDownloadsFolderOnly by viewModel.showDownloadsFolderOnly.collectAsStateWithLifecycle()
    val activeSortOption by viewModel.activeSortOption.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currentDestination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val backStackDepth by viewModel.backStackDepth.collectAsStateWithLifecycle()
    val isFullPlayerOpen by viewModel.isFullPlayerOpen.collectAsStateWithLifecycle()
    val hasCompletedIntro by viewModel.hasCompletedIntro.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val playbackState by viewModel.playbackState.collectAsStateWithLifecycle()
    val favoriteIds by viewModel.favoriteIds.collectAsStateWithLifecycle()
    val historyTimestamps by viewModel.historyTimestamps.collectAsStateWithLifecycle()
    val sortedSongs by viewModel.sortedSongs.collectAsStateWithLifecycle()
    val recentlyAddedSongs by viewModel.recentlyAddedSongs.collectAsStateWithLifecycle()
    val favoriteSongs by viewModel.favoriteSongs.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val downloadedSongs by viewModel.downloadedSongs.collectAsStateWithLifecycle()
    val downloadedFolders by viewModel.downloadedFolders.collectAsStateWithLifecycle()
    val recentHistory by viewModel.recentHistory.collectAsStateWithLifecycle()
    val recommendedMixes by viewModel.recommendedMixes.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()

    val unreadNotificationsCount by notificationViewModel.unreadCount.collectAsStateWithLifecycle()
    val filteredNotifications by notificationViewModel.filteredNotifications.collectAsStateWithLifecycle()
    val selectedNotificationFilter by notificationViewModel.selectedFilter.collectAsStateWithLifecycle()
    val pushNotificationsEnabled by notificationViewModel.pushNotificationsEnabled.collectAsStateWithLifecycle()
    val authState by notificationViewModel.authState.collectAsStateWithLifecycle()
    val composeDraft by notificationViewModel.composeDraft.collectAsStateWithLifecycle()
    val isSendingNotification by notificationViewModel.isSending.collectAsStateWithLifecycle()
    val lastDeliveryMessage by notificationViewModel.lastDeliveryMessage.collectAsStateWithLifecycle()
    val adminAnnouncements by notificationViewModel.adminAnnouncements.collectAsStateWithLifecycle()

    val playFeedUiState by playViewModel.feedUiState.collectAsStateWithLifecycle()
    val playFilteredItems by playViewModel.filteredPublishedItems.collectAsStateWithLifecycle()
    val playSearchQuery by playViewModel.searchQuery.collectAsStateWithLifecycle()
    val playSelectedFilter by playViewModel.selectedFilter.collectAsStateWithLifecycle()
    val playDraft by playViewModel.draft.collectAsStateWithLifecycle()
    val playOwnerPublished by playViewModel.ownerPublishedItems.collectAsStateWithLifecycle()
    val playOwnerDrafts by playViewModel.ownerDraftItems.collectAsStateWithLifecycle()
    val playIsSubmitting by playViewModel.isSubmitting.collectAsStateWithLifecycle()
    val playIsUploading by playViewModel.isUploadingMedia.collectAsStateWithLifecycle()
    val playUploadProgress by playViewModel.uploadProgress.collectAsStateWithLifecycle()
    val playStatusBanner by playViewModel.statusBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    val savePlaylistCustomArtwork: (Long, Uri) -> Unit = { playlistId, uri ->
        val existingPath = playlists.firstOrNull { it.id == playlistId }?.customArtworkPath
        coroutineScope.launch {
            val savedPath = PlaylistArtworkStorageManager.saveCustomCoverFromUri(
                context = context,
                playlistId = playlistId,
                sourceUri = uri,
                previousPath = existingPath
            )
            if (savedPath != null) {
                viewModel.updatePlaylistArtwork(
                    playlistId = playlistId,
                    newArtworkPath = savedPath,
                    onCleanupOldArtwork = { oldPath ->
                        PlaylistArtworkStorageManager.deleteCoverFile(context, oldPath)
                    }
                )
            } else {
                viewModel.showMessage(context.getString(R.string.msg_playlist_artwork_failed))
            }
        }
    }

    // Modal sheets & dialogs state
    var optionsSong by remember { mutableStateOf<Song?>(null) }
    var detailsSong by remember { mutableStateOf<Song?>(null) }
    var addToPlaylistSong by remember { mutableStateOf<Song?>(null) }
    var showSortSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var createPlaylistInitialSongId by remember { mutableStateOf<Long?>(null) }
    var renamingPlaylist by remember { mutableStateOf<PlaylistWithSongs?>(null) }
    var deletingPlaylist by remember { mutableStateOf<PlaylistWithSongs?>(null) }
    var addSongsTargetPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showProfilePhotoViewer by remember { mutableStateOf(false) }
    var pendingProfileCropUri by remember { mutableStateOf<Uri?>(null) }
    var profilePhotoMenuTrigger by remember { mutableStateOf(0) }

    // Return to Home tab when pressing back from Explore, Library, Downloads, or Profile
    BackHandler(enabled = currentDestination == AppDestination.RootTabs && selectedBottomTab != BottomNavTab.HOME && !isFullPlayerOpen) {
        viewModel.navigateBack()
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionRequestedOnce = true
        val granted = results[requiredAudioPermission()] == true || context.hasAudioReadPermission()
        viewModel.onPermissionStatusUpdated(granted)
    }

    val requestAudioPermissions: () -> Unit = {
        val perms = buildList {
            add(requiredAudioPermission())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        runCatching { permissionsLauncher.launch(perms) }
    }

    // Re-check permissions when returning from Android Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onPermissionStatusUpdated(context.hasAudioReadPermission())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(playbackState.isPlaying) {
        if (playbackState.isPlaying && !hasCompletedIntro) {
            viewModel.markIntroCompleted()
        }
    }

    LaunchedEffect(hasCompletedIntro) {
        val granted = context.hasAudioReadPermission()
        viewModel.onPermissionStatusUpdated(granted)
        if (hasCompletedIntro && !granted && !permissionRequestedOnce) {
            requestAudioPermissions()
        }
    }

    LaunchedEffect(preferences.listenerName) {
        quickShareViewModel.syncListenerName(preferences.listenerName)
    }

    val latestContext by rememberUpdatedState(context)

    LaunchedEffect(Unit) {
        viewModel.snackbarMessages.collect { uiText ->
            snackbarHostState.showSnackbar(uiText.asString(latestContext))
        }
    }

    LaunchedEffect(Unit) {
        quickShareViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        notificationViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    LaunchedEffect(Unit) {
        playViewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            bottomBar = {
                if (!isFullPlayerOpen) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Docked Persistent Mini-Player directly above 5-tab Bottom Navigation
                        AnimatedVisibility(visible = playbackState.currentSong != null) {
                            PersistentMiniPlayer(
                                playbackState = playbackState,
                                themeMode = preferences.themeMode,
                                onOpenFullPlayer = { viewModel.openFullPlayer() },
                                onTogglePlayPause = { viewModel.togglePlayPause() },
                                onSkipNext = { viewModel.skipNext() }
                            )
                        }
                        // Fixed 5-tab Bottom Navigation Bar
                        IcfBottomNavigationBar(
                            selectedTab = selectedBottomTab,
                            themeMode = preferences.themeMode,
                            accentPreset = preferences.accentPreset,
                            onSelectTab = viewModel::selectBottomTab
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = currentDestination to backStackDepth,
                    contentKey = { it.first },
                    transitionSpec = {
                        val isForward = targetState.second >= initialState.second &&
                            targetState.first != AppDestination.RootTabs
                        if (isForward) {
                            (slideInHorizontally(animationSpec = tween(220)) { it / 5 } + fadeIn(tween(220)))
                                .togetherWith(
                                    slideOutHorizontally(animationSpec = tween(200)) { -it / 8 } + fadeOut(tween(180))
                                )
                        } else {
                            (slideInHorizontally(animationSpec = tween(220)) { -it / 6 } + fadeIn(tween(220)))
                                .togetherWith(
                                    slideOutHorizontally(animationSpec = tween(200)) { it / 5 } + fadeOut(tween(180))
                                )
                        }
                    },
                    label = "app_destination_transition"
                ) { (dest, _) ->
                    when (dest) {
                        AppDestination.RootTabs -> {
                        Crossfade(
                            targetState = selectedBottomTab,
                            animationSpec = tween(durationMillis = 180),
                            label = "bottom_tab_crossfade"
                        ) { tab ->
                            when (tab) {
                                BottomNavTab.HOME -> HomeHubScreen(
                                    listenerName = preferences.listenerName,
                                    hasAudioPermission = hasAudioPermission,
                                    showPermissionSettingsFallback = permissionRequestedOnce && !hasAudioPermission,
                                    isScanning = isScanning,
                                    allSongs = sortedSongs,
                                    recentlyAddedSongs = recentlyAddedSongs,
                                    recentHistory = recentHistory,
                                    favoriteSongs = favoriteSongs,
                                    recommendedMixes = recommendedMixes,
                                    playbackState = playbackState,
                                    onRequestPermission = requestAudioPermissions,
                                    onOpenAppSettings = { context.openAppSettings() },
                                    onOpenSearch = { viewModel.navigateTo(AppDestination.Search) },
                                    onOpenSort = { showSortSheet = true },
                                    onRescan = { viewModel.rescanLibrary(showToast = true) },
                                    onPlaySongs = { list, index, source ->
                                        viewModel.playSongList(list, index, source)
                                    },
                                    onShuffleSongs = viewModel::shuffleAndPlay,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onOpenFullPlayer = viewModel::openFullPlayer,
                                    onOpenRecentHistory = { viewModel.navigateTo(AppDestination.RecentHistory) },
                                    onOpenFavoritesLibrary = {
                                        viewModel.selectLibraryTab(LibraryCategoryTab.FAVORITES)
                                        viewModel.selectBottomTab(BottomNavTab.LIBRARY)
                                    },
                                    onOpenSongOptions = { optionsSong = it },
                                    unreadNotificationsCount = unreadNotificationsCount,
                                    onOpenNotifications = {
                                        viewModel.navigateTo(AppDestination.NotificationCenter)
                                    }
                                )

                                BottomNavTab.EXPLORE -> ExploreOfflineScreen(
                                    hasAudioPermission = hasAudioPermission,
                                    showPermissionSettingsFallback = permissionRequestedOnce && !hasAudioPermission,
                                    isScanning = isScanning,
                                    genres = genres,
                                    artists = artists,
                                    albums = albums,
                                    folders = folders,
                                    recentlyAddedSongs = recentlyAddedSongs,
                                    playbackState = playbackState,
                                    onRequestPermission = requestAudioPermissions,
                                    onOpenAppSettings = { context.openAppSettings() },
                                    onRescan = { viewModel.rescanLibrary(showToast = true) },
                                    onOpenSearch = { viewModel.navigateTo(AppDestination.Search) },
                                    onOpenGenre = { genreName ->
                                        viewModel.navigateTo(AppDestination.GenreDetail(genreName))
                                    },
                                    onOpenArtist = { name ->
                                        viewModel.navigateTo(AppDestination.ArtistDetail(name))
                                    },
                                    onOpenAlbum = { album ->
                                        viewModel.navigateTo(AppDestination.AlbumDetail(album.albumId, album.name))
                                    },
                                    onOpenFolder = { path ->
                                        viewModel.navigateTo(AppDestination.FolderDetail(path))
                                    },
                                    onPlaySongs = { list, index, source ->
                                        viewModel.playSongList(list, index, source)
                                    },
                                    onOpenSongOptions = { optionsSong = it }
                                )

                                BottomNavTab.LIBRARY -> HomeLibraryScreen(
                                    hasAudioPermission = hasAudioPermission,
                                    showPermissionSettingsFallback = permissionRequestedOnce && !hasAudioPermission,
                                    isScanning = isScanning,
                                    selectedTab = selectedLibraryTab,
                                    songs = sortedSongs,
                                    favoriteSongs = favoriteSongs,
                                    playlists = playlists,
                                    folders = folders,
                                    artists = artists,
                                    albums = albums,
                                    recentHistory = recentHistory,
                                    playbackState = playbackState,
                                    onSelectTab = viewModel::selectLibraryTab,
                                    onRequestPermission = requestAudioPermissions,
                                    onOpenAppSettings = { context.openAppSettings() },
                                    onOpenSearch = { viewModel.navigateTo(AppDestination.Search) },
                                    onOpenSort = { showSortSheet = true },
                                    onOpenProfileSettings = { viewModel.selectBottomTab(BottomNavTab.PROFILE) },
                                    onRescan = { viewModel.rescanLibrary(showToast = true) },
                                    onPlaySongs = { list, index, source ->
                                        viewModel.playSongList(list, index, source)
                                    },
                                    onShuffleSongs = viewModel::shuffleAndPlay,
                                    onOpenSongOptions = { optionsSong = it },
                                    onCreatePlaylistClick = {
                                        createPlaylistInitialSongId = null
                                        showCreatePlaylistDialog = true
                                    },
                                    onRenamePlaylistClick = { renamingPlaylist = it },
                                    onDeletePlaylistClick = { deletingPlaylist = it },
                                    onOpenPlaylist = { id ->
                                        viewModel.navigateTo(AppDestination.PlaylistDetail(id))
                                    },
                                    onOpenFolder = { path ->
                                        viewModel.navigateTo(AppDestination.FolderDetail(path))
                                    },
                                    onOpenArtist = { name ->
                                        viewModel.navigateTo(AppDestination.ArtistDetail(name))
                                    },
                                    onOpenAlbum = { album ->
                                        viewModel.navigateTo(AppDestination.AlbumDetail(album.albumId, album.name))
                                    }
                                )

                                BottomNavTab.PLAY -> PlayHubScreen(
                                    feedState = playFeedUiState,
                                    filteredItems = playFilteredItems,
                                    searchQuery = playSearchQuery,
                                    selectedFilter = playSelectedFilter,
                                    authState = authState,
                                    onSearchQueryChange = playViewModel::updateSearchQuery,
                                    onSelectFilter = playViewModel::selectFilter,
                                    onRefresh = playViewModel::refreshFeed,
                                    onSignInWithGoogle = {
                                        notificationViewModel.signInWithGoogle(activityContext)
                                    },
                                    onOpenContent = { item ->
                                        viewModel.navigateTo(AppDestination.PlayContentDetail(item.id))
                                    },
                                    onOpenOwnerStudio = {
                                        viewModel.navigateTo(AppDestination.OwnerContentDashboard)
                                    }
                                )

                                BottomNavTab.PROFILE -> ProfileScreen(
                                    preferences = preferences,
                                    playbackState = playbackState,
                                    hasAudioPermission = hasAudioPermission,
                                    isScanning = isScanning,
                                    totalSongsCount = sortedSongs.size,
                                    favoritesCount = favoriteSongs.size,
                                    playlistsCount = playlists.size,
                                    recentHistoryCount = recentHistory.size,
                                    onUpdateListenerName = viewModel::updateListenerName,
                                    onOpenPhotoViewer = { showProfilePhotoViewer = true },
                                    onOpenPhotoCropper = { uri -> pendingProfileCropUri = uri },
                                    onRemoveProfilePhoto = {
                                        viewModel.removeProfilePhoto { oldPath ->
                                            ProfilePhotoStorageManager.deleteProfilePhoto(context, oldPath)
                                        }
                                    },
                                    onProfileMessage = viewModel::showMessage,
                                    openPhotoMenuSignal = profilePhotoMenuTrigger,
                                    onToggleDarkMode = viewModel::toggleDarkMode,
                                    onSelectThemeMode = viewModel::setThemeMode,
                                    onSelectAccent = viewModel::setAccentPreset,
                                    onToggleAutoScan = viewModel::setAutoScanOnLaunch,
                                    onRescanMusic = { viewModel.rescanLibrary(showToast = true) },
                                    onRequestOrOpenPermissions = {
                                        if (hasAudioPermission) context.openAppSettings()
                                        else requestAudioPermissions()
                                    },
                                    onSelectDefaultSort = { option ->
                                        viewModel.setSortOption(option, persistAsDefault = true)
                                    },
                                    onToggleShuffle = viewModel::toggleShuffle,
                                    onCycleRepeat = viewModel::cycleRepeatMode,
                                    onOpenRecentHistory = { viewModel.navigateTo(AppDestination.RecentHistory) },
                                    onClearPlayHistory = viewModel::clearPlayHistory,
                                    onOpenQuickShare = quickShareViewModel::openHomeSheet,
                                    onOpenLanguageSettings = { viewModel.navigateTo(AppDestination.AppLanguage) },
                                    unreadNotificationsCount = unreadNotificationsCount,
                                    isVerifiedOwner = authState.isVerifiedOwner,
                                    onOpenNotifications = {
                                        viewModel.navigateTo(AppDestination.NotificationCenter)
                                    },
                                    onOpenOwnerAdminPanel = {
                                        viewModel.navigateTo(AppDestination.OwnerAdminPanel)
                                    },
                                    onOpenOwnerPlayStudio = {
                                        viewModel.navigateTo(AppDestination.OwnerContentDashboard)
                                    },
                                    onOpenDownloads = {
                                        viewModel.navigateTo(AppDestination.Downloads)
                                    },
                                    onOpenMySongs = {
                                        viewModel.navigateTo(AppDestination.MySongs)
                                    },
                                    onOpenMyFavorites = {
                                        viewModel.navigateTo(AppDestination.MyFavorites)
                                    },
                                    onOpenMyPlaylists = {
                                        viewModel.navigateTo(AppDestination.MyPlaylists)
                                    }
                                )
                            }
                        }
                    }

                    AppDestination.Search -> SearchScreen(
                        query = searchQuery,
                        results = searchResults,
                        playbackState = playbackState,
                        onQueryChange = viewModel::updateSearchQuery,
                        onBack = { viewModel.navigateBack() },
                        onPlaySongs = { list, index, source ->
                            viewModel.playSongList(list, index, source)
                        },
                        onOpenSongOptions = { optionsSong = it },
                        onOpenArtist = { name -> viewModel.navigateTo(AppDestination.ArtistDetail(name)) },
                        onOpenAlbum = { album ->
                            viewModel.navigateTo(AppDestination.AlbumDetail(album.albumId, album.name))
                        },
                        onOpenFolder = { path -> viewModel.navigateTo(AppDestination.FolderDetail(path)) }
                    )

                    AppDestination.RecentHistory -> RecentHistoryScreen(
                        historyItems = recentHistory,
                        playbackState = playbackState,
                        onBack = { viewModel.navigateBack() },
                        onPlaySongs = { list, index, source ->
                            viewModel.playSongList(list, index, source)
                        },
                        onClearHistory = viewModel::clearPlayHistory,
                        onOpenSongOptions = { optionsSong = it }
                    )

                    is AppDestination.PlaylistDetail -> {
                        val playlist = playlists.firstOrNull { it.id == dest.playlistId }
                        PlaylistDetailScreen(
                            playlist = playlist,
                            playbackState = playbackState,
                            onBack = { viewModel.navigateBack() },
                            onPlaySongs = { list, index, source ->
                                viewModel.playSongList(list, index, source)
                            },
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onAddSongsClick = { addSongsTargetPlaylistId = dest.playlistId },
                            onRenameClick = { renamingPlaylist = it },
                            onDeleteClick = { deletingPlaylist = it },
                            onMoveSong = viewModel::moveSongInPlaylist,
                            onRemoveSong = viewModel::removeSongFromPlaylist,
                            onOpenSongOptions = { optionsSong = it },
                            onPickCustomArtwork = savePlaylistCustomArtwork
                        )
                    }

                    AppDestination.MySongs -> MySongsScreen(
                        songs = sortedSongs,
                        favoriteIds = favoriteIds,
                        folders = folders,
                        historyTimestamps = historyTimestamps,
                        playbackState = playbackState,
                        hasAudioPermission = hasAudioPermission,
                        showPermissionSettingsFallback = permissionRequestedOnce && !hasAudioPermission,
                        isScanning = isScanning,
                        initialSortOption = activeSortOption,
                        onBack = { viewModel.navigateBack() },
                        onRequestPermission = requestAudioPermissions,
                        onOpenAppSettings = { context.openAppSettings() },
                        onRescan = { viewModel.rescanLibrary(showToast = true) },
                        onPlaySongs = { list, index, source ->
                            viewModel.playSongList(list, index, source)
                        },
                        onShuffleSongs = viewModel::shuffleAndPlay,
                        onOpenSongOptions = { optionsSong = it }
                    )

                    AppDestination.MyFavorites -> MyFavoritesScreen(
                        favoriteSongs = favoriteSongs,
                        playbackState = playbackState,
                        onBack = { viewModel.navigateBack() },
                        onPlaySongs = { list, index, source ->
                            viewModel.playSongList(list, index, source)
                        },
                        onShuffleSongs = viewModel::shuffleAndPlay,
                        onRemoveFavorite = viewModel::toggleFavorite,
                        onOpenSongOptions = { optionsSong = it },
                        onBrowseMySongs = { viewModel.navigateTo(AppDestination.MySongs) }
                    )

                    AppDestination.MyPlaylists -> MyPlaylistsScreen(
                        playlists = playlists,
                        onBack = { viewModel.navigateBack() },
                        onCreatePlaylist = {
                            createPlaylistInitialSongId = null
                            showCreatePlaylistDialog = true
                        },
                        onOpenPlaylist = { playlistId ->
                            viewModel.navigateTo(AppDestination.PlaylistDetail(playlistId))
                        },
                        onPlayPlaylist = { playlist ->
                            viewModel.playSongList(playlist.songs, 0, playlist.name)
                        },
                        onAddSongsToPlaylist = { playlistId ->
                            addSongsTargetPlaylistId = playlistId
                        },
                        onRenamePlaylist = { renamingPlaylist = it },
                        onDeletePlaylist = { deletingPlaylist = it },
                        onPickCustomArtwork = savePlaylistCustomArtwork,
                        onRemoveCustomArtwork = { playlistId ->
                            viewModel.updatePlaylistArtwork(
                                playlistId = playlistId,
                                newArtworkPath = null,
                                onCleanupOldArtwork = { oldPath ->
                                    PlaylistArtworkStorageManager.deleteCoverFile(context, oldPath)
                                }
                            )
                        }
                    )

                    is AppDestination.FolderDetail -> {
                        val folder = folders.firstOrNull { it.folderPath == dest.folderPath }
                        FolderDetailScreen(
                            folder = folder,
                            playbackState = playbackState,
                            onBack = { viewModel.navigateBack() },
                            onPlaySongs = { list, index, source ->
                                viewModel.playSongList(list, index, source)
                            },
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onOpenSongOptions = { optionsSong = it }
                        )
                    }

                    is AppDestination.ArtistDetail -> {
                        val artist = artists.firstOrNull { it.name == dest.artistName }
                        ArtistDetailScreen(
                            artist = artist,
                            playbackState = playbackState,
                            onBack = { viewModel.navigateBack() },
                            onPlaySongs = { list, index, source ->
                                viewModel.playSongList(list, index, source)
                            },
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onOpenSongOptions = { optionsSong = it }
                        )
                    }

                    is AppDestination.AlbumDetail -> {
                        val album = albums.firstOrNull {
                            it.albumId == dest.albumId && it.name == dest.albumName
                        } ?: albums.firstOrNull { it.name == dest.albumName }
                        AlbumDetailScreen(
                            album = album,
                            playbackState = playbackState,
                            onBack = { viewModel.navigateBack() },
                            onPlaySongs = { list, index, source ->
                                viewModel.playSongList(list, index, source)
                            },
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onOpenSongOptions = { optionsSong = it }
                        )
                    }

                    is AppDestination.GenreDetail -> {
                        val genre = genres.firstOrNull { it.name == dest.genreName }
                        GenreDetailScreen(
                            genre = genre,
                            playbackState = playbackState,
                            onBack = { viewModel.navigateBack() },
                            onPlaySongs = { list, index, source ->
                                viewModel.playSongList(list, index, source)
                            },
                            onShuffleSongs = viewModel::shuffleAndPlay,
                            onOpenSongOptions = { optionsSong = it }
                        )
                    }

                    AppDestination.AppLanguage -> LanguageSelectionScreen(
                        currentLanguageTag = preferences.appLanguageTag,
                        onBack = { viewModel.navigateBack() },
                        onApplyLanguage = { languageTag ->
                            viewModel.setAppLanguage(languageTag)
                            viewModel.navigateBack()
                        }
                    )

                    AppDestination.NotificationCenter -> NotificationCenterScreen(
                        notifications = filteredNotifications,
                        unreadCount = unreadNotificationsCount,
                        selectedFilter = selectedNotificationFilter,
                        pushNotificationsEnabled = pushNotificationsEnabled,
                        authState = authState,
                        onBack = { viewModel.navigateBack() },
                        onSelectFilter = notificationViewModel::setFilter,
                        onOpenNotification = { item ->
                            notificationViewModel.markAsRead(item.id)
                            viewModel.navigateTo(AppDestination.NotificationDetail(item.id))
                        },
                        onMarkAsRead = notificationViewModel::markAsRead,
                        onMarkAllAsRead = notificationViewModel::markAllAsRead,
                        onClearHistory = notificationViewModel::clearNotificationHistory,
                        onTogglePushNotifications = notificationViewModel::setPushNotificationsEnabled,
                        onSignInWithGoogle = {
                            notificationViewModel.signInWithGoogle(activityContext)
                        },
                        onSignOut = notificationViewModel::signOut,
                        onOpenOwnerAdminPanel = {
                            viewModel.navigateTo(AppDestination.OwnerAdminPanel)
                        }
                    )

                    is AppDestination.NotificationDetail -> {
                        val detailItem by remember(dest.notificationId) {
                            notificationViewModel.observeNotificationById(dest.notificationId)
                        }.collectAsStateWithLifecycle(initialValue = null)
                        NotificationDetailScreen(
                            notification = detailItem,
                            onBack = { viewModel.navigateBack() },
                            onMarkAsRead = notificationViewModel::markAsRead,
                            onInvalidLink = viewModel::showMessage
                        )
                    }

                    AppDestination.OwnerAdminPanel -> OwnerAdminNotificationScreen(
                        authState = authState,
                        draft = composeDraft,
                        isSending = isSendingNotification,
                        lastDeliveryMessage = lastDeliveryMessage,
                        adminHistory = adminAnnouncements,
                        onBack = { viewModel.navigateBack() },
                        onSignInWithGoogle = {
                            notificationViewModel.signInWithGoogle(activityContext)
                        },
                        onSignOut = notificationViewModel::signOut,
                        onUpdateDraft = notificationViewModel::updateDraft,
                        onSelectCategory = notificationViewModel::selectDraftCategory,
                        onSendNotification = notificationViewModel::sendNotification,
                        onDeleteAnnouncement = notificationViewModel::deleteCloudAnnouncement
                    )

                    AppDestination.Downloads -> DownloadsScreen(
                        hasAudioPermission = hasAudioPermission,
                        showPermissionSettingsFallback = permissionRequestedOnce && !hasAudioPermission,
                        isScanning = isScanning,
                        showDownloadsFolderOnly = showDownloadsFolderOnly,
                        downloadedSongs = downloadedSongs,
                        downloadedFolders = downloadedFolders,
                        allSongs = sortedSongs,
                        allFolders = folders,
                        playbackState = playbackState,
                        onToggleScope = viewModel::setShowDownloadsFolderOnly,
                        onRequestPermission = requestAudioPermissions,
                        onOpenAppSettings = { context.openAppSettings() },
                        onRescan = { viewModel.rescanLibrary(showToast = true) },
                        onOpenSearch = { viewModel.navigateTo(AppDestination.Search) },
                        onOpenFolder = { path ->
                            viewModel.navigateTo(AppDestination.FolderDetail(path))
                        },
                        onPlaySongs = { list, index, source ->
                            viewModel.playSongList(list, index, source)
                        },
                        onShuffleSongs = viewModel::shuffleAndPlay,
                        onOpenSongOptions = { optionsSong = it },
                        onBack = { viewModel.navigateBack() }
                    )

                    is AppDestination.PlayContentDetail -> {
                        val contentItem = playViewModel.findContentById(dest.contentId)
                        val isLiked by remember(dest.contentId, authState.uid) {
                            playViewModel.observeUserLiked(dest.contentId)
                        }.collectAsStateWithLifecycle(initialValue = false)

                        PlayContentDetailScreen(
                            item = contentItem,
                            isLiked = isLiked,
                            isVerifiedOwner = authState.isVerifiedOwner,
                            onBack = { viewModel.navigateBack() },
                            onPauseLocalMusic = viewModel::pausePlaybackIfPlaying,
                            onToggleLike = playViewModel::toggleLike,
                            onOwnerEdit = { item ->
                                playViewModel.loadForEditing(item)
                                viewModel.navigateTo(AppDestination.OwnerContentDashboard)
                            },
                            onMessage = viewModel::showMessage
                        )
                    }

                    AppDestination.OwnerContentDashboard -> OwnerContentDashboardScreen(
                        authState = authState,
                        draft = playDraft,
                        publishedItems = playOwnerPublished,
                        draftItems = playOwnerDrafts,
                        isSubmitting = playIsSubmitting,
                        isUploadingMedia = playIsUploading,
                        uploadProgress = playUploadProgress,
                        statusBanner = playStatusBanner,
                        onBack = { viewModel.navigateBack() },
                        onSignInWithGoogle = {
                            notificationViewModel.signInWithGoogle(activityContext)
                        },
                        onSignOut = notificationViewModel::signOut,
                        onStartNewVideo = playViewModel::startNewVideoUpload,
                        onStartNewPost = playViewModel::startNewPostCreation,
                        onUpdateDraft = playViewModel::updateDraft,
                        onSelectContentType = playViewModel::selectContentType,
                        onSelectCategory = playViewModel::selectCategory,
                        onUploadThumbnail = playViewModel::uploadThumbnailOrImage,
                        onUploadVideoFile = playViewModel::uploadVideoFile,
                        onSaveOrPublish = playViewModel::saveOrPublishContent,
                        onEditItem = playViewModel::loadForEditing,
                        onSetPublishedStatus = playViewModel::setPublishedStatus,
                        onDeleteItem = playViewModel::deleteContent
                    )
                    }
                }
            }
        }

        // Full-Screen Music Player Overlay
        AnimatedVisibility(
            visible = isFullPlayerOpen && playbackState.currentSong != null,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            val currentSong = playbackState.currentSong
            if (currentSong != null) {
                FullPlayerScreen(
                    playbackState = playbackState,
                    isFavorite = currentSong.id in favoriteIds,
                    initialVolumeFraction = viewModel.getVolumeFraction(),
                    onCollapse = { viewModel.closeFullPlayer() },
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekTo = viewModel::seekTo,
                    onSkipNext = viewModel::skipNext,
                    onSkipPrevious = viewModel::skipPrevious,
                    onToggleShuffle = viewModel::toggleShuffle,
                    onCycleRepeat = viewModel::cycleRepeatMode,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onOpenQueue = { showQueueSheet = true },
                    onAddToPlaylist = { addToPlaylistSong = it },
                    onShowTrackInfo = { detailsSong = it },
                    onOpenMoreOptions = { optionsSong = it },
                    onVolumeChange = viewModel::setVolumeFraction
                )
            }
        }

        // ICF Music Quick Share Overlay & Home Sheet
        QuickShareHost(
            quickShareViewModel = quickShareViewModel,
            localSongs = sortedSongs
        )

        // Full-Screen Profile Photo Viewer Overlay (Edge-to-Edge Activity Window)
        if (showProfilePhotoViewer) {
            ProfilePhotoViewerOverlay(
                listenerName = preferences.listenerName,
                profilePhotoPath = preferences.profilePhotoPath,
                onDismiss = { showProfilePhotoViewer = false },
                onChangePhoto = { profilePhotoMenuTrigger++ }
            )
        }

        // Full-Screen Profile Photo Crop & Reposition Overlay (Edge-to-Edge Activity Window)
        pendingProfileCropUri?.let { cropUri ->
            ProfilePhotoCropperScreen(
                sourceUri = cropUri,
                previousPhotoPath = preferences.profilePhotoPath,
                onCancel = {
                    pendingProfileCropUri = null
                    ProfilePhotoStorageManager.cleanupTempCameraFile(context)
                },
                onSaved = { savedPath ->
                    viewModel.updateProfilePhoto(savedPath)
                    pendingProfileCropUri = null
                },
                onError = { message ->
                    viewModel.showMessage(message)
                }
            )
        }

        // Launch Animation Intro Video Overlay
        AnimatedVisibility(
            visible = !hasCompletedIntro,
            exit = fadeOut(animationSpec = tween(durationMillis = 420))
        ) {
            IntroSplashScreen(
                onIntroFinished = { viewModel.markIntroCompleted() }
            )
        }
    }

    // Bottom Sheets & Dialogs
    optionsSong?.let { song ->
        SongOptionsBottomSheet(
            song = song,
            isFavorite = song.id in favoriteIds,
            onDismiss = { optionsSong = null },
            onPlayNext = { viewModel.playNext(song) },
            onAddToQueue = { viewModel.addToQueue(song) },
            onToggleFavorite = { viewModel.toggleFavorite(song) },
            onAddToPlaylist = { addToPlaylistSong = song },
            onViewDetails = { detailsSong = song },
            onGoToAlbum = {
                viewModel.closeFullPlayer()
                viewModel.navigateTo(AppDestination.AlbumDetail(song.albumId, song.album))
            },
            onGoToArtist = {
                viewModel.closeFullPlayer()
                viewModel.navigateTo(AppDestination.ArtistDetail(song.artist))
            }
        )
    }

    detailsSong?.let { song ->
        TrackDetailsDialog(
            song = song,
            onDismiss = { detailsSong = null }
        )
    }

    if (showSortSheet) {
        SortOptionsBottomSheet(
            currentSort = activeSortOption,
            onDismiss = { showSortSheet = false },
            onSelectSort = { option -> viewModel.setSortOption(option, persistAsDefault = false) }
        )
    }

    addToPlaylistSong?.let { song ->
        AddToPlaylistBottomSheet(
            song = song,
            playlists = playlists,
            onDismiss = { addToPlaylistSong = null },
            onSelectPlaylist = { playlist ->
                viewModel.addSongToPlaylist(playlist.id, playlist.name, song)
            },
            onCreateNewPlaylist = {
                createPlaylistInitialSongId = song.id
                showCreatePlaylistDialog = true
            }
        )
    }

    if (showQueueSheet) {
        QueueBottomSheet(
            queue = playbackState.queue,
            currentIndex = playbackState.currentQueueIndex,
            onDismiss = { showQueueSheet = false },
            onJumpToIndex = viewModel::jumpToQueueIndex,
            onMoveItem = viewModel::moveQueueItem,
            onRemoveItem = viewModel::removeFromQueue
        )
    }

    if (showCreatePlaylistDialog) {
        PlaylistNameDialog(
            title = stringResource(R.string.dialog_create_playlist_title),
            confirmLabel = stringResource(R.string.action_create),
            onDismiss = {
                showCreatePlaylistDialog = false
                createPlaylistInitialSongId = null
            },
            onConfirm = { name ->
                viewModel.createPlaylist(name, createPlaylistInitialSongId)
            }
        )
    }

    renamingPlaylist?.let { playlist ->
        PlaylistNameDialog(
            title = stringResource(R.string.action_rename_playlist),
            initialName = playlist.name,
            confirmLabel = stringResource(R.string.action_save),
            onDismiss = { renamingPlaylist = null },
            onConfirm = { newName ->
                viewModel.renamePlaylist(playlist.id, newName)
            }
        )
    }

    deletingPlaylist?.let { playlist ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = {
                Text(
                    text = stringResource(R.string.dialog_delete_playlist_title),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_delete_playlist_msg, playlist.name),
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePlaylist(
                            playlistId = playlist.id,
                            name = playlist.name,
                            onCleanupArtwork = { oldPath ->
                                PlaylistArtworkStorageManager.deleteCoverFile(context, oldPath)
                            }
                        )
                        deletingPlaylist = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    addSongsTargetPlaylistId?.let { targetPlaylistId ->
        val targetPlaylist = playlists.firstOrNull { it.id == targetPlaylistId }
        val existingIds = targetPlaylist?.songs?.map { it.id }?.toSet().orEmpty()
        AddSongsPickerDialog(
            allSongs = sortedSongs,
            existingSongIds = existingIds,
            onDismiss = { addSongsTargetPlaylistId = null },
            onConfirmSelection = { selectedSongIds ->
                viewModel.addSongsToPlaylist(targetPlaylistId, selectedSongIds)
            }
        )
    }
}
