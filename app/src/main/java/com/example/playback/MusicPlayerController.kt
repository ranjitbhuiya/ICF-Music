package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.media.AudioManager
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.model.PlaybackUiState
import com.example.model.RepeatMode
import com.example.model.Song
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicPlayerController(
    private val context: Context,
    private val onTrackStarted: (Long) -> Unit,
    private val onPersistPlaybackState: (
        songId: Long,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        queueIds: List<Long>
    ) -> Unit
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var progressJob: Job? = null

    private var currentQueue: MutableList<Song> = mutableListOf()
    private var lastRecordedSongId: Long = -1L
    private var pendingRestoreAction: (() -> Unit)? = null

    private val _uiState = MutableStateFlow(PlaybackUiState())
    val uiState: StateFlow<PlaybackUiState> = _uiState.asStateFlow()

    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromPlayer()
            if (isPlaying) {
                startProgressUpdates()
                recordActiveSongIfNeeded()
            } else {
                stopProgressUpdates()
                persistCurrentState()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            syncFromPlayer()
            recordActiveSongIfNeeded()
            persistCurrentState()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromPlayer()
            if (playbackState == Player.STATE_ENDED) {
                persistCurrentState()
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromPlayer()
            persistCurrentState()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromPlayer()
            persistCurrentState()
        }

        override fun onPlayerError(error: PlaybackException) {
            val controller = mediaController ?: return
            val failedTitle = _uiState.value.currentSong?.title ?: "Audio file"
            _uiState.update {
                it.copy(
                    isPlaying = false,
                    playbackError = "Unable to play \"$failedTitle\" — file may have been moved or deleted."
                )
            }
            if (controller.hasNextMediaItem()) {
                controller.seekToNextMediaItem()
                controller.prepare()
                controller.play()
            } else {
                controller.pause()
                syncFromPlayer()
            }
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val future = runCatching {
            val sessionToken = SessionToken(
                context,
                ComponentName(context, IcfMusicPlaybackService::class.java)
            )
            MediaController.Builder(context, sessionToken).buildAsync()
        }.getOrNull() ?: return
        controllerFuture = future
        future.addListener(
            {
                try {
                    val controller = future.get()
                    mediaController = controller
                    controller.addListener(playerListener)
                    _uiState.update { it.copy(isConnected = true) }
                    pendingRestoreAction?.let { action ->
                        pendingRestoreAction = null
                        runCatching { action.invoke() }
                    }
                    syncFromPlayer()
                    if (controller.isPlaying) {
                        startProgressUpdates()
                    }
                } catch (_: Exception) {
                    if (controllerFuture === future) {
                        controllerFuture = null
                    }
                    mediaController = null
                    _uiState.update { it.copy(isConnected = false) }
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    fun playSongs(
        songs: List<Song>,
        startIndex: Int,
        sourceLabel: String,
        shuffle: Boolean? = null
    ) {
        if (songs.isEmpty()) return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)
        val action: () -> Unit = {
            val controller = mediaController
            if (controller != null) {
                currentQueue = songs.toMutableList()
                val mediaItems = songs.map { it.toMediaItem() }
                if (shuffle != null) {
                    controller.shuffleModeEnabled = shuffle
                }
                controller.setMediaItems(mediaItems, safeIndex, 0L)
                controller.prepare()
                controller.play()
                _uiState.update {
                    it.copy(
                        queue = currentQueue.toList(),
                        sourceLabel = sourceLabel,
                        playbackError = null
                    )
                }
                syncFromPlayer()
                recordActiveSongIfNeeded()
                persistCurrentState()
            }
        }

        if (mediaController != null) {
            action()
        } else {
            pendingRestoreAction = action
            connect()
        }
    }

    fun restoreSessionIfIdle(
        availableSongs: List<Song>,
        lastSongId: Long,
        lastPositionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: RepeatMode,
        savedQueueIds: List<Long>
    ) {
        if (availableSongs.isEmpty() || lastSongId <= 0L) return
        val songsById = availableSongs.associateBy { it.id }
        val restoredQueue = savedQueueIds.mapNotNull { songsById[it] }
            .ifEmpty { listOfNotNull(songsById[lastSongId]) }
        if (restoredQueue.isEmpty()) return
        val startIndex = restoredQueue.indexOfFirst { it.id == lastSongId }.coerceAtLeast(0)

        val restoreBlock: () -> Unit = {
            val controller = mediaController
            if (controller != null && controller.mediaItemCount == 0 && currentQueue.isEmpty()) {
                currentQueue = restoredQueue.toMutableList()
                controller.shuffleModeEnabled = shuffleEnabled
                controller.repeatMode = repeatMode.toPlayerRepeatMode()
                controller.setMediaItems(
                    restoredQueue.map { it.toMediaItem() },
                    startIndex,
                    lastPositionMs.coerceAtLeast(0L)
                )
                controller.prepare()
                controller.pause()
                _uiState.update {
                    it.copy(
                        queue = currentQueue.toList(),
                        sourceLabel = "Last Session"
                    )
                }
                syncFromPlayer()
            }
        }

        if (mediaController != null) {
            restoreBlock()
        } else {
            pendingRestoreAction = restoreBlock
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) return
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            if (controller.playbackState == Player.STATE_IDLE) {
                controller.prepare()
            }
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val safePos = positionMs.coerceAtLeast(0L)
        controller.seekTo(safePos)
        _uiState.update { it.copy(positionMs = safePos) }
        persistCurrentState()
    }

    fun skipNext() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekToDefaultPosition(0)
        }
        controller.prepare()
        controller.play()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) return
        if (controller.currentPosition > 3500L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekToDefaultPosition(controller.mediaItemCount - 1)
        }
        controller.prepare()
        controller.play()
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        syncFromPlayer()
        persistCurrentState()
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val nextMode = _uiState.value.repeatMode.next()
        controller.repeatMode = nextMode.toPlayerRepeatMode()
        syncFromPlayer()
        persistCurrentState()
    }

    fun playNext(song: Song): Boolean {
        val controller = mediaController ?: return false
        if (currentQueue.isEmpty() || controller.mediaItemCount == 0) {
            playSongs(listOf(song), 0, "Up Next")
            return true
        }
        return runCatching {
            val maxIndex = minOf(currentQueue.size, controller.mediaItemCount)
            val insertIndex = (controller.currentMediaItemIndex + 1).coerceIn(0, maxIndex)
            currentQueue.add(insertIndex, song)
            controller.addMediaItem(insertIndex, song.toMediaItem())
            _uiState.update { it.copy(queue = currentQueue.toList()) }
            persistCurrentState()
            true
        }.getOrDefault(false)
    }

    fun addToQueue(song: Song): Boolean {
        val controller = mediaController ?: return false
        if (currentQueue.isEmpty() || controller.mediaItemCount == 0) {
            playSongs(listOf(song), 0, "Queue")
            return true
        }
        return runCatching {
            currentQueue.add(song)
            controller.addMediaItem(song.toMediaItem())
            _uiState.update { it.copy(queue = currentQueue.toList()) }
            persistCurrentState()
            true
        }.getOrDefault(false)
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index !in 0 until controller.mediaItemCount) return
        runCatching {
            controller.seekToDefaultPosition(index)
            controller.prepare()
            controller.play()
            syncFromPlayer()
        }
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (index !in currentQueue.indices || index >= controller.mediaItemCount) return
        runCatching {
            currentQueue.removeAt(index)
            controller.removeMediaItem(index)
            _uiState.update { it.copy(queue = currentQueue.toList()) }
            syncFromPlayer()
            persistCurrentState()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        val maxSize = minOf(currentQueue.size, controller.mediaItemCount)
        if (fromIndex !in 0 until maxSize || toIndex !in 0 until maxSize || fromIndex == toIndex) {
            return
        }
        runCatching {
            val item = currentQueue.removeAt(fromIndex)
            currentQueue.add(toIndex, item)
            controller.moveMediaItem(fromIndex, toIndex)
            _uiState.update { it.copy(queue = currentQueue.toList()) }
            syncFromPlayer()
            persistCurrentState()
        }
    }

    fun clearError() {
        _uiState.update { it.copy(playbackError = null) }
    }

    fun getMusicVolumeFraction(): Float {
        val am = audioManager ?: return 0.7f
        return runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val current = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            (current.toFloat() / max.toFloat()).coerceIn(0f, 1f)
        }.getOrDefault(0.7f)
    }

    fun setMusicVolumeFraction(fraction: Float) {
        val am = audioManager ?: return
        runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = (fraction.coerceIn(0f, 1f) * max).toInt()
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        }
    }

    fun release() {
        stopProgressUpdates()
        persistCurrentState()
        runCatching { mediaController?.removeListener(playerListener) }
        runCatching { controllerFuture?.let { MediaController.releaseFuture(it) } }
        controllerFuture = null
        mediaController = null
    }

    private fun startProgressUpdates() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L }
                        ?: _uiState.value.currentSong?.durationMs
                        ?: 0L
                    _uiState.update { it.copy(positionMs = pos, durationMs = dur) }
                }
                delay(450L)
            }
        }
    }

    private fun stopProgressUpdates() {
        progressJob?.cancel()
        progressJob = null
    }

    private fun syncFromPlayer() {
        val controller = mediaController ?: return
        runCatching {
            val idx = controller.currentMediaItemIndex
            val activeSong = currentQueue.getOrNull(idx)
            val duration = controller.duration.takeIf { it > 0L } ?: activeSong?.durationMs ?: 0L
            val position = controller.currentPosition.coerceAtLeast(0L)
            _uiState.update {
                it.copy(
                    currentSong = activeSong,
                    queue = currentQueue.toList(),
                    currentQueueIndex = if (activeSong != null) idx else -1,
                    isPlaying = controller.isPlaying,
                    positionMs = position,
                    durationMs = duration,
                    shuffleEnabled = controller.shuffleModeEnabled,
                    repeatMode = controller.repeatMode.toDomainRepeatMode()
                )
            }
        }
    }

    private fun recordActiveSongIfNeeded() {
        val activeSong = _uiState.value.currentSong ?: return
        if (activeSong.id != lastRecordedSongId && _uiState.value.isPlaying) {
            lastRecordedSongId = activeSong.id
            onTrackStarted(activeSong.id)
        }
    }

    private fun persistCurrentState() {
        val state = _uiState.value
        val activeSong = state.currentSong ?: return
        onPersistPlaybackState(
            activeSong.id,
            state.positionMs,
            state.shuffleEnabled,
            state.repeatMode,
            state.queue.map { it.id }
        )
    }

    private fun Song.toMediaItem(): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(albumArtUri)
            .build()
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(contentUri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun RepeatMode.toPlayerRepeatMode(): Int = when (this) {
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
    }

    private fun Int.toDomainRepeatMode(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }
}
