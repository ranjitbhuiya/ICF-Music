package com.example.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.model.GenreGroup
import com.example.model.PlaybackUiState
import com.example.model.Song
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.AudioPermissionState
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.SongListItem

@Composable
fun ExploreOfflineScreen(
    hasAudioPermission: Boolean,
    showPermissionSettingsFallback: Boolean,
    isScanning: Boolean,
    genres: List<GenreGroup>,
    artists: List<ArtistGroup>,
    albums: List<AlbumGroup>,
    folders: List<FolderGroup>,
    recentlyAddedSongs: List<Song>,
    playbackState: PlaybackUiState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRescan: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenGenre: (String) -> Unit,
    onOpenArtist: (String) -> Unit,
    onOpenAlbum: (AlbumGroup) -> Unit,
    onOpenFolder: (String) -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("explore_offline_screen")
    ) {
        // Explore Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nav_explore),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.explore_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onOpenSearch,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("explore_search_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = stringResource(R.string.cd_search),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (!hasAudioPermission) {
            AudioPermissionState(
                showSettingsFallback = showPermissionSettingsFallback,
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenAppSettings,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        if (recentlyAddedSongs.isEmpty() && artists.isEmpty() && albums.isEmpty() && folders.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.explore_empty_title),
                description = stringResource(R.string.explore_empty_desc),
                actionLabel = stringResource(R.string.action_rescan_music),
                isScanning = isScanning,
                onAction = onRescan,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        val recentlyAddedSource = stringResource(R.string.sort_recently_added)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("explore_list"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Browse by Genre (when ID3 / MediaStore metadata is available)
            item(key = "explore_genres") {
                HomeSectionHeader(
                    title = stringResource(R.string.explore_browse_genre),
                    subtitle = if (genres.isNotEmpty()) {
                        stringResource(R.string.explore_genres_count, genres.size)
                    } else {
                        stringResource(R.string.explore_genres_auto)
                    }
                )
                if (genres.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(R.string.explore_no_genre_meta),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    val palette = listOf(
                        Color(0xFF4C1D95),
                        Color(0xFF1E3A8A),
                        Color(0xFF0F766E),
                        Color(0xFF831843),
                        Color(0xFF312E81),
                        Color(0xFF14532D)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(genres, key = { _, g -> g.name }) { idx, genre ->
                            val accent = palette[idx % palette.size]
                            Surface(
                                onClick = { onOpenGenre(genre.name) },
                                shape = RoundedCornerShape(16.dp),
                                color = Color.Transparent,
                                modifier = Modifier
                                    .width(148.dp)
                                    .height(84.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        Brush.linearGradient(
                                            listOf(accent, MaterialTheme.colorScheme.surfaceContainer)
                                        )
                                    )
                                    .border(
                                        1.dp,
                                        Color.White.copy(alpha = 0.12f),
                                        RoundedCornerShape(16.dp)
                                    )
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = genre.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.count_tracks_paren, genre.songCount),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.8f)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Discover Local Folders
            if (folders.isNotEmpty()) {
                item(key = "explore_folders") {
                    HomeSectionHeader(
                        title = stringResource(R.string.explore_discover_folders),
                        subtitle = stringResource(R.string.explore_folders_count, folders.size)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(folders, key = { it.folderPath }) { folder ->
                            Surface(
                                onClick = { onOpenFolder(folder.folderPath) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.width(168.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.folderName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = stringResource(R.string.count_songs, folder.songCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Explore Artists
            if (artists.isNotEmpty()) {
                item(key = "explore_artists") {
                    HomeSectionHeader(
                        title = stringResource(R.string.explore_artists),
                        subtitle = stringResource(R.string.explore_artists_count, artists.size)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(artists.take(18), key = { it.name }) { artist ->
                            Column(
                                modifier = Modifier
                                    .width(96.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenArtist(artist.name) }
                                    .padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                AlbumArtwork(
                                    artworkUri = artist.artworkUri,
                                    contentDescription = artist.name,
                                    modifier = Modifier.size(84.dp),
                                    shape = CircleShape
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = stringResource(R.string.count_songs, artist.songCount),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Explore Albums
            if (albums.isNotEmpty()) {
                item(key = "explore_albums") {
                    HomeSectionHeader(
                        title = stringResource(R.string.explore_albums),
                        subtitle = stringResource(R.string.explore_albums_count, albums.size)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(albums.take(18), key = { "${it.albumId}_${it.name}" }) { album ->
                            Surface(
                                onClick = { onOpenAlbum(album) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.width(142.dp)
                            ) {
                                Column(modifier = Modifier.padding(8.dp)) {
                                    Box(modifier = Modifier.size(126.dp)) {
                                        AlbumArtwork(
                                            artworkUri = album.artworkUri,
                                            contentDescription = album.name,
                                            modifier = Modifier.fillMaxSize(),
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.BottomEnd)
                                                .padding(6.dp)
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primary)
                                                .clickable {
                                                    if (album.songs.isNotEmpty()) {
                                                        onPlaySongs(album.songs, 0, album.name)
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.PlayArrow,
                                                contentDescription = stringResource(R.string.cd_play),
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = album.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = album.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Recently Added Tracks
            if (recentlyAddedSongs.isNotEmpty()) {
                item(key = "explore_recent_header") {
                    HomeSectionHeader(
                        title = stringResource(R.string.explore_recently_added_music),
                        actionLabel = stringResource(R.string.action_play_all),
                        onAction = { onPlaySongs(recentlyAddedSongs, 0, recentlyAddedSource) }
                    )
                }
                itemsIndexed(recentlyAddedSongs.take(15), key = { _, song -> "exp_ra_${song.id}" }) { index, song ->
                    SongListItem(
                        song = song,
                        isActive = playbackState.currentSong?.id == song.id,
                        isPlaying = playbackState.isPlaying,
                        onClick = { onPlaySongs(recentlyAddedSongs, index, recentlyAddedSource) },
                        onLongClick = { onOpenSongOptions(song) },
                        onMoreClick = { onOpenSongOptions(song) }
                    )
                }
            }
        }
    }
}
