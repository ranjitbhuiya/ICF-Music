package com.example

import android.app.Application
import com.example.data.MusicRepository
import com.example.data.local.AppPreferencesStore
import com.example.data.local.IcfMusicDatabase
import com.example.data.scanner.LocalMusicScanner
import com.example.playback.MusicPlayerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class IcfMusicApplication : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: IcfMusicDatabase
        private set

    lateinit var preferencesStore: AppPreferencesStore
        private set

    lateinit var repository: MusicRepository
        private set

    lateinit var playerController: MusicPlayerController
        private set

    override fun onCreate() {
        super.onCreate()
        database = IcfMusicDatabase.getInstance(this)
        preferencesStore = AppPreferencesStore(this)
        val scanner = LocalMusicScanner(this)

        repository = MusicRepository(
            scanner = scanner,
            favoriteDao = database.favoriteDao(),
            playlistDao = database.playlistDao(),
            playHistoryDao = database.playHistoryDao(),
            preferencesStore = preferencesStore
        )

        playerController = MusicPlayerController(
            context = this,
            onTrackStarted = { songId ->
                appScope.launch { repository.recordSongPlayed(songId) }
            },
            onPersistPlaybackState = { songId, positionMs, shuffleEnabled, repeatMode, queueIds ->
                appScope.launch {
                    repository.savePlaybackState(
                        songId = songId,
                        positionMs = positionMs,
                        shuffleEnabled = shuffleEnabled,
                        repeatMode = repeatMode,
                        queueSongIds = queueIds
                    )
                }
            }
        )
    }
}
