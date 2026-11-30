package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AlbumGroup
import com.example.model.ArtistGroup
import com.example.model.FolderGroup
import com.example.model.GenreGroup
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithSongs
import com.example.model.RecentHistoryItem
import com.example.model.Song
import com.example.model.formatDuration
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.SongListItem

@Composable
fun PlaylistDetailScreen(
    playlist: PlaylistWithSongs?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onAddSongsClick: () -> Unit,
    onRenameClick: (PlaylistWithSongs) -> Unit,
    onDeleteClick: (PlaylistWithSongs) -> Unit,
    onMoveSong: (Long, Int, Int) -> Unit,
    onRemoveSong: (Long, Song) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    onPickCustomArtwork: (Long, Uri) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val artworkPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val currentId = playlist?.id
        if (uri != null && currentId != null) {
            onPickCustomArtwork(currentId, uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("playlist_detail_screen")
    ) {
        DetailTopBar(
            title = playlist?.name ?: stringResource(R.string.detail_playlist_fallback),
            onBack = onBack,
            actions = {
                if (playlist != null) {
                    IconButton(
                        onClick = {
                            runCatching {
                                artworkPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("playlist_change_art_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Image,
                            contentDescription = stringResource(R.string.cd_change_playlist_art),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = onAddSongsClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("playlist_add_songs_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.action_add_songs),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(
                        onClick = { onRenameClick(playlist) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = stringResource(R.string.action_rename_playlist),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = { onDeleteClick(playlist) },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = stringResource(R.string.action_delete_playlist),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        )

        if (playlist == null) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_playlist_not_found),
                description = stringResource(R.string.detail_playlist_deleted_desc)
            )
            return@Column
        }

        if (playlist.songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_playlist_empty),
                description = stringResource(R.string.detail_playlist_empty_desc, playlist.name),
                actionLabel = stringResource(R.string.action_add_songs),
                onAction = onAddSongsClick
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "playlist_hero") {
                CollectionHeroHeader(
                    artworkUri = playlist.artworkModel,
                    title = playlist.name,
                    subtitle = stringResource(
                        R.string.count_tracks_duration,
                        playlist.songCount,
                        formatDuration(playlist.totalDurationMs)
                    ),
                    onArtworkClick = {
                        runCatching {
                            artworkPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    },
                    onPlayAll = { onPlaySongs(playlist.songs, 0, playlist.name) },
                    onShuffleAll = { onShuffleSongs(playlist.songs, playlist.name) }
                )
            }
            itemsIndexed(playlist.songs, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(playlist.songs, index, playlist.name) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (index > 0) {
                                IconButton(
                                    onClick = { onMoveSong(playlist.id, index, index - 1) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ArrowUpward,
                                        contentDescription = stringResource(R.string.cd_move_up),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (index < playlist.songs.lastIndex) {
                                IconButton(
                                    onClick = { onMoveSong(playlist.id, index, index + 1) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ArrowDownward,
                                        contentDescription = stringResource(R.string.cd_move_down),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRemoveSong(playlist.id, song) },
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.cd_remove),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun FolderDetailScreen(
    folder: FolderGroup?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        DetailTopBar(
            title = folder?.folderName ?: stringResource(R.string.detail_folder_fallback),
            onBack = onBack
        )

        if (folder == null || folder.songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_folder_empty),
                description = stringResource(R.string.detail_folder_empty_desc)
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "folder_header") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = folder.folderName,
                                    style = MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = folder.folderPath,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        PlayAndShuffleButtonsRow(
                            onPlayAll = { onPlaySongs(folder.songs, 0, folder.folderName) },
                            onShuffleAll = { onShuffleSongs(folder.songs, folder.folderName) }
                        )
                    }
                }
            }
            itemsIndexed(folder.songs, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(folder.songs, index, folder.folderName) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}

@Composable
fun ArtistDetailScreen(
    artist: ArtistGroup?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        DetailTopBar(title = artist?.name ?: stringResource(R.string.detail_artist_fallback), onBack = onBack)

        if (artist == null || artist.songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_no_tracks_found),
                description = stringResource(R.string.detail_no_artist_tracks)
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "artist_hero") {
                CollectionHeroHeader(
                    artworkUri = artist.artworkUri,
                    title = artist.name,
                    subtitle = stringResource(R.string.count_songs_albums, artist.songCount, artist.albumCount),
                    circularArtwork = true,
                    onPlayAll = { onPlaySongs(artist.songs, 0, artist.name) },
                    onShuffleAll = { onShuffleSongs(artist.songs, artist.name) }
                )
            }
            itemsIndexed(artist.songs, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(artist.songs, index, artist.name) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}

@Composable
fun AlbumDetailScreen(
    album: AlbumGroup?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        DetailTopBar(title = album?.name ?: stringResource(R.string.detail_album_fallback), onBack = onBack)

        if (album == null || album.songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_album_empty),
                description = stringResource(R.string.detail_no_album_tracks)
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "album_hero") {
                CollectionHeroHeader(
                    artworkUri = album.artworkUri,
                    title = album.name,
                    subtitle = stringResource(
                        R.string.count_album_summary,
                        album.artist,
                        album.songCount,
                        formatDuration(album.totalDurationMs)
                    ),
                    onPlayAll = { onPlaySongs(album.songs, 0, album.name) },
                    onShuffleAll = { onShuffleSongs(album.songs, album.name) }
                )
            }
            itemsIndexed(album.songs, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(album.songs, index, album.name) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}

@Composable
fun GenreDetailScreen(
    genre: GenreGroup?,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        DetailTopBar(title = genre?.name ?: stringResource(R.string.detail_genre_fallback), onBack = onBack)

        if (genre == null || genre.songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_no_tracks_found),
                description = stringResource(R.string.detail_no_genre_tracks)
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            item(key = "genre_hero") {
                CollectionHeroHeader(
                    artworkUri = genre.artworkUri,
                    title = genre.name,
                    subtitle = stringResource(R.string.count_offline_tracks, genre.songCount),
                    onPlayAll = { onPlaySongs(genre.songs, 0, genre.name) },
                    onShuffleAll = { onShuffleSongs(genre.songs, genre.name) }
                )
            }
            itemsIndexed(genre.songs, key = { _, song -> "g_${song.id}" }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(genre.songs, index, genre.name) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}

@Composable
fun RecentHistoryScreen(
    historyItems: List<RecentHistoryItem>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onClearHistory: () -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
    ) {
        val recentTitle = stringResource(R.string.tab_recently_played)
        DetailTopBar(
            title = recentTitle,
            onBack = onBack,
            actions = {
                if (historyItems.isNotEmpty()) {
                    TextButton(
                        onClick = onClearHistory,
                        modifier = Modifier.testTag("history_clear_button")
                    ) {
                        Text(stringResource(R.string.action_clear), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        )

        if (historyItems.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.detail_no_history_title),
                description = stringResource(R.string.detail_no_history_desc)
            )
            return@Column
        }

        val songs = historyItems.map { it.song }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            itemsIndexed(historyItems, key = { _, item -> item.song.id }) { index, item ->
                SongListItem(
                    song = item.song,
                    isActive = playbackState.currentSong?.id == item.song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(songs, index, recentTitle) },
                    onLongClick = { onOpenSongOptions(item.song) },
                    onMoreClick = { onOpenSongOptions(item.song) }
                )
            }
        }
    }
}

@Composable
fun DetailTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("detail_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.cd_back),
                tint = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        actions()
    }
}

@Composable
private fun CollectionHeroHeader(
    artworkUri: Any?,
    title: String,
    subtitle: String,
    circularArtwork: Boolean = false,
    onArtworkClick: (() -> Unit)? = null,
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(84.dp)) {
                    AlbumArtwork(
                        artworkUri = artworkUri,
                        contentDescription = title,
                        modifier = Modifier
                            .fillMaxSize()
                            .let { mod ->
                                if (onArtworkClick != null) mod.clickable(onClick = onArtworkClick) else mod
                            },
                        shape = if (circularArtwork) CircleShape else RoundedCornerShape(16.dp)
                    )
                    if (onArtworkClick != null) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surfaceContainer, CircleShape)
                                .clickable(onClick = onArtworkClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PhotoCamera,
                                contentDescription = stringResource(R.string.cd_change_playlist_art),
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            PlayAndShuffleButtonsRow(onPlayAll = onPlayAll, onShuffleAll = onShuffleAll)
        }
    }
}

@Composable
private fun PlayAndShuffleButtonsRow(
    onPlayAll: () -> Unit,
    onShuffleAll: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onPlayAll,
            shape = CircleShape,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_play_all))
        }
        OutlinedButton(
            onClick = onShuffleAll,
            shape = CircleShape,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = Icons.Filled.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(stringResource(R.string.action_shuffle))
        }
    }
}
