package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.FolderGroup
import com.example.model.LibraryCategoryTab
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithSongs
import com.example.model.RecentHistoryItem
import com.example.model.Song
import com.example.model.formatDuration
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.AudioPermissionState
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.IcfBrandLogo
import com.example.ui.components.ShuffleAndRescanBar
import com.example.ui.components.SongListItem
import com.example.ui.theme.FavoriteHeartRed

@Composable
fun HomeLibraryScreen(
    hasAudioPermission: Boolean,
    showPermissionSettingsFallback: Boolean,
    isScanning: Boolean,
    selectedTab: LibraryCategoryTab,
    songs: List<Song>,
    favoriteSongs: List<Song>,
    playlists: List<PlaylistWithSongs>,
    folders: List<FolderGroup>,
    artists: List<ArtistGroup>,
    albums: List<AlbumGroup>,
    recentHistory: List<RecentHistoryItem>,
    playbackState: PlaybackUiState,
    onSelectTab: (LibraryCategoryTab) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onOpenProfileSettings: () -> Unit,
    onRescan: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onRenamePlaylistClick: (PlaylistWithSongs) -> Unit,
    onDeletePlaylistClick: (PlaylistWithSongs) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("library_screen")
    ) {
        HomeTopHeader(
            onSearchClick = onOpenSearch,
            onSortClick = onOpenSort,
            onSettingsClick = onOpenProfileSettings
        )

        if (!hasAudioPermission) {
            AudioPermissionState(
                showSettingsFallback = showPermissionSettingsFallback,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenAppSettings,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        LibraryCategoryTabsRow(
            selectedTab = selectedTab,
            onSelectTab = onSelectTab
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (selectedTab) {
                LibraryCategoryTab.SONGS -> SongsTabContent(
                    songs = songs,
                    isScanning = isScanning,
                    playbackState = playbackState,
                    onRescan = onRescan,
                    onPlaySongs = onPlaySongs,
                    onShuffleSongs = onShuffleSongs,
                    onOpenSongOptions = onOpenSongOptions
                )

                LibraryCategoryTab.FAVORITES -> FavoritesTabContent(
                    favoriteSongs = favoriteSongs,
                    playbackState = playbackState,
                    onPlaySongs = onPlaySongs,
                    onShuffleSongs = onShuffleSongs,
                    onOpenSongOptions = onOpenSongOptions
                )

                LibraryCategoryTab.PLAYLISTS -> PlaylistsTabContent(
                    playlists = playlists,
                    favoriteSongs = favoriteSongs,
                    onCreatePlaylist = onCreatePlaylistClick,
                    onOpenFavorites = { onSelectTab(LibraryCategoryTab.FAVORITES) },
                    onOpenPlaylist = onOpenPlaylist,
                    onPlayPlaylist = { pl ->
                        if (pl.songs.isNotEmpty()) onPlaySongs(pl.songs, 0, pl.name)
                    },
                    onRenamePlaylist = onRenamePlaylistClick,
                    onDeletePlaylist = onDeletePlaylistClick
                )

                LibraryCategoryTab.FOLDERS -> FoldersTabContent(
                    folders = folders,
                    isScanning = isScanning,
                    onRescan = onRescan,
                    onOpenFolder = onOpenFolder,
                    onPlayFolder = { folder ->
                        if (folder.songs.isNotEmpty()) onPlaySongs(folder.songs, 0, folder.folderName)
                    }
                )

                LibraryCategoryTab.ARTISTS -> ArtistsTabContent(
                    artists = artists,
                    isScanning = isScanning,
                    onRescan = onRescan,
                    onOpenArtist = onOpenArtist
                )

                LibraryCategoryTab.ALBUMS -> AlbumsTabContent(
                    albums = albums,
                    isScanning = isScanning,
                    onRescan = onRescan,
                    onOpenAlbum = onOpenAlbum,
                    onPlayAlbum = { album ->
                        if (album.songs.isNotEmpty()) onPlaySongs(album.songs, 0, album.name)
                    }
                )

                LibraryCategoryTab.RECENTLY_PLAYED -> LibraryRecentlyPlayedTabContent(
                    historyItems = recentHistory,
                    playbackState = playbackState,
                    onPlaySongs = onPlaySongs,
                    onOpenSongOptions = onOpenSongOptions
                )
            }
        }
    }
}

@Composable
private fun LibraryRecentlyPlayedTabContent(
    historyItems: List<RecentHistoryItem>,
    playbackState: PlaybackUiState,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit
) {
    if (historyItems.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.library_no_recent_title),
            description = stringResource(R.string.library_no_recent_desc)
        )
        return
    }
    val songs = historyItems.map { it.song }
    val recentSource = stringResource(R.string.tab_recently_played)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_recently_played_list"),
        contentPadding = PaddingValues(vertical = 8.dp)
    ) {
        itemsIndexed(historyItems, key = { _, item -> "lib_rp_${item.song.id}" }) { index, item ->
            SongListItem(
                song = item.song,
                isActive = playbackState.currentSong?.id == item.song.id,
                isPlaying = playbackState.isPlaying,
                onClick = { onPlaySongs(songs, index, recentSource) },
                onLongClick = { onOpenSongOptions(item.song) },
                onMoreClick = { onOpenSongOptions(item.song) }
            )
        }
    }
}

