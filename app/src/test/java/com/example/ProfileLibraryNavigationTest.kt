package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MusicRepository
import com.example.data.local.FavoriteSongEntity
import com.example.data.local.IcfMusicDatabase
import com.example.data.local.PlaylistArtworkStorageManager
import com.example.data.local.PlaylistEntity
import com.example.model.AppPreferences
import com.example.model.FolderGroup
import com.example.model.PlaybackUiState
import com.example.model.PlaylistWithSongs
import com.example.model.Song
import com.example.model.SortOption
import com.example.ui.screens.MyFavoritesScreen
import com.example.ui.screens.MyPlaylistsScreen
import com.example.ui.screens.MySongsScreen
import com.example.ui.screens.ProfileScreen
import com.example.ui.theme.IcfMusicTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ProfileLibraryNavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleSongs(): List<Song> = listOf(
        Song(
            id = 101L,
            title = "Midnight Echo",
            artist = "Aarav Sen",
            album = "Neon Nights",
            albumId = 1L,
            durationMs = 215_000L,
            contentUri = Uri.parse("content://media/external/audio/media/101"),
            albumArtUri = Uri.parse("content://media/external/audio/albumart/1"),
            filePath = "/storage/emulated/0/Music/midnight_echo.mp3",
            folderName = "Music",
            folderPath = "/storage/emulated/0/Music",
            fileSizeBytes = 4_200_000L,
            dateAddedSec = 1_700_000_300L,
            mimeType = "audio/mpeg",
            displayName = "midnight_echo.mp3",
            genre = "Lo-Fi"
        ),
        Song(
            id = 102L,
            title = "Sunrise Groove",
            artist = "Maya Kapoor",
            album = "Morning Dew",
            albumId = 2L,
            durationMs = 150_000L,
            contentUri = Uri.parse("content://media/external/audio/media/102"),
            albumArtUri = Uri.parse("content://media/external/audio/albumart/2"),
            filePath = "/storage/emulated/0/Download/sunrise_groove.flac",
            folderName = "Download",
            folderPath = "/storage/emulated/0/Download",
            fileSizeBytes = 12_800_000L,
            dateAddedSec = 1_700_000_200L,
            mimeType = "audio/flac",
            displayName = "sunrise_groove.flac",
            genre = "Electronic"
        ),
        Song(
            id = 103L,
            title = "Acoustic Rain",
            artist = "Kabir Verma",
            album = "Monsoon Tales",
            albumId = 3L,
            durationMs = 245_000L,
            contentUri = Uri.parse("content://media/external/audio/media/103"),
            albumArtUri = Uri.parse("content://media/external/audio/albumart/3"),
            filePath = "/storage/emulated/0/Music/acoustic_rain.mp3",
            folderName = "Music",
            folderPath = "/storage/emulated/0/Music",
            fileSizeBytes = 5_100_000L,
            dateAddedSec = 1_700_000_100L,
            mimeType = "audio/mpeg",
            displayName = "acoustic_rain.mp3",
            genre = "Acoustic"
        )
    )

    @Test
    fun profileScreenStatCardsAreClickableAndTriggerNavigation() {
        var openedSongs = false
        var openedFavorites = false
        var openedPlaylists = false
        var openedPlayed = false

        composeRule.setContent {
            IcfMusicTheme {
                ProfileScreen(
                    preferences = AppPreferences(listenerName = "SHAMA"),
                    playbackState = PlaybackUiState(),
                    hasAudioPermission = true,
                    isScanning = false,
                    totalSongsCount = 651,
                    favoritesCount = 14,
                    playlistsCount = 5,
                    recentHistoryCount = 23,
                    onUpdateListenerName = {},
                    onOpenPhotoViewer = {},
                    onOpenPhotoCropper = {},
                    onRemoveProfilePhoto = {},
                    onProfileMessage = {},
                    onToggleDarkMode = {},
                    onSelectThemeMode = {},
                    onSelectAccent = {},
                    onToggleAutoScan = {},
                    onRescanMusic = {},
                    onRequestOrOpenPermissions = {},
                    onSelectDefaultSort = {},
                    onToggleShuffle = {},
                    onCycleRepeat = {},
                    onOpenRecentHistory = { openedPlayed = true },
                    onClearPlayHistory = {},
                    onOpenQuickShare = {},
                    onOpenMySongs = { openedSongs = true },
                    onOpenMyFavorites = { openedFavorites = true },
                    onOpenMyPlaylists = { openedPlaylists = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("SHAMA").assertIsDisplayed()
        composeRule.onNodeWithText("651").assertIsDisplayed()
        composeRule.onNodeWithText("14").assertIsDisplayed()
        composeRule.onNodeWithText("5").assertIsDisplayed()
        composeRule.onNodeWithText("23").assertIsDisplayed()

        composeRule.onNodeWithTag("profile_stat_songs").performClick()
        composeRule.onNodeWithTag("profile_stat_favorites").performClick()
        composeRule.onNodeWithTag("profile_stat_playlists").performClick()
        composeRule.onNodeWithTag("profile_stat_played").performClick()
        composeRule.waitForIdle()

        assertTrue(openedSongs)
        assertTrue(openedFavorites)
        assertTrue(openedPlaylists)
        assertTrue(openedPlayed)
    }

    @Test
    fun mySongsScreenDisplaysSongsSupportsSearchFilterAndPlayback() {
        val songs = sampleSongs()
        val folders = MusicRepository.groupByFolders(songs)
        var playedTitle: String? = null
        var backClicked = false

        composeRule.setContent {
            IcfMusicTheme {
                MySongsScreen(
                    songs = songs,
                    favoriteIds = setOf(101L),
                    folders = folders,
                    historyTimestamps = emptyMap(),
                    playbackState = PlaybackUiState(),
                    hasAudioPermission = true,
                    showPermissionSettingsFallback = false,
                    isScanning = false,
                    initialSortOption = SortOption.TITLE_ASC,
                    onBack = { backClicked = true },
                    onRequestPermission = {},
                    onOpenAppSettings = {},
                    onRescan = {},
                    onPlaySongs = { list, index, _ -> playedTitle = list[index].title },
                    onShuffleSongs = { _, _ -> },
                    onOpenSongOptions = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_songs_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("My Songs").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("3").assertIsDisplayed()
        composeRule.onNodeWithText("Acoustic Rain").assertIsDisplayed()
        composeRule.onNodeWithText("Midnight Echo").assertIsDisplayed()
        composeRule.onNodeWithTag("my_songs_list").performScrollToNode(hasText("Sunrise Groove"))
        composeRule.onNodeWithText("Sunrise Groove").assertIsDisplayed()

        // Filter to Downloads only -> only Sunrise Groove should remain
        composeRule.onNodeWithTag("my_songs_filter_downloads").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sunrise Groove").assertIsDisplayed()
        composeRule.onAllNodesWithTag("my_songs_item_101").assertCountEquals(0)

        // Reset to All and search for "Kabir"
        composeRule.onNodeWithTag("my_songs_filter_all").performClick()
        composeRule.onNodeWithTag("my_songs_search_input").performTextInput("Kabir")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Acoustic Rain").assertIsDisplayed()
        composeRule.onAllNodesWithTag("my_songs_item_102").assertCountEquals(0)

        // Tap matched song to play
        composeRule.onNodeWithTag("my_songs_item_103").performClick()
        composeRule.waitForIdle()
        assertEquals("Acoustic Rain", playedTitle)

        // Back button works
        composeRule.onNodeWithTag("detail_back_button").performClick()
        composeRule.waitForIdle()
        assertTrue(backClicked)
    }

    @Test
    fun mySongsScreenShowsAttractiveEmptyStateWhenNoLocalAudioExists() {
        var rescanned = false
        composeRule.setContent {
            IcfMusicTheme {
                MySongsScreen(
                    songs = emptyList(),
                    favoriteIds = emptySet(),
                    folders = emptyList(),
                    historyTimestamps = emptyMap(),
                    playbackState = PlaybackUiState(),
                    hasAudioPermission = true,
                    showPermissionSettingsFallback = false,
                    isScanning = false,
                    initialSortOption = SortOption.TITLE_ASC,
                    onBack = {},
                    onRequestPermission = {},
                    onOpenAppSettings = {},
                    onRescan = { rescanned = true },
                    onPlaySongs = { _, _, _ -> },
                    onShuffleSongs = { _, _ -> },
                    onOpenSongOptions = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_songs_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_state_action_button").performClick()
        composeRule.waitForIdle()
        assertTrue(rescanned)
    }

    @Test
    fun myFavoritesScreenSupportsPlaySearchAndRemovingFavorite() {
        val songs = sampleSongs().take(2)
        var playedTitle: String? = null
        var removedSongId: Long? = null

        composeRule.setContent {
            IcfMusicTheme {
                MyFavoritesScreen(
                    favoriteSongs = songs,
                    playbackState = PlaybackUiState(),
                    onBack = {},
                    onPlaySongs = { list, index, _ -> playedTitle = list[index].title },
                    onShuffleSongs = { _, _ -> },
                    onRemoveFavorite = { removedSongId = it.id },
                    onOpenSongOptions = {},
                    onBrowseMySongs = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_favorites_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("My Favorites").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("2").assertIsDisplayed()

        // Search inside favorites
        composeRule.onNodeWithTag("my_favorites_search_input").performTextInput("Midnight")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Midnight Echo").assertIsDisplayed()
        composeRule.onAllNodesWithTag("my_favorites_item_102").assertCountEquals(0)

        // Play song directly
        composeRule.onNodeWithTag("my_favorites_item_101").performClick()
        composeRule.waitForIdle()
        assertEquals("Midnight Echo", playedTitle)

        // Remove from favorites
        composeRule.onNodeWithTag("favorite_remove_101").performClick()
        composeRule.waitForIdle()
        assertEquals(101L, removedSongId)
    }

    @Test
    fun myFavoritesScreenShowsEmptyStateAndBrowseAction() {
        var browsedSongs = false
        composeRule.setContent {
            IcfMusicTheme {
                MyFavoritesScreen(
                    favoriteSongs = emptyList(),
                    playbackState = PlaybackUiState(),
                    onBack = {},
                    onPlaySongs = { _, _, _ -> },
                    onShuffleSongs = { _, _ -> },
                    onRemoveFavorite = {},
                    onOpenSongOptions = {},
                    onBrowseMySongs = { browsedSongs = true }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_favorites_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_state_action_button").performClick()
        composeRule.waitForIdle()
        assertTrue(browsedSongs)
    }

    @Test
    fun myPlaylistsScreenSupportsCreateOpenPlayAndSearch() {
        val songs = sampleSongs()
        val playlists = listOf(
            PlaylistWithSongs(
                id = 10L,
                name = "Late Night Drive",
                createdAt = 1000L,
                updatedAt = 2000L,
                songs = songs
            ),
            PlaylistWithSongs(
                id = 20L,
                name = "Workout Beats",
                createdAt = 1000L,
                updatedAt = 1500L,
                songs = emptyList()
            )
        )

        var createdClicked = false
        var openedPlaylistId: Long? = null
        var playedPlaylistName: String? = null

        composeRule.setContent {
            IcfMusicTheme {
                MyPlaylistsScreen(
                    playlists = playlists,
                    onBack = {},
                    onCreatePlaylist = { createdClicked = true },
                    onOpenPlaylist = { openedPlaylistId = it },
                    onPlayPlaylist = { playedPlaylistName = it.name },
                    onAddSongsToPlaylist = {},
                    onRenamePlaylist = {},
                    onDeletePlaylist = {},
                    onPickCustomArtwork = { _, _ -> },
                    onRemoveCustomArtwork = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_playlists_screen").assertIsDisplayed()
        composeRule.onAllNodesWithText("My Playlists").onFirst().assertIsDisplayed()
        composeRule.onNodeWithText("Late Night Drive").assertIsDisplayed()
        composeRule.onNodeWithTag("my_playlists_list").performScrollToNode(hasText("Workout Beats"))
        composeRule.onNodeWithText("Workout Beats").assertIsDisplayed()

        // Tap create new playlist
        composeRule.onNodeWithTag("my_playlists_create_button").performClick()
        composeRule.waitForIdle()
        assertTrue(createdClicked)

        // Tap direct play on Late Night Drive
        composeRule.onNodeWithTag("my_playlist_play_10").performClick()
        composeRule.waitForIdle()
        assertEquals("Late Night Drive", playedPlaylistName)

        // Search playlists
        composeRule.onNodeWithTag("my_playlists_search_input").performTextInput("Workout")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Workout Beats").assertIsDisplayed()
        composeRule.onAllNodesWithTag("my_playlist_card_10").assertCountEquals(0)

        // Open matched playlist
        composeRule.onNodeWithTag("my_playlist_card_20").performClick()
        composeRule.waitForIdle()
        assertEquals(20L, openedPlaylistId)
    }

    @Test
    fun myPlaylistsScreenShowsEmptyStateWithCreateAction() {
        var created = false
        composeRule.setContent {
            IcfMusicTheme {
                MyPlaylistsScreen(
                    playlists = emptyList(),
                    onBack = {},
                    onCreatePlaylist = { created = true },
                    onOpenPlaylist = {},
                    onPlayPlaylist = {},
                    onAddSongsToPlaylist = {},
                    onRenamePlaylist = {},
                    onDeletePlaylist = {},
                    onPickCustomArtwork = { _, _ -> },
                    onRemoveCustomArtwork = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("my_playlists_empty_state").assertIsDisplayed()
        composeRule.onNodeWithTag("empty_state_action_button").performClick()
        composeRule.waitForIdle()
        assertTrue(created)
    }

    @Test
    fun roomPersistsFavoritesPlaylistsAndCustomArtworkLocally() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, IcfMusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            // Favorites persistence
            val favDao = db.favoriteDao()
            favDao.addFavorite(FavoriteSongEntity(songId = 101L))
            favDao.addFavorite(FavoriteSongEntity(songId = 102L))
            assertEquals(setOf(101L, 102L), favDao.observeFavoriteIds().first().toSet())
            favDao.removeFavorite(101L)
            assertEquals(listOf(102L), favDao.observeFavoriteIds().first())

            // Playlist + custom artwork persistence
            val playlistDao = db.playlistDao()
            val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = "Road Trip"))
            playlistDao.addSongsToPlaylist(playlistId, listOf(101L, 103L))
            assertEquals(2, playlistDao.getPlaylistSongs(playlistId).size)

            val bitmap = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.MAGENTA)
            }
            val coverPath1 = PlaylistArtworkStorageManager.saveBitmapAsCover(context, playlistId, bitmap)
            assertNotNull(coverPath1)
            assertTrue(PlaylistArtworkStorageManager.isValidExistingCover(coverPath1))

            playlistDao.updatePlaylistArtwork(playlistId, coverPath1)
            assertEquals(coverPath1, playlistDao.getPlaylistById(playlistId)?.customArtworkPath)

            // Replace cover deletes old file
            val coverPath2 = PlaylistArtworkStorageManager.saveBitmapAsCover(
                context = context,
                playlistId = playlistId,
                sourceBitmap = bitmap,
                previousPath = coverPath1
            )
            assertNotNull(coverPath2)
            assertFalse(File(coverPath1!!).exists())
            assertTrue(File(coverPath2!!).exists())

            playlistDao.updatePlaylistArtwork(playlistId, coverPath2)
            playlistDao.renamePlaylist(playlistId, "Highway Classics")
            val updated = playlistDao.getPlaylistById(playlistId)
            assertEquals("Highway Classics", updated?.name)
            assertEquals(coverPath2, updated?.customArtworkPath)

            // Model artworkModel resolves custom File
            val model = PlaylistWithSongs(
                id = playlistId,
                name = updated!!.name,
                createdAt = updated.createdAt,
                updatedAt = updated.updatedAt,
                songs = emptyList(),
                customArtworkPath = updated.customArtworkPath
            )
            assertTrue(model.hasCustomArtwork)
            assertEquals(File(coverPath2), model.artworkModel)

            // Remove custom cover & delete playlist
            PlaylistArtworkStorageManager.deleteCoverFile(context, coverPath2)
            assertFalse(File(coverPath2).exists())
            playlistDao.deletePlaylist(playlistId)
            assertNull(playlistDao.getPlaylistById(playlistId))
            bitmap.recycle()
        } finally {
            db.close()
        }
    }
}
