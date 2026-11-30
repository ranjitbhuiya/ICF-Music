package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import com.example.model.PlaybackUiState
import com.example.model.Song
import com.example.model.SortOption
import com.example.model.formatDuration
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.SongListItem
import com.example.ui.theme.FavoriteHeartRed
import com.example.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

private enum class FavoriteSortMode(@androidx.annotation.StringRes val labelRes: Int) {
    RECENTLY_FAVORITED(R.string.sort_recently_favorited),
    TITLE_ASC(R.string.sort_title_asc),
    TITLE_DESC(R.string.sort_title_desc),
    ARTIST_ASC(R.string.sort_artist),
    ALBUM_ASC(R.string.sort_album),
    DURATION_DESC(R.string.sort_duration)
}

@Composable
fun MyFavoritesScreen(
    favoriteSongs: List<Song>,
    playbackState: PlaybackUiState,
    onBack: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onRemoveFavorite: (Song) -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    onBrowseMySongs: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedSort by rememberSaveable { mutableStateOf(FavoriteSortMode.RECENTLY_FAVORITED) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    val favoritesTitle = stringResource(R.string.my_favorites_title)

    val displayedFavorites = remember(favoriteSongs, searchQuery, selectedSort) {
        val trimmed = searchQuery.trim().lowercase(Locale.US)
        val filtered = if (trimmed.isBlank()) {
            favoriteSongs
        } else {
            favoriteSongs.filter { song ->
                song.title.lowercase(Locale.US).contains(trimmed) ||
                    song.artist.lowercase(Locale.US).contains(trimmed) ||
                    song.album.lowercase(Locale.US).contains(trimmed)
            }
        }
        when (selectedSort) {
            FavoriteSortMode.RECENTLY_FAVORITED -> filtered
            FavoriteSortMode.TITLE_ASC -> MusicRepository.sortSongs(filtered, SortOption.TITLE_ASC, emptyMap())
            FavoriteSortMode.TITLE_DESC -> MusicRepository.sortSongs(filtered, SortOption.TITLE_DESC, emptyMap())
            FavoriteSortMode.ARTIST_ASC -> MusicRepository.sortSongs(filtered, SortOption.ARTIST_ASC, emptyMap())
            FavoriteSortMode.ALBUM_ASC -> MusicRepository.sortSongs(filtered, SortOption.ALBUM_ASC, emptyMap())
            FavoriteSortMode.DURATION_DESC -> MusicRepository.sortSongs(filtered, SortOption.DURATION_DESC, emptyMap())
        }
    }

    val totalDurationMs = remember(favoriteSongs) {
        favoriteSongs.sumOf { it.durationMs }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("my_favorites_screen")
    ) {
        DetailTopBar(
            title = favoritesTitle,
            onBack = onBack,
            actions = {
                Surface(
                    shape = CircleShape,
                    color = FavoriteHeartRed.copy(alpha = 0.16f),
                    modifier = Modifier.testTag("my_favorites_count_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Favorite,
                            contentDescription = null,
                            tint = FavoriteHeartRed,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${favoriteSongs.size}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("my_favorites_sort_button")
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
                        FavoriteSortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(stringResource(mode.labelRes)) },
                                trailingIcon = {
                                    if (selectedSort == mode) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                },
                                onClick = {
                                    selectedSort = mode
                                    sortMenuExpanded = false
                                }
                            )
                        }
                    }
                }
            }
        )

        if (favoriteSongs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.my_favorites_empty_title),
                description = stringResource(R.string.my_favorites_empty_desc),
                actionLabel = stringResource(R.string.my_favorites_explore_songs),
                onAction = onBrowseMySongs,
                modifier = Modifier
                    .weight(1f)
                    .testTag("my_favorites_empty_state")
            )
            return@Column
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            placeholder = {
                Text(
                    text = stringResource(R.string.my_favorites_search_hint),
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
                        modifier = Modifier.testTag("my_favorites_clear_search")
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
                .testTag("my_favorites_search_input")
        )

        if (displayedFavorites.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.my_favorites_no_match_title),
                description = stringResource(R.string.my_favorites_no_match_desc),
                actionLabel = stringResource(R.string.action_clear_filters),
                onAction = { searchQuery = "" },
                modifier = Modifier
                    .weight(1f)
                    .testTag("my_favorites_no_match_state")
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("my_favorites_list"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            item(key = "favorites_hero_card") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f),
                                    MaterialTheme.colorScheme.surfaceContainer
                                )
                            )
                        )
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(22.dp)
                        )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(FavoriteHeartRed.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = null,
                                    tint = FavoriteHeartRed,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = favoritesTitle,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(
                                        R.string.my_favorites_summary,
                                        favoriteSongs.size,
                                        formatDuration(totalDurationMs)
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onPlaySongs(displayedFavorites, 0, favoritesTitle) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("my_favorites_play_all_button")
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
                                onClick = { onShuffleSongs(displayedFavorites, favoritesTitle) },
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("my_favorites_shuffle_button")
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

            itemsIndexed(displayedFavorites, key = { _, song -> song.id }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(displayedFavorites, index, favoritesTitle) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) },
                    modifier = Modifier.testTag("my_favorites_item_${song.id}"),
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onRemoveFavorite(song) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("favorite_remove_${song.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Favorite,
                                    contentDescription = stringResource(R.string.cd_remove_from_favorites),
                                    tint = FavoriteHeartRed,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenSongOptions(song) },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("favorite_more_${song.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(R.string.cd_more_options),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                )
            }
        }
    }
}