@Composable
private fun HomeTopHeader(
    onSearchClick: () -> Unit,
    onSortClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IcfBrandLogo(size = 36.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.nav_library),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onSearchClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("header_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = onSortClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("header_sort_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Sort,
                    contentDescription = stringResource(R.string.cd_sort),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            IconButton(
                onClick = onSettingsClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("header_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }
    }
}

@Composable
private fun LibraryCategoryTabsRow(
    selectedTab: LibraryCategoryTab,
    onSelectTab: (LibraryCategoryTab) -> Unit
) {
    val tabs = LibraryCategoryTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)
    ScrollableTabRow(
        selectedTabIndex = selectedIndex,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.primary,
        edgePadding = 12.dp,
        divider = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        },
        indicator = { tabPositions ->
            if (selectedIndex in tabPositions.indices) {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier
                        .tabIndicatorOffset(tabPositions[selectedIndex])
                        .padding(horizontal = 16.dp)
                        .clip(CircleShape),
                    height = 3.dp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    ) {
        tabs.forEach { tab ->
            val selected = tab == selectedTab
            Tab(
                selected = selected,
                onClick = { onSelectTab(tab) },
                modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                text = {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            )
        }
    }
}

@Composable
private fun SongsTabContent(
    songs: List<Song>,
    isScanning: Boolean,
    playbackState: PlaybackUiState,
    onRescan: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit
) {
    if (songs.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.empty_library_title),
            description = stringResource(R.string.empty_library_description),
            actionLabel = stringResource(R.string.action_rescan_music),
            isScanning = isScanning,
            onAction = onRescan
        )
        return
    }

    val allSongsSource = stringResource(R.string.tab_all_songs)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("songs_list"),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "shuffle_bar") {
            ShuffleAndRescanBar(
                songCount = songs.size,
                isScanning = isScanning,
                onShuffleAll = { onShuffleSongs(songs, allSongsSource) },
                onPlayAll = { onPlaySongs(songs, 0, allSongsSource) },
                onRescan = onRescan
            )
        }
        itemsIndexed(songs, key = { _, song -> song.id }) { index, song ->
            val isActive = playbackState.currentSong?.id == song.id
            SongListItem(
                song = song,
                isActive = isActive,
                isPlaying = playbackState.isPlaying,
                onClick = { onPlaySongs(songs, index, allSongsSource) },
                onLongClick = { onOpenSongOptions(song) },
                onMoreClick = { onOpenSongOptions(song) },
                modifier = Modifier.testTag("song_row_${song.id}")
            )
        }
    }
}

