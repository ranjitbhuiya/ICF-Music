package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MusicRepository
import com.example.data.local.FavoriteSongEntity
import com.example.data.local.IcfMusicDatabase
import com.example.data.local.PlaylistEntity
import com.example.data.scanner.LocalMusicScanner
import com.example.model.BottomNavTab
import com.example.model.LibraryCategoryTab
import com.example.model.RecentHistoryItem
import com.example.model.Song
import com.example.model.SortOption
import com.example.model.formatDuration
import com.example.model.formatFileSize
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IcfMusicCoreTest {

    private lateinit var database: IcfMusicDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, IcfMusicDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun appNameAndNavigationTabsMatchSpecification() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("ICF Music", context.getString(R.string.app_name))
        assertEquals(
            listOf("Home", "Explore", "Library", "Downloads", "Profile"),
            BottomNavTab.entries.map { it.label }
        )
        assertEquals(7, LibraryCategoryTab.entries.size)
    }

    @Test
    fun scannerSupportsRequiredAudioFormats() {
        val supportedFiles = listOf(
            "track.mp3" to "audio/mpeg",
            "song.m4a" to "audio/mp4",
            "clip.aac" to "audio/aac",
            "studio.wav" to "audio/x-wav",
            "lossless.flac" to "audio/flac",
            "ambient.ogg" to "audio/ogg",
            "voice.opus" to "audio/opus",
            "classic.wma" to "audio/x-ms-wma"
        )
        supportedFiles.forEach { (name, mime) ->
            assertTrue("Expected $name to be supported", LocalMusicScanner.isSupportedAudio(name, mime, 1))
        }
        assertFalse(LocalMusicScanner.isSupportedAudio("cover.jpg", "image/jpeg", 0))
    }

    @Test
    fun favoritesAndPlaylistsAndHistoryPersistInRoom() = runTest {
        val favDao = database.favoriteDao()
        val playlistDao = database.playlistDao()
        val historyDao = database.playHistoryDao()

        favDao.addFavorite(FavoriteSongEntity(songId = 101L))
        assertTrue(favDao.isFavorite(101L))
        assertEquals(listOf(101L), favDao.observeFavoriteIds().first())
        favDao.removeFavorite(101L)
        assertFalse(favDao.isFavorite(101L))

        val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = "Road Trip"))
        playlistDao.addSongsToPlaylist(playlistId, listOf(10L, 20L, 30L))
        assertEquals(listOf(10L, 20L, 30L), playlistDao.getPlaylistSongs(playlistId).map { it.songId })

        playlistDao.reorderSongs(playlistId, listOf(30L, 10L, 20L))
        assertEquals(listOf(30L, 10L, 20L), playlistDao.getPlaylistSongs(playlistId).map { it.songId })

        playlistDao.renamePlaylist(playlistId, "Midnight Drive")
        assertEquals("Midnight Drive", playlistDao.observePlaylists().first().first().name)

        playlistDao.removeSongFromPlaylist(playlistId, 10L)
        assertEquals(listOf(30L, 20L), playlistDao.getPlaylistSongs(playlistId).map { it.songId })

        playlistDao.deletePlaylist(playlistId)
        assertTrue(playlistDao.observePlaylists().first().isEmpty())

        historyDao.recordPlay(101L, timestamp = 1000L)
        historyDao.recordPlay(101L, timestamp = 2000L)
        val history = historyDao.observeHistory().first()
        assertEquals(1, history.size)
        assertEquals(2, history.first().playCount)
        historyDao.clearAll()
        assertTrue(historyDao.observeHistory().first().isEmpty())
    }

    @Test
    fun sortGroupGenresDownloadsAndMixesWorkOffline() {
        val songs = listOf(
            sampleSong(1L, "Zeta Echo", "Nova", "Horizons", 10L, 240_000L, 100L, "Music", "/storage/emulated/0/Music", "Electronic"),
            sampleSong(2L, "Alpha Drift", "Aether", "Pulse", 20L, 180_000L, 300L, "Download", "/storage/emulated/0/Download", "Lo-Fi"),
            sampleSong(3L, "Beta Lights", "Nova", "Horizons", 10L, 320_000L, 200L, "Music", "/storage/emulated/0/Music", "Electronic")
        )

        val asc = MusicRepository.sortSongs(songs, SortOption.TITLE_ASC, emptyMap())
        assertEquals(listOf("Alpha Drift", "Beta Lights", "Zeta Echo"), asc.map { it.title })

        val desc = MusicRepository.sortSongs(songs, SortOption.TITLE_DESC, emptyMap())
        assertEquals(listOf("Zeta Echo", "Beta Lights", "Alpha Drift"), desc.map { it.title })

        val byDuration = MusicRepository.sortSongs(songs, SortOption.DURATION_DESC, emptyMap())
        assertEquals(listOf(3L, 1L, 2L), byDuration.map { it.id })

        val byRecent = MusicRepository.sortSongs(songs, SortOption.RECENTLY_PLAYED, mapOf(1L to 5000L, 2L to 9000L))
        assertEquals(listOf(2L, 1L, 3L), byRecent.map { it.id })

        val albums = MusicRepository.groupByAlbums(songs)
        val artists = MusicRepository.groupByArtists(songs)
        val folders = MusicRepository.groupByFolders(songs)
        val genres = MusicRepository.groupByGenres(songs)
        val downloads = MusicRepository.filterDownloadedSongs(songs)

        assertEquals(2, albums.size)
        assertEquals(2, artists.size)
        assertEquals(2, folders.size)
        assertEquals(2, genres.size)
        assertEquals("Electronic", genres.first().name)
        assertEquals(2, genres.first().songCount)
        assertEquals(1, downloads.size)
        assertEquals(2L, downloads.first().id)

        val mixes = MusicRepository.buildLocalMixes(
            allSongs = songs,
            favoriteSongs = listOf(songs.first()),
            recentHistory = listOf(RecentHistoryItem(songs[1], 9000L, 4)),
            folders = folders
        )
        assertTrue(mixes.isNotEmpty())
        assertTrue(mixes.any { it.id == "mix_most_played" })
        assertTrue(mixes.any { it.id == "mix_fresh_local" })

        val searchDownload = MusicRepository.searchLibrary("download", songs, artists, albums, folders)
        assertEquals(1, searchDownload.songs.size)
        assertEquals(1, searchDownload.folders.size)

        val searchGenre = MusicRepository.searchLibrary("electronic", songs, artists, albums, folders)
        assertEquals(2, searchGenre.songs.size)

        assertEquals("04:00", formatDuration(240_000L))
        assertEquals("1.00 MB", formatFileSize(1024L * 1024L))
    }

    private fun sampleSong(
        id: Long,
        title: String,
        artist: String,
        album: String,
        albumId: Long,
        durationMs: Long,
        dateAddedSec: Long,
        folderName: String,
        folderPath: String,
        genre: String = ""
    ): Song = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        albumId = albumId,
        durationMs = durationMs,
        contentUri = Uri.parse("content://media/external/audio/media/$id"),
        albumArtUri = Uri.parse("content://media/external/audio/albumart/$albumId"),
        filePath = "$folderPath/$title.mp3",
        folderName = folderName,
        folderPath = folderPath,
        fileSizeBytes = 4_200_000L,
        dateAddedSec = dateAddedSec,
        mimeType = "audio/mpeg",
        displayName = "$title.mp3",
        genre = genre
    )
}
