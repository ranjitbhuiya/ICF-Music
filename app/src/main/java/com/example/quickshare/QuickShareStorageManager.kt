package com.example.quickshare

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.UUID

data class SavedReceivedFileResult(
    val finalFileName: String,
    val savedUri: Uri,
    val relativePath: String,
    val bytesWritten: Long,
    val isAudio: Boolean
)

class QuickShareStorageManager(private val context: Context) {

    companion object {
        const val ROOT_FOLDER = "ICF Music"
    }

    fun relativeFolderFor(category: QuickShareFileCategory): String {
        return "${Environment.DIRECTORY_DOWNLOADS}/$ROOT_FOLDER/${category.folderName}"
    }

    fun buildSelectedFileFromSong(song: Song): SelectedShareFile {
        val rawName = song.displayName.ifBlank { "${song.title}.mp3" }
        val cleanName = QuickShareUtils.sanitizeFileName(rawName, "track_${song.id}.mp3")
        val mime = song.mimeType.ifBlank { guessMimeType(cleanName) }
        return SelectedShareFile(
            id = "song_${song.id}",
            uri = song.contentUri,
            displayName = cleanName,
            mimeType = mime,
            sizeBytes = song.fileSizeBytes.coerceAtLeast(0L),
            category = QuickShareFileCategory.MUSIC
        )
    }

    suspend fun extractSelectedFiles(
        uris: List<Uri>,
        preferredCategory: QuickShareFileCategory? = null
    ): List<SelectedShareFile> = withContext(Dispatchers.IO) {
        uris.mapNotNull { uri ->
            extractSingleFile(uri, preferredCategory)
        }
    }

    private fun extractSingleFile(
        uri: Uri,
        preferredCategory: QuickShareFileCategory?
    ): SelectedShareFile? {
        return runCatching {
            val resolver = context.contentResolver
            var displayName: String? = null
            var sizeBytes = 0L

            resolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            if (sizeBytes <= 0L) {
                resolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) sizeBytes = afd.length
                }
            }

            val mimeType = resolver.getType(uri)
                ?: displayName?.let { guessMimeType(it) }
                ?: "application/octet-stream"

            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            val fallback = if (!extFromMime.isNullOrBlank()) "file_${System.currentTimeMillis()}.$extFromMime" else "shared_file"
            val cleanName = QuickShareUtils.sanitizeFileName(displayName ?: uri.lastPathSegment ?: fallback, fallback)
            val category = preferredCategory ?: QuickShareUtils.categorizeFile(cleanName, mimeType)