@Composable
private fun FavoritesTabContent(
    favoriteSongs: List<Song>,
    playbackState: PlaybackUiState,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit
) {
    if (favoriteSongs.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.library_no_favorites_title),
            description = stringResource(R.string.library_no_favorites_desc)
        )
        return
    }

    val favoritesSource = stringResource(R.string.tab_favorites)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("favorites_list"),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item(key = "fav_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { onPlaySongs(favoriteSongs, 0, favoritesSource) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("play_all_favorites_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.library_play_favorites_count, favoriteSongs.size),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White
                        )
                    }
                }
                Surface(
                    onClick = { onShuffleSongs(favoriteSongs, favoritesSource) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = stringResource(R.string.action_shuffle),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }
        itemsIndexed(favoriteSongs, key = { _, song -> song.id }) { index, song ->
            SongListItem(
                song = song,
                isActive = playbackState.currentSong?.id == song.id,
                isPlaying = playbackState.isPlaying,
                onClick = { onPlaySongs(favoriteSongs, index, favoritesSource) },
                onLongClick = { onOpenSongOptions(song) },
                onMoreClick = { onOpenSongOptions(song) }
            )
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    playlists: List<PlaylistWithSongs>,
    favoriteSongs: List<Song>,
    onCreatePlaylist: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    onPlayPlaylist: (PlaylistWithSongs) -> Unit,
    onRenamePlaylist: (PlaylistWithSongs) -> Unit,
    onDeletePlaylist: (PlaylistWithSongs) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("playlists_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "create_playlist_card") {
            Surface(
                onClick = onCreatePlaylist,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                        RoundedCornerShape(16.dp)
                    )
                    .testTag("create_playlist_button")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primary),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.action_create_playlist),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.library_create_playlist_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item(key = "favorites_shortcut") {
            Surface(
                onClick = onOpenFavorites,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(
                                    listOf(FavoriteHeartRed, MaterialTheme.colorScheme.primary)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.home_favorite_songs),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.library_saved_tracks_count, favoriteSongs.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (playlists.isEmpty()) {
            item(key = "no_playlists_hint") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.library_no_playlists_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                PlaylistRowCard(
                    playlist = playlist,
                    onClick = { onOpenPlaylist(playlist.id) },
                    onPlay = { onPlayPlaylist(playlist) },
                    onRename = { onRenamePlaylist(playlist) },
                    onDelete = { onDeletePlaylist(playlist) }
                )
            }
        }
    }
}

@Composable
private fun PlaylistRowCard(
    playlist: PlaylistWithSongs,
    onClick: () -> Unit,
    onPlay: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("playlist_card_${playlist.id}")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtwork(
                artworkUri = playlist.artworkModel,
                contentDescription = playlist.name,
                modifier = Modifier.size(54.dp),
                shape = RoundedCornerShape(12.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.count_tracks_duration,
                        playlist.songCount,
                        formatDuration(playlist.totalDurationMs)
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (playlist.songCount > 0) {
                IconButton(
                    onClick = onPlay,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    if (playlist.songCount > 0) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_play_playlist)) },
                            onClick = {
                                menuExpanded = false
                                onPlay()
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename_playlist)) },
                        onClick = {
                            menuExpanded = false
                            onRename()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete_playlist)) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun FoldersTabContent(
    folders: List<FolderGroup>,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onPlayFolder: (FolderGroup) -> Unit
) {
    if (folders.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.library_no_folders_title),
            description = stringResource(R.string.library_no_folders_desc),
            actionLabel = stringResource(R.string.action_rescan_music),
            isScanning = isScanning,
            onAction = onRescan
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("folders_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(folders, key = { it.folderPath }) { folder ->
            Surface(
                onClick = { onOpenFolder(folder.folderPath) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = folder.folderName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.count_tracks_path, folder.songCount, folder.folderPath),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { onPlayFolder(folder) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PlayArrow,
                            contentDescription = stringResource(R.string.cd_play),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistsTabContent(
    artists: List<ArtistGroup>,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onOpenArtist: (String) -> Unit
) {
    if (artists.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.library_no_artists_title),
            description = stringResource(R.string.library_no_artists_desc),
            actionLabel = stringResource(R.string.action_rescan_music),
            isScanning = isScanning,
            onAction = onRescan
        )
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("artists_list"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(artists, key = { it.name }) { artist ->
            Surface(
                onClick = { onOpenArtist(artist.name) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AlbumArtwork(
                        artworkUri = artist.artworkUri,
                        contentDescription = artist.name,
                        modifier = Modifier.size(54.dp),
                        shape = CircleShape
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.count_songs_albums, artist.songCount, artist.albumCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumsTabContent(
    albums: List<AlbumGroup>,
    isScanning: Boolean,
    onRescan: () -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onPlayAlbum: (AlbumGroup) -> Unit
) {
    if (albums.isEmpty()) {
        EmptyLibraryState(
            title = stringResource(R.string.library_no_albums_title),
            description = stringResource(R.string.library_no_albums_desc),
            actionLabel = stringResource(R.string.action_rescan_music),
            isScanning = isScanning,
            onAction = onRescan
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier
                .fillMaxSize()
                .testTag("albums_grid"),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            items(albums, key = { "${it.albumId}_${it.name}" }) { album ->
                Surface(
                    onClick = { onOpenAlbum(album) },
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            AlbumArtwork(
                                artworkUri = album.artworkUri,
                                contentDescription = album.name,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                                    .clickable { onPlayAlbum(album) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.cd_play),
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = album.name,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.count_artist_tracks, album.artist, album.songCount),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
