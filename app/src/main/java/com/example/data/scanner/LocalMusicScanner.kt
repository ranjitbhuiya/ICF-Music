package com.example.data.scanner

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class LocalMusicScanner(private val context: Context) {

    companion object {
        private val ALBUM_ART_BASE_URI: Uri = Uri.parse("content://media/external/audio/albumart")

        val SUPPORTED_EXTENSIONS: Set<String> = setOf(
            "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma"
        )

        private val SUPPORTED_MIME_KEYWORDS: List<String> = listOf(
            "mpeg", "mp3", "mp4", "m4a", "aac", "wav", "x-wav", "flac",
            "ogg", "opus", "wma", "x-ms-wma", "audio/"
        )

        fun isSupportedAudio(displayName: String, mimeType: String, isMusicFlag: Int): Boolean {
            val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
            if (ext in SUPPORTED_EXTENSIONS) return true
            val mimeLower = mimeType.lowercase(Locale.US)
            if (isMusicFlag != 0 && mimeLower.startsWith("audio/")) return true
            return SUPPORTED_MIME_KEYWORDS.any { keyword ->
                keyword != "audio/" && mimeLower.contains(keyword)
            }
        }
    }

    fun observeMediaStoreChanges(): Flow<Unit> = callbackFlow {
        val resolver: ContentResolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        try {
            resolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        } catch (_: SecurityException) {
            // Permission may not yet be granted; caller triggers manual scan once granted.
        }
        awaitClose {
            try {
                resolver.unregisterContentObserver(observer)
            } catch (_: Exception) {
                // Ignore unregister issues
            }
        }
    }

    suspend fun scanDeviceAudio(): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        val seenIds = HashSet<Long>()
        val seenSignatures = HashSet<String>()

        val collectionUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Audio.Media._ID)
            add(MediaStore.Audio.Media.TITLE)
            add(MediaStore.Audio.Media.ARTIST)
            add(MediaStore.Audio.Media.ALBUM)
            add(MediaStore.Audio.Media.ALBUM_ID)
            add(MediaStore.Audio.Media.DURATION)
            add(MediaStore.Audio.Media.SIZE)
            add(MediaStore.Audio.Media.DATE_ADDED)
            add(MediaStore.Audio.Media.MIME_TYPE)
            add(MediaStore.Audio.Media.DISPLAY_NAME)
            add(MediaStore.Audio.Media.IS_MUSIC)
            @Suppress("DEPRECATION")
            add(MediaStore.Audio.Media.DATA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Audio.Media.RELATIVE_PATH)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.Audio.Media.GENRE)
            }
        }.toTypedArray()

        val selection = "${MediaStore.Audio.Media.SIZE} > 0"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(
                collectionUri,
                projection,
                selection,
                null,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                if (idCol < 0) return@use
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATE_ADDED)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                @Suppress("DEPRECATION")
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relativePathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                } else {
                    -1
                }
                val genreCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)
                } else {
                    -1
                }

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    if (!seenIds.add(id)) continue

                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol).orEmpty() else ""
                    val mimeType = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    val isMusicFlag = if (isMusicCol >= 0) cursor.getInt(isMusicCol) else 1
                    val durationMs = if (durationCol >= 0) cursor.getLong(durationCol).coerceAtLeast(0L) else 0L
                    val fileSizeBytes = if (sizeCol >= 0) cursor.getLong(sizeCol).coerceAtLeast(0L) else 0L

                    if (!isSupportedAudio(displayName, mimeType, isMusicFlag)) continue
                    if (durationMs in 1..499) continue

                    val rawDataPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relativePath = if (relativePathCol >= 0) cursor.getString(relativePathCol).orEmpty() else ""
                    val rawGenre = if (genreCol >= 0) cursor.getString(genreCol).orEmpty().trim() else ""
                    val cleanGenre = if (rawGenre.equals("<unknown>", ignoreCase = true) || rawGenre.equals("unknown", ignoreCase = true)) {
                        ""
                    } else {
                        rawGenre
                    }

                    val (folderName, folderPath, fullFilePath) = resolveFolderMetadata(
                        rawDataPath = rawDataPath,
                        relativePath = relativePath,
                        displayName = displayName
                    )

                    // Deduplicate identical files indexed twice by MediaStore
                    val dedupeKey = if (fullFilePath.isNotBlank()) {
                        fullFilePath.lowercase(Locale.US)
                    } else {
                        "${displayName.lowercase(Locale.US)}_${fileSizeBytes}_${durationMs}"
                    }
                    if (!seenSignatures.add(dedupeKey)) continue

                    val rawTitle = if (titleCol >= 0) cursor.getString(titleCol).orEmpty().trim() else ""
                    val cleanTitle = when {
                        rawTitle.isNotBlank() && rawTitle != "<unknown>" -> rawTitle
                        displayName.isNotBlank() -> displayName.substringBeforeLast('.')
                        else -> "Unknown Track"
                    }

                    val rawArtist = if (artistCol >= 0) cursor.getString(artistCol).orEmpty().trim() else ""
                    val cleanArtist = if (rawArtist.isBlank() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Unknown Artist"
                    } else {
                        rawArtist
                    }

                    val rawAlbum = if (albumCol >= 0) cursor.getString(albumCol).orEmpty().trim() else ""
                    val cleanAlbum = if (rawAlbum.isBlank() || rawAlbum.equals("<unknown>", ignoreCase = true)) {
                        "Unknown Album"
                    } else {
                        rawAlbum
                    }

                    val albumId = if (albumIdCol >= 0) cursor.getLong(albumIdCol) else 0L
                    val dateAddedSec = if (dateAddedCol >= 0) cursor.getLong(dateAddedCol) else 0L
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        id
                    )
                    val albumArtUri = ContentUris.withAppendedId(ALBUM_ART_BASE_URI, albumId)

                    songs.add(
                        Song(
                            id = id,
                            title = cleanTitle,
                            artist = cleanArtist,
                            album = cleanAlbum,
                            albumId = albumId,
                            durationMs = durationMs,
                            contentUri = contentUri,
                            albumArtUri = albumArtUri,
                            filePath = fullFilePath,
                            folderName = folderName,
                            folderPath = folderPath,
                            fileSizeBytes = fileSizeBytes,
                            dateAddedSec = dateAddedSec,
                            mimeType = mimeType,
                            displayName = displayName.ifBlank { cleanTitle },
                            genre = cleanGenre
                        )
                    )
                }
            }
        } catch (_: SecurityException) {
            return@withContext emptyList()
        } catch (_: Exception) {
            return@withContext songs
        }

        songs
    }

    private fun resolveFolderMetadata(
        rawDataPath: String,
        relativePath: String,
        displayName: String
    ): Triple<String, String, String> {
        if (rawDataPath.isNotBlank()) {
            val file = File(rawDataPath)
            val parent = file.parentFile
            val folderPath = parent?.path ?: "/"
            val folderName = parent?.name?.takeIf { it.isNotBlank() } ?: "Internal Storage"
            return Triple(folderName, folderPath, rawDataPath)
        }

        val cleanedRelative = relativePath.trim().trimEnd('/')
        if (cleanedRelative.isNotBlank()) {
            val folderName = cleanedRelative.substringAfterLast('/', cleanedRelative)
                .ifBlank { "Internal Storage" }
            val fullPath = "$cleanedRelative/$displayName"
            return Triple(folderName, cleanedRelative, fullPath)
        }

        return Triple("Music", "Music", displayName)
    }
}
