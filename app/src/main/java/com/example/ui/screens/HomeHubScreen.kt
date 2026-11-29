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
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.model.LocalMix
import com.example.model.PlaybackUiState
import com.example.model.RecentHistoryItem
import com.example.model.Song
import com.example.ui.components.AlbumArtwork
import com.example.ui.components.AudioPermissionState
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.IcfBrandLogo
import com.example.ui.components.SongListItem
import com.example.ui.theme.FavoriteHeartRed

@Composable
fun HomeHubScreen(
    listenerName: String,
    hasAudioPermission: Boolean,
    showPermissionSettingsFallback: Boolean,
    isScanning: Boolean,
    allSongs: List<Song>,
    recentlyAddedSongs: List<Song>,
    recentHistory: List<RecentHistoryItem>,
    favoriteSongs: List<Song>,
    recommendedMixes: List<LocalMix>,
    playbackState: PlaybackUiState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSort: () -> Unit,
    onRescan: () -> Unit,
    onPlaySongs: (List<Song>, Int, String) -> Unit,
    onShuffleSongs: (List<Song>, String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenFullPlayer: () -> Unit,
    onOpenRecentHistory: () -> Unit,
    onOpenFavoritesLibrary: () -> Unit,
    onOpenSongOptions: (Song) -> Unit,
    unreadNotificationsCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .testTag("home_hub_screen")
    ) {
        HomeHubTopBar(
            listenerName = listenerName,
            isScanning = isScanning,
            unreadNotificationsCount = unreadNotificationsCount,
            onNotificationsClick = onOpenNotifications,
            onSearchClick = onOpenSearch,
            onSortClick = onOpenSort,
            onRescanClick = onRescan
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

        if (allSongs.isEmpty()) {
            EmptyLibraryState(
                title = stringResource(R.string.empty_library_title),
                description = stringResource(R.string.empty_library_description),
                actionLabel = stringResource(R.string.action_rescan_music),
                isScanning = isScanning,
                onAction = onRescan,
                modifier = Modifier.weight(1f)
            )
            return@Column
        }

        val continueSong = playbackState.currentSong ?: recentHistory.firstOrNull()?.song
        val continueSource = stringResource(R.string.home_continue_source)
        val allLocalSource = stringResource(R.string.home_all_local_music)
        val recentPlayedLabel = stringResource(R.string.tab_recently_played)
        val favoritesLabel = stringResource(R.string.tab_favorites)
        val recentlyAddedLabel = stringResource(R.string.sort_recently_added)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("home_hub_list"),
            contentPadding = PaddingValues(bottom = 20.dp)
        ) {
            // Continue Listening Hero Card
            if (continueSong != null) {
                item(key = "continue_listening") {
                    ContinueListeningCard(
                        song = continueSong,
                        isCurrentlyActive = playbackState.currentSong?.id == continueSong.id,
                        isPlaying = playbackState.isPlaying && playbackState.currentSong?.id == continueSong.id,
                        onCardClick = {
                            if (playbackState.currentSong?.id == continueSong.id) {
                                onOpenFullPlayer()
                            } else {
                                val recentSongs = recentHistory.map { it.song }.ifEmpty { listOf(continueSong) }
                                val idx = recentSongs.indexOfFirst { it.id == continueSong.id }.coerceAtLeast(0)
                                onPlaySongs(recentSongs, idx, continueSource)
                            }
                        },
                        onPlayToggleClick = {
                            if (playbackState.currentSong?.id == continueSong.id) {
                                onTogglePlayPause()
                            } else {
                                onPlaySongs(allSongs, allSongs.indexOfFirst { it.id == continueSong.id }.coerceAtLeast(0), continueSource)
                            }
                        }
                    )
                }
            }

            // Quick Actions Row
            item(key = "quick_actions") {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item(key = "qa_shuffle") {
                        QuickPillChip(
                            label = stringResource(R.string.home_shuffle_all_count, allSongs.size),
                            icon = Icons.Filled.Shuffle,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White,
                            onClick = { onShuffleSongs(allSongs, allLocalSource) },
                            modifier = Modifier.testTag("home_shuffle_all")
                        )
                    }
                    item(key = "qa_favorites") {
                        QuickPillChip(
                            label = stringResource(R.string.home_favorites_count, favoriteSongs.size),
                            icon = Icons.Filled.Favorite,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            iconTint = FavoriteHeartRed,
                            onClick = onOpenFavoritesLibrary
                        )
                    }
                    item(key = "qa_history") {
                        QuickPillChip(
                            label = stringResource(R.string.home_history_count, recentHistory.size),
                            icon = Icons.Filled.History,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            iconTint = MaterialTheme.colorScheme.primary,
                            onClick = onOpenRecentHistory
                        )
                    }
                }
            }

            // Recently Played Horizontal Shelf
            if (recentHistory.isNotEmpty()) {
                item(key = "sec_recent_played") {
                    HomeSectionHeader(
                        title = recentPlayedLabel,
                        actionLabel = stringResource(R.string.action_see_all),
                        onAction = onOpenRecentHistory
                    )
                    val recentSongs = recentHistory.map { it.song }
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(recentSongs.take(12), key = { _, song -> "rp_${song.id}" }) { index, song ->
                            CompactSquareTrackCard(
                                song = song,
                                isActive = playbackState.currentSong?.id == song.id,
                                onClick = { onPlaySongs(recentSongs, index, recentPlayedLabel) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Recommended Local Mixes (100% Offline)
            if (recommendedMixes.isNotEmpty()) {
                item(key = "sec_local_mixes") {
                    HomeSectionHeader(
                        title = stringResource(R.string.home_recommended_mixes),
                        subtitle = stringResource(R.string.home_recommended_mixes_sub)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(recommendedMixes, key = { it.id }) { mix ->
                            val (mixTitle, mixSubtitle) = localizedMixLabels(mix)
                            LocalMixCard(
                                title = mixTitle,
                                subtitle = mixSubtitle,
                                artworkUri = mix.artworkUri,
                                onClick = { onPlaySongs(mix.songs, 0, mixTitle) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Favorite Songs Horizontal Shelf
            if (favoriteSongs.isNotEmpty()) {
                item(key = "sec_favorites") {
                    HomeSectionHeader(
                        title = stringResource(R.string.home_favorite_songs),
                        actionLabel = stringResource(R.string.action_play_all),
                        onAction = { onPlaySongs(favoriteSongs, 0, favoritesLabel) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(favoriteSongs.take(12), key = { _, song -> "fav_${song.id}" }) { index, song ->
                            CompactSquareTrackCard(
                                song = song,
                                isActive = playbackState.currentSong?.id == song.id,
                                onClick = { onPlaySongs(favoriteSongs, index, favoritesLabel) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                }
            }

            // Recently Added Shelf
            if (recentlyAddedSongs.isNotEmpty()) {
                item(key = "sec_recently_added") {
                    HomeSectionHeader(
                        title = recentlyAddedLabel,
                        actionLabel = stringResource(R.string.action_play_all),
                        onAction = { onPlaySongs(recentlyAddedSongs, 0, recentlyAddedLabel) }
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        itemsIndexed(recentlyAddedSongs.take(12), key = { _, song -> "ra_${song.id}" }) { index, song ->
                            CompactSquareTrackCard(
                                song = song,
                                isActive = playbackState.currentSong?.id == song.id,
                                onClick = { onPlaySongs(recentlyAddedSongs, index, recentlyAddedLabel) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }

            // All Local Music Section
            item(key = "sec_all_local_header") {
                HomeSectionHeader(
                    title = stringResource(R.string.home_all_local_music_count, allSongs.size),
                    actionLabel = stringResource(R.string.action_play_all),
                    onAction = { onPlaySongs(allSongs, 0, allLocalSource) }
                )
            }
            itemsIndexed(allSongs, key = { _, song -> "home_all_${song.id}" }) { index, song ->
                SongListItem(
                    song = song,
                    isActive = playbackState.currentSong?.id == song.id,
                    isPlaying = playbackState.isPlaying,
                    onClick = { onPlaySongs(allSongs, index, allLocalSource) },
                    onLongClick = { onOpenSongOptions(song) },
                    onMoreClick = { onOpenSongOptions(song) }
                )
            }
        }
    }
}

@Composable
private fun HomeHubTopBar(
    listenerName: String,
    isScanning: Boolean,
    unreadNotificationsCount: Int,
    onNotificationsClick: () -> Unit,
    onSearchClick: () -> Unit,
    onSortClick: () -> Unit,
    onRescanClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            IcfBrandLogo(size = 38.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = stringResource(R.string.home_welcome_back, listenerName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = onNotificationsClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_notifications_button")
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = Icons.Filled.Notifications,
                        contentDescription = stringResource(R.string.cd_notifications),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                    if (unreadNotificationsCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
            }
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
                onClick = onRescanClick,
                enabled = !isScanning,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("home_rescan_button")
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
}

@Composable
private fun ContinueListeningCard(
    song: Song,
    isCurrentlyActive: Boolean,
    isPlaying: Boolean,
    onCardClick: () -> Unit,
    onPlayToggleClick: () -> Unit
) {
    Surface(
        onClick = onCardClick,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                        MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            )
            .border(
                1.dp,
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                RoundedCornerShape(20.dp)
            )
            .testTag("continue_listening_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumArtwork(
                artworkUri = song.albumArtUri,
                contentDescription = song.title,
                modifier = Modifier.size(64.dp),
                shape = RoundedCornerShape(14.dp),
                isCurrentlyPlaying = isPlaying
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isCurrentlyActive) {
                        stringResource(R.string.home_continue_listening)
                    } else {
                        stringResource(R.string.home_pick_up)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = song.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${song.artist} • ${song.album}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
                    .clickable(onClick = onPlayToggleClick),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun QuickPillChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconTint: Color = contentColor,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor
            )
        }
    }
}

@Composable
fun HomeSectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
fun CompactSquareTrackCard(
    song: Song,
    isActive: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.width(134.dp)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Box(modifier = Modifier.size(118.dp)) {
                AlbumArtwork(
                    artworkUri = song.albumArtUri,
                    contentDescription = song.title,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(12.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.92f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.cd_play),
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = song.title,
                style = MaterialTheme.typography.titleSmall,
                color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = song.artist,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun localizedMixLabels(mix: LocalMix): Pair<String, String> {
    return when (mix.id) {
        "mix_most_played" -> stringResource(R.string.mix_most_played_title) to
            stringResource(R.string.mix_most_played_sub, mix.songs.size)
        "mix_fresh_local" -> stringResource(R.string.mix_fresh_title) to
            stringResource(R.string.mix_fresh_sub, mix.songs.size)
        "mix_favorites" -> stringResource(R.string.mix_favorites_title) to
            stringResource(R.string.mix_favorites_sub, mix.songs.size)
        "mix_deep_listen" -> stringResource(R.string.mix_extended_title) to
            stringResource(R.string.mix_extended_sub, mix.songs.size)
        "mix_top_folder" -> {
            val folderName = mix.songs.firstOrNull()?.folderName?.takeIf { it.isNotBlank() }
                ?: mix.title.removeSuffix(" Mix")
            stringResource(R.string.mix_folder_title, folderName) to
                stringResource(R.string.mix_folder_sub, mix.songs.size)
        }
        else -> mix.title to mix.subtitle
    }
}

@Composable
private fun LocalMixCard(
    title: String,
    subtitle: String,
    artworkUri: android.net.Uri?,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .width(172.dp)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(106.dp)
            ) {
                AlbumArtwork(
                    artworkUri = artworkUri,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    shape = RoundedCornerShape(12.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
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
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
