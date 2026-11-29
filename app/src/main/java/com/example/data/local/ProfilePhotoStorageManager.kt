package com.example.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Manages 100% offline app-private storage, decoding (JPG/JPEG/PNG/WebP),
 * and square circular-frame cropping for the user's ICF Music profile picture.
 */
object ProfilePhotoStorageManager {

    private const val PROFILE_DIR = "profile"
    private const val OUTPUT_AVATAR_SIZE_PX = 512
    private const val MAX_DECODE_EDGE_PX = 1440

    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val tempFile = File(context.cacheDir, "icf_profile_camera_temp.jpg")
        if (tempFile.exists()) {
            runCatching { tempFile.delete() }
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            tempFile
        )
        return uri to tempFile
    }

    suspend fun decodeBitmapForCrop(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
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

    /**
     * Crops the exact region framed by the circular crop viewport and saves it as a 512x512 JPEG
     * inside app-private storage (filesDir/profile/avatar_<timestamp>.jpg).
     */
    suspend fun cropAndSaveProfilePhoto(
        context: Context,
        sourceBitmap: Bitmap,
        cropLeftPx: Int,
        cropTopPx: Int,
        cropSizePx: Int,
        previousPhotoPath: String? = null
    ): String? = withContext(Dispatchers.IO) {
        runCatching {
            val safeSize = cropSizePx.coerceIn(1, min(sourceBitmap.width, sourceBitmap.height))
            val safeLeft = cropLeftPx.coerceIn(0, (sourceBitmap.width - safeSize).coerceAtLeast(0))
            val safeTop = cropTopPx.coerceIn(0, (sourceBitmap.height - safeSize).coerceAtLeast(0))

            val croppedSquare = Bitmap.createBitmap(
                sourceBitmap,
                safeLeft,
                safeTop,
                safeSize,
                safeSize
            )
            val scaled = if (croppedSquare.width != OUTPUT_AVATAR_SIZE_PX || croppedSquare.height != OUTPUT_AVATAR_SIZE_PX) {
                Bitmap.createScaledBitmap(croppedSquare, OUTPUT_AVATAR_SIZE_PX, OUTPUT_AVATAR_SIZE_PX, true).also {
                    if (croppedSquare !== sourceBitmap) croppedSquare.recycle()
                }
            } else {
                croppedSquare
            }

            val profileDir = File(context.filesDir, PROFILE_DIR)
            if (!profileDir.exists()) profileDir.mkdirs()

            val targetFile = File(
                profileDir,
                "avatar_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}.jpg"
            )
            FileOutputStream(targetFile).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 92, out)
                out.flush()
            }
            if (scaled !== sourceBitmap) scaled.recycle()

            // Remove old app-private avatar file and any temp camera capture file
            if (!previousPhotoPath.isNullOrBlank() && previousPhotoPath != targetFile.absolutePath) {
                deleteProfilePhoto(context, previousPhotoPath)
            }
            cleanupTempCameraFile(context)

            targetFile.absolutePath
        }.getOrNull()
    }

    /**
     * Computes exact pixel crop bounds on [bitmapWidth] x [bitmapHeight] corresponding to the
     * user's interactive zoom ([scale]) and pan ([offsetX], [offsetY]) inside a circular viewport
     * of diameter [viewportSizePx].
     */
    fun computeCropRectPx(
        bitmapWidth: Int,
        bitmapHeight: Int,
        viewportSizePx: Float,
        scale: Float,
        offsetX: Float,
        offsetY: Float
    ): Triple<Int, Int, Int> {
        if (bitmapWidth <= 0 || bitmapHeight <= 0 || viewportSizePx <= 0f) {
            return Triple(0, 0, min(bitmapWidth, bitmapHeight).coerceAtLeast(1))
        }
        val baseScale = max(
            viewportSizePx / bitmapWidth.toFloat(),
            viewportSizePx / bitmapHeight.toFloat()
        )
        val totalScale = (baseScale * scale.coerceAtLeast(1f)).coerceAtLeast(0.0001f)
        val cropSide = (viewportSizePx / totalScale).roundToInt()
            .coerceIn(1, min(bitmapWidth, bitmapHeight))

        val centerBitmapX = (bitmapWidth / 2f) - (offsetX / totalScale)
        val centerBitmapY = (bitmapHeight / 2f) - (offsetY / totalScale)

        val left = (centerBitmapX - cropSide / 2f).roundToInt()
            .coerceIn(0, (bitmapWidth - cropSide).coerceAtLeast(0))
        val top = (centerBitmapY - cropSide / 2f).roundToInt()
            .coerceIn(0, (bitmapHeight - cropSide).coerceAtLeast(0))

        return Triple(left, top, cropSide)
    }

    fun deleteProfilePhoto(context: Context, photoPath: String?) {
        if (photoPath.isNullOrBlank()) return
        runCatching {
            val file = File(photoPath)
            val profileDirCanonical = File(context.filesDir, PROFILE_DIR).canonicalPath
            if (file.exists() && file.canonicalPath.startsWith(profileDirCanonical)) {
                file.delete()
            }
        }
    }

    fun cleanupTempCameraFile(context: Context) {
        runCatching {
            val tempFile = File(context.cacheDir, "icf_profile_camera_temp.jpg")
            if (tempFile.exists()) tempFile.delete()
        }
    }

    fun isValidExistingPhoto(photoPath: String?): Boolean {
        if (photoPath.isNullOrBlank()) return false
        val file = File(photoPath)
        return file.exists() && file.isFile && file.length() > 0L
    }
}
