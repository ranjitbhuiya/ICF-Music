package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Manages app-private local storage for custom playlist cover artwork.
 * Uses Android Photo Picker URIs (zero storage permission required) and saves
 * optimized 640x640 square JPEG covers inside filesDir/playlist_covers/.
 */
object PlaylistArtworkStorageManager {

    private const val PLAYLIST_COVERS_DIR = "playlist_covers"
    private const val OUTPUT_COVER_SIZE_PX = 640
    private const val MAX_DECODE_EDGE_PX = 1440

    suspend fun saveCustomCoverFromUri(
        context: Context,
        playlistId: Long,
        sourceUri: Uri,
        previousPath: String? = null
    ): String? = withContext(Dispatchers.IO) {
        val decoded = decodeBitmap(context, sourceUri) ?: return@withContext null
        try {
            saveBitmapAsCover(
                context = context,
                playlistId = playlistId,
                sourceBitmap = decoded,
                previousPath = previousPath
            )
        } finally {
            if (!decoded.isRecycled) {
                decoded.recycle()
            }
        }
    }

    suspend fun saveBitmapAsCover(
        context: Context,
        playlistId: Long,
        sourceBitmap: Bitmap,
        previousPath: String? = null
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val side = min(sourceBitmap.width, sourceBitmap.height).coerceAtLeast(1)
            val left = ((sourceBitmap.width - side) / 2).coerceAtLeast(0)
            val top = ((sourceBitmap.height - side) / 2).coerceAtLeast(0)

            val square = Bitmap.createBitmap(sourceBitmap, left, top, side, side)
            val scaled = if (square.width != OUTPUT_COVER_SIZE_PX || square.height != OUTPUT_COVER_SIZE_PX) {
                Bitmap.createScaledBitmap(square, OUTPUT_COVER_SIZE_PX, OUTPUT_COVER_SIZE_PX, true).also {
                    if (square !== sourceBitmap) square.recycle()
                }
            } else {
                square
            }

            val coversDir = File(context.filesDir, PLAYLIST_COVERS_DIR)
            if (!coversDir.exists()) coversDir.mkdirs()

            val targetFile = File(
                coversDir,
                "cover_${playlistId}_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            )
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
                out.flush()
            }
            if (scaled !== sourceBitmap && !scaled.isRecycled) {
                scaled.recycle()
            }

            if (!previousPath.isNullOrBlank() && previousPath != targetFile.absolutePath) {
                deleteCoverFile(context, previousPath)
            }

            targetFile.absolutePath
        }.getOrNull()
    }

    fun deleteCoverFile(context: Context, artworkPath: String?) {
        if (artworkPath.isNullOrBlank()) return
        runCatching {
            val file = File(artworkPath)
            val coversDirCanonical = File(context.filesDir, PLAYLIST_COVERS_DIR).canonicalPath
            if (file.exists() && file.canonicalPath.startsWith(coversDirCanonical)) {
                file.delete()
            }
        }
    }

    fun isValidExistingCover(artworkPath: String?): Boolean {
        if (artworkPath.isNullOrBlank()) return false
        val file = File(artworkPath)
        return file.exists() && file.isFile && file.length() > 0L
    }

    private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val longest = max(w, h)
                    if (longest > MAX_DECODE_EDGE_PX) {
                        val scale = MAX_DECODE_EDGE_PX.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (w * scale).roundToInt().coerceAtLeast(1),
                            (h * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
                var sampleSize = 1
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > MAX_DECODE_EDGE_PX) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            }
        }.getOrNull()
    }
}
