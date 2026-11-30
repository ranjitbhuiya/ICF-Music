package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.example.data.MusicRepository
import com.example.model.FolderGroup
import com.example.model.PlaybackUiState
import com.example.model.Song
import com.example.model.SortOption
import com.example.model.formatDuration
import com.example.ui.components.AudioPermissionState
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.SongListItem
import com.example.ui.theme.JetBrainsMonoFontFamily

private enum class MySongsFilterType {
    ALL,
    FAVORITES,
    DOWNLOADS,
    LONG_TRACKS
}

@Composable
fun MySongsScreen(
    songs: List<Song>,
    favoriteIds: Set<Long>,
    folders: List<FolderGroup>,
    historyTimestamps: Map<Long, Long>,
    playbackState: PlaybackUiState,
    hasAudioPermission: Boolean,
    showPermissionSettingsFallback: Boolean,
    isScanning: Boolean,
    initialSortOption: SortOption,
    onBack: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRescan: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSort by rememberSaveable { mutableStateOf(initialSortOption) }
    var selectedFilter by rememberSaveable { mutableStateOf(MySongsFilterType.ALL) }
    var selectedFolderPath by rememberSaveable { mutableStateOf<String?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val mySongsLabel = stringResource(R.string.my_songs_title)

    val displayedSongs = remember(
        songs,
        searchQuery,
        selectedSort,
        selectedFilter,
        selectedFolderPath,
        favoriteIds,
        historyTimestamps
    ) {
        MusicRepository.filterAndSortSongs(
            songs = songs,
            query = searchQuery,
            sortOption = selectedSort,
            historyTimestamps = historyTimestamps,
            favoriteIds = favoriteIds,
            favoritesOnly = selectedFilter == MySongsFilterType.FAVORITES,
            downloadsOnly = selectedFilter == MySongsFilterType.DOWNLOADS,
            longTracksOnly = selectedFilter == MySongsFilterType.LONG_TRACKS,
            folderPathFilter = selectedFolderPath
        )
    }

    val totalDurationMs = remember(displayedSongs) {
        displayedSongs.sumOf { it.durationMs }
    }
    val hasActiveFilterOrSearch = searchQuery.isNotBlank() ||
        selectedFilter != MySongsFilterType.ALL ||
        selectedFolderPath != null

    val topFolders = remember(folders) {
        folders.sortedByDescending { it.songCount }.take(6)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("my_songs_screen")
    ) {
        DetailTopBar(
            title = mySongsLabel,
            onBack = onBack,
            actions = {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.testTag("my_songs_count_badge")
                ) {
                    Text(
                        text = "${songs.size}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("my_songs_sort_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.cd_sort),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    DropdownMenu(
                        expanded = sortMenuExpanded,
                        onDismissRequest = { sortMenuExpanded = false }
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(stringResource(option.labelRes)) },
                                trailingIcon = {
                                    if (selectedSort == option) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    selectedSort = option
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = onRescan,
                    enabled = !isScanning,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("my_songs_rescan_button")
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
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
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

        if (songs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.my_songs_empty_title),
                description = stringResource(R.string.my_songs_empty_desc),
                actionLabel = stringResource(R.string.action_rescan_music),
                isScanning = isScanning,
                onAction = onRescan,
                modifier = Modifier
                    .weight(1f)
                    .testTag("my_songs_empty_state")
            )
            return@Column
        }

        // Inline Search Input
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = {
                Text(
                    text = stringResource(R.string.my_songs_search_hint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.testTag("my_songs_clear_search")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = stringResource(R.string.cd_clear_search)
                        )
                    }
                }
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("my_songs_search_input")
        )

        // Filter Chips Row (All, Favorites, Downloads, 3m+, plus top device folders)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.testTag("my_songs_filter_row")
        ) {
            item(key = "filter_all") {
                FilterChip(
                    selected = selectedFilter == MySongsFilterType.ALL && selectedFolderPath == null,
                    onClick = {
                        selectedFilter = MySongsFilterType.ALL
                        selectedFolderPath = null
                    },
                    label = { Text(stringResource(R.string.my_songs_filter_all)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("my_songs_filter_all")
                )
            }
            item(key = "filter_favorites") {
                FilterChip(
                    selected = selectedFilter == MySongsFilterType.FAVORITES,
                    onClick = {
                        selectedFilter = if (selectedFilter == MySongsFilterType.FAVORITES) {
                            MySongsFilterType.ALL
                        } else {
                            MySongsFilterType.FAVORITES
                        }
                        selectedFolderPath = null
                    },
                    label = { Text(stringResource(R.string.my_songs_filter_favorites)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("my_songs_filter_favorites")
                )
            }
            item(key = "filter_downloads") {
                FilterChip(
                    selected = selectedFilter == MySongsFilterType.DOWNLOADS,
                    onClick = {
                        selectedFilter = if (selectedFilter == MySongsFilterType.DOWNLOADS) {
                            MySongsFilterType.ALL
                        } else {
                            MySongsFilterType.DOWNLOADS
                        }
                        selectedFolderPath = null
                    },
                    label = { Text(stringResource(R.string.my_songs_filter_downloads)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("my_songs_filter_downloads")
                )
            }
            item(key = "filter_long") {
                FilterChip(
                    selected = selectedFilter == MySongsFilterType.LONG_TRACKS,
                    onClick = {
                        selectedFilter = if (selectedFilter == MySongsFilterType.LONG_TRACKS) {
                            MySongsFilterType.ALL
                        } else {
                            MySongsFilterType.LONG_TRACKS
                        }
                        selectedFolderPath = null
                    },
                    label = { Text(stringResource(R.string.my_songs_filter_long)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("my_songs_filter_long")
                )
            }
            items(topFolders, key = { "folder_${it.folderPath}" }) { folder ->
                val isSelected = selectedFolderPath == folder.folderPath
                FilterChip(
                    selected = isSelected,
                    onClick = {
                        selectedFolderPath = if (isSelected) null else folder.folderPath
                        selectedFilter = MySongsFilterType.ALL
                    },
                    label = {
                        Text(
                            text = folder.folderName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = Color.White
                    )
                )
            }
        }

        if (displayedSongs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.my_songs_no_match_title),
                description = stringResource(R.string.my_songs_no_match_desc),
                actionLabel = stringResource(R.string.action_clear_filters),
                onAction = {
                    searchQuery = ""
                    selectedFilter = MySongsFilterType.ALL
                    selectedFolderPath = null
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("my_songs_no_match_state")
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("my_songs_list"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            item(key = "my_songs_summary_card") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f),
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                            RoundedCornerShape(20.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (hasActiveFilterOrSearch) {
                                    stringResource(
                                        R.string.my_songs_showing_count,
                                        displayedSongs.size,
                                        songs.size
                                    )
                                } else {
                                    stringResource(
                                        R.string.my_songs_total_count,
                                        songs.size,
                                        formatDuration(totalDurationMs)
                                    )
                                },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = stringResource(selectedSort.labelRes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { sortMenuExpanded = true }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaySongs(displayedSongs, 0, mySongsLabel) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("my_songs_play_all_button")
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
                                onClick = { onShuffleSongs(displayedSongs, mySongsLabel) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("my_songs_shuffle_button")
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
                }
            }

            itemsIndexed(displayedSongs, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(displayedSongs, index, mySongsLabel) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) },
                    modifier = Modifier.testTag("my_songs_item_${song.id}")
                )
            }
        }
    }
}