            SelectedShareFile(
                id = UUID.randomUUID().toString(),
                uri = uri,
                displayName = cleanName,
                mimeType = mimeType,
                sizeBytes = sizeBytes.coerceAtLeast(0L),
                category = category
            )
        }.getOrNull()
    }

    /**
     * Queries existing filenames in Internal Storage/Download/ICF Music/<Category>/ so
     * the receiver is explicitly alerted about duplicates before approving or overwriting.
     */
    suspend fun listExistingFileNames(category: QuickShareFileCategory): Set<String> = withContext(Dispatchers.IO) {
        val result = mutableSetOf<String>()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${relativeFolderFor(category)}/"
            val projection = arrayOf(MediaStore.Downloads.DISPLAY_NAME)
            val selection = "${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?"
            val args = arrayOf(relPath, relativeFolderFor(category))
            runCatching {
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    selection,
                    args,
                    null
                )?.use { cursor ->
                    val nameIdx = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.let { result.add(it) }
                        }
                    }
                }
            }
        } else {
            val dir = legacyCategoryDir(category)
            dir.listFiles()?.forEach { file ->
                if (file.isFile) result.add(file.name)
            }
        }
        result
    }

    suspend fun annotateDuplicates(files: List<IncomingManifestFile>): List<IncomingManifestFile> =
        withContext(Dispatchers.IO) {
            val cache = mutableMapOf<QuickShareFileCategory, Set<String>>()
            files.map { item ->
                val existing = cache.getOrPut(item.category) {
                    listExistingFileNames(item.category).map { it.lowercase(Locale.US) }.toSet()
                }
                val clean = QuickShareUtils.sanitizeFileName(item.displayName)
                val isDup = clean.lowercase(Locale.US) in existing
                item.copy(
                    displayName = clean,
                    hasExistingDuplicate = isDup,
                    resolution = if (isDup) DuplicateResolution.KEEP_BOTH else DuplicateResolution.KEEP_BOTH
                )
            }
        }

    /**
     * Atomically saves a received stream into Internal Storage/Download/ICF Music/<Category>/,
     * respecting duplicate protection (Keep Both / Replace / Skip) and triggering MediaScanner for audio.
     */
    suspend fun saveReceivedFile(
        inputStreamProvider: () -> InputStream?,
        desiredName: String,
        mimeType: String,
        category: QuickShareFileCategory,
        resolution: DuplicateResolution,
        expectedSizeBytes: Long
    ): SavedReceivedFileResult? = withContext(Dispatchers.IO) {
        if (resolution == DuplicateResolution.SKIP) return@withContext null

        val cleanName = QuickShareUtils.sanitizeFileName(desiredName)
        val existingNames = listExistingFileNames(category)
        val isDuplicate = existingNames.any { it.equals(cleanName, ignoreCase = true) }

        val targetName = when {
            !isDuplicate -> cleanName
            resolution == DuplicateResolution.KEEP_BOTH ->
                QuickShareUtils.resolveUniqueFileName(cleanName, existingNames)
            resolution == DuplicateResolution.REPLACE -> {
                deleteExistingFile(cleanName, category)
                cleanName
            }
            else -> return@withContext null
        }

        val resolvedMime = mimeType.ifBlank { guessMimeType(targetName) }
        val relativeFolder = relativeFolderFor(category)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveViaMediaStoreDownloads(
                inputStreamProvider = inputStreamProvider,
                fileName = targetName,
                mimeType = resolvedMime,
                relativeFolder = relativeFolder,
                category = category,
                expectedSizeBytes = expectedSizeBytes
            )
        } else {
            saveViaLegacyDownloads(
                inputStreamProvider = inputStreamProvider,
                fileName = targetName,
                mimeType = resolvedMime,
                relativeFolder = relativeFolder,
                category = category,
                expectedSizeBytes = expectedSizeBytes
            )
        }
    }

    private fun saveViaMediaStoreDownloads(
        inputStreamProvider: () -> InputStream?,
        fileName: String,
        mimeType: String,
        relativeFolder: String,
        category: QuickShareFileCategory,
        expectedSizeBytes: Long
    ): SavedReceivedFileResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, "$relativeFolder/")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val insertedUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        var bytesWritten = 0L
        return try {
            val input = inputStreamProvider() ?: throw IllegalStateException("Missing payload stream")
            input.use { src ->
                val out = resolver.openOutputStream(insertedUri)
                    ?: throw IllegalStateException("Cannot open destination MediaStore output")
                out.use { dst ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dst.write(buffer, 0, read)
                        bytesWritten += read
                    }
                    dst.flush()
                }
            }
            if (expectedSizeBytes > 0L && bytesWritten == 0L) {
                throw IllegalStateException("Received empty file payload")
            }
            val finalizeValues = ContentValues().apply {
                put(MediaStore.Downloads.IS_PENDING, 0)
            }
            resolver.update(insertedUri, finalizeValues, null, null)

            // Also ask MediaScanner to index the real file path so MediaStore.Audio sees new tracks promptly
            val filePath = queryDataPath(insertedUri)
            if (filePath != null) {
                MediaScannerConnection.scanFile(context, arrayOf(filePath), arrayOf(mimeType), null)
            }

            SavedReceivedFileResult(
                finalFileName = fileName,
                savedUri = insertedUri,
                relativePath = "$relativeFolder/$fileName",
                bytesWritten = bytesWritten,
                isAudio = category == QuickShareFileCategory.MUSIC || mimeType.startsWith("audio/")
            )
        } catch (t: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            null
        }
    }

    private fun saveViaLegacyDownloads(
        inputStreamProvider: () -> InputStream?,
        fileName: String,
        mimeType: String,
        relativeFolder: String,
        category: QuickShareFileCategory,
        expectedSizeBytes: Long
    ): SavedReceivedFileResult? {
        val dir = legacyCategoryDir(category)
        if (!dir.exists()) dir.mkdirs()
        val destFile = File(dir, fileName)
        var bytesWritten = 0L
        return try {
            val input = inputStreamProvider() ?: throw IllegalStateException("Missing payload stream")
            input.use { src ->
                FileOutputStream(destFile).use { dst ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    while (true) {
                        val read = src.read(buffer)
                        if (read <= 0) break
                        dst.write(buffer, 0, read)
                        bytesWritten += read
                    }
                    dst.flush()
                }
            }
            if (expectedSizeBytes > 0L && bytesWritten == 0L) {
                throw IllegalStateException("Received empty file payload")
            }
            MediaScannerConnection.scanFile(context, arrayOf(destFile.absolutePath), arrayOf(mimeType), null)
            val shareUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                destFile
            )
            SavedReceivedFileResult(
                finalFileName = fileName,
                savedUri = shareUri,
                relativePath = "$relativeFolder/$fileName",
                bytesWritten = bytesWritten,
                isAudio = category == QuickShareFileCategory.MUSIC || mimeType.startsWith("audio/")
            )
        } catch (t: Throwable) {
            runCatching { if (destFile.exists()) destFile.delete() }
            null
        }
    }

    private fun deleteExistingFile(fileName: String, category: QuickShareFileCategory) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val relPath = "${relativeFolderFor(category)}/"
            val selection =
                "(${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?) AND ${MediaStore.Downloads.DISPLAY_NAME} = ?"
            val args = arrayOf(relPath, relativeFolderFor(category), fileName)
            runCatching {
                context.contentResolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    arrayOf(MediaStore.Downloads._ID),
                    selection,
                    args,
                    null
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(MediaStore.Downloads._ID)
                    while (cursor.moveToNext()) {
                        if (idIdx >= 0) {
                            val id = cursor.getLong(idIdx)
                            val itemUri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id)
                            context.contentResolver.delete(itemUri, null, null)
                        }
                    }
                }
            }
        } else {
            val target = File(legacyCategoryDir(category), fileName)
            if (target.exists()) runCatching { target.delete() }
        }
    }

    @Suppress("DEPRECATION")
    private fun queryDataPath(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (idx >= 0) c.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun legacyCategoryDir(category: QuickShareFileCategory): File {
        val downloadsRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return File(File(downloadsRoot, ROOT_FOLDER), category.folderName)
    }

    private fun guessMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isBlank()) return "application/octet-stream"
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }

    fun createOpenFileIntent(uriString: String, mimeType: String): Intent {
        val uri = Uri.parse(uriString)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun createShareFileIntent(uriString: String, mimeType: String, title: String): Intent {
        val uri = Uri.parse(uriString)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Share $title").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}
