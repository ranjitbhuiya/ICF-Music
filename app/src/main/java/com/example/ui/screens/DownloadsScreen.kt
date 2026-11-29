package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.FolderGroup
import com.example.model.PlaybackUiState
import com.example.model.Song
import com.example.ui.components.AudioPermissionState
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.SongListItem

@Composable
fun DownloadsScreen(
    hasAudioPermission: Boolean,
    showPermissionSettingsFallback: Boolean,
    isScanning: Boolean,
    showDownloadsFolderOnly: Boolean,
    downloadedSongs: List<Song>,
    downloadedFolders: List<FolderGroup>,
    allSongs: List<Song>,
    allFolders: List<FolderGroup>,
    playbackState: PlaybackUiState,
    onToggleScope: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRescan: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }

    val activeSongs = if (showDownloadsFolderOnly) downloadedSongs else allSongs
    val activeFolders = if (showDownloadsFolderOnly) downloadedFolders else allFolders
    val sourceLabel = if (showDownloadsFolderOnly) {
        stringResource(R.string.nav_downloads)
    } else {
        stringResource(R.string.downloads_all_offline_source)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("downloads_screen")
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (onBack != null) 6.dp else 16.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (onBack != null) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.nav_downloads),
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.downloads_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenSearch,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.cd_search),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(
                    onClick = onRescan,
                    enabled = !isScanning,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("downloads_refresh_button")
                ) {
                    if (isScanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_rescan),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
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

        // Downloads Folders vs All Offline Files Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = showDownloadsFolderOnly,
                onClick = { onToggleScope(true) },
                label = { Text(stringResource(R.string.downloads_chip_downloads, downloadedSongs.size)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.DownloadDone,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("downloads_filter_downloads")
            )
            FilterChip(
                selected = !showDownloadsFolderOnly,
                onClick = { onToggleScope(false) },
                label = { Text(stringResource(R.string.downloads_chip_all, allSongs.size)) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Folder,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier.testTag("downloads_filter_all")
            )
        }

        if (activeSongs.isEmpty()) {
            if (showDownloadsFolderOnly && allSongs.isNotEmpty()) {
                EmptyLibraryState(
                    title = stringResource(R.string.downloads_empty_folder_title),
                    description = stringResource(R.string.downloads_empty_folder_desc, allSongs.size),
                    actionLabel = stringResource(R.string.downloads_show_all_offline),
                    onAction = { onToggleScope(false) },
                    modifier = Modifier.weight(1f)
                )
            } else {
                EmptyLibraryState(
                    title = stringResource(R.string.downloads_empty_title),
                    description = stringResource(R.string.downloads_empty_desc),
                    actionLabel = stringResource(R.string.action_rescan_music),
                    isScanning = isScanning,
                    onAction = onRescan,
                    modifier = Modifier.weight(1f)
                )
            }
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("downloads_list"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Quick Play / Shuffle Header
            item(key = "downloads_controls") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { onPlaySongs(activeSongs, 0, sourceLabel) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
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
                                text = stringResource(R.string.downloads_play_all_count, activeSongs.size),
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White
                            )
                        }
                    }
                    Surface(
                        onClick = { onShuffleSongs(activeSongs, sourceLabel) },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shuffle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_shuffle),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Downloaded Music Folders Horizontal Strip
            if (activeFolders.isNotEmpty()) {
                item(key = "downloads_folders_strip") {
                    HomeSectionHeader(
                        title = if (showDownloadsFolderOnly) {
                            stringResource(R.string.downloads_folders_title)
                        } else {
                            stringResource(R.string.downloads_device_folders_title)
                        }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(activeFolders, key = { it.folderPath }) { folder ->
                            Surface(
                                onClick = { onOpenFolder(folder.folderPath) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.width(164.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Folder,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(22.dp)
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
                                            text = stringResource(R.string.count_tracks_paren, folder.songCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            item(key = "downloads_tracks_header") {
                HomeSectionHeader(
                    title = if (showDownloadsFolderOnly) {
                        stringResource(R.string.downloads_songs_title)
                    } else {
                        stringResource(R.string.downloads_offline_files_title)
                    }
                )
            }

            itemsIndexed(activeSongs, key = { _, song -> "dl_${song.id}" }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(activeSongs, index, sourceLabel) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}
