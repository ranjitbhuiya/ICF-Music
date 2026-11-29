package com.example.quickshare

import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max

enum class QuickShareFileCategory(
    val label: String,
    val folderName: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    MUSIC("Music / Audio", "Music", com.example.R.string.qs_cat_music),
    PHOTOS("Photos", "Photos", com.example.R.string.qs_cat_photos),
    VIDEOS("Videos", "Videos", com.example.R.string.qs_cat_videos),
    DOCUMENTS("Documents", "Documents", com.example.R.string.qs_cat_documents),
    OTHER_FILES("Other Files", "Other Files", com.example.R.string.qs_cat_other);

    companion object {
        fun fromNameOrDefault(name: String?): QuickShareFileCategory {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OTHER_FILES
        }
    }
}

enum class DuplicateResolution(
    val label: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    KEEP_BOTH("Keep Both", com.example.R.string.qs_dup_keep_both),
    REPLACE("Replace", com.example.R.string.qs_dup_replace),
    SKIP("Skip", com.example.R.string.qs_dup_skip);

    companion object {
        fun fromNameOrDefault(name: String?): DuplicateResolution {
            return entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: KEEP_BOTH
        }
    }
}

enum class TransferDirection(
    val label: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    SENT("Sent", com.example.R.string.qs_dir_sent),
    RECEIVED("Received", com.example.R.string.qs_dir_received)
}

enum class FileTransferStatus(
    val label: String,
    @androidx.annotation.StringRes val labelRes: Int
) {
    PENDING("Queued", com.example.R.string.qs_status_pending),
    IN_PROGRESS("Transferring", com.example.R.string.qs_status_in_progress),
    COMPLETED("Completed", com.example.R.string.qs_status_completed),
    SKIPPED("Skipped", com.example.R.string.qs_status_skipped),
    CANCELLED("Cancelled", com.example.R.string.qs_status_cancelled),
    FAILED("Failed", com.example.R.string.qs_status_failed);

    companion object {
        fun fromNameOrNull(name: String?): FileTransferStatus? =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
}

enum class QuickShareStep {
    CLOSED,
    SELECT_FILES,
    NEARBY_DEVICES,
    DEVICE_CONNECTION,
    RECEIVING_APPROVAL,
    TRANSFER_PROGRESS,
    TRANSFER_COMPLETE,
    TRANSFER_HISTORY
}

data class SelectedShareFile(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: QuickShareFileCategory
)

data class IncomingManifestFile(
    val fileId: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val category: QuickShareFileCategory,
    val hasExistingDuplicate: Boolean = false,
    val resolution: DuplicateResolution = DuplicateResolution.KEEP_BOTH
)

data class DiscoveredPeer(
    val endpointId: String,
    val deviceName: String,
    val discoveredAtMs: Long = System.currentTimeMillis()
)

data class PendingPairingInfo(
    val endpointId: String,
    val peerName: String,
    val authPin4Digit: String,
    val isIncoming: Boolean
)

data class FileTransferProgressItem(
    val fileId: String,
    val displayName: String,
    val mimeType: String,
    val category: QuickShareFileCategory,
    val totalBytes: Long,
    val bytesTransferred: Long = 0L,
    val status: FileTransferStatus = FileTransferStatus.PENDING,
    val savedUri: String? = null,
    val savedRelativePath: String? = null,
    val errorReason: String? = null
) {
    val progressFraction: Float
        get() = when {
            status == FileTransferStatus.COMPLETED -> 1f
            totalBytes <= 0L -> 0f
            else -> (bytesTransferred.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        }
}

data class QuickShareUiState(
    val isHomeSheetOpen: Boolean = false,
    val step: QuickShareStep = QuickShareStep.CLOSED,
    val direction: TransferDirection = TransferDirection.SENT,
    val localDeviceName: String = "ICF Music Device",
    val sessionCode: String = "ICF1",
    val playServicesAvailable: Boolean = true,
    val hasNearbyPermissions: Boolean = false,
    val selectedFiles: List<SelectedShareFile> = emptyList(),
    val isDiscovering: Boolean = false,
    val isAdvertising: Boolean = false,
    val discoveredPeers: List<DiscoveredPeer> = emptyList(),
    val connectingPeerName: String? = null,
    val pendingPairing: PendingPairingInfo? = null,
    val connectedEndpointId: String? = null,
    val connectedPeerName: String? = null,
    val connectionStatusMessage: String = "",
    val incomingFiles: List<IncomingManifestFile> = emptyList(),
    val transferItems: List<FileTransferProgressItem> = emptyList(),
    val transferSpeedBytesPerSec: Long = 0L,
    val estimatedRemainingMs: Long? = null,
    val transferStartedAtMs: Long = 0L,
    val transferFinishedAtMs: Long = 0L,
    val receivedAudioCount: Int = 0,
    val errorMessage: String? = null,
    val wasCancelled: Boolean = false
) {
    val totalSelectedBytes: Long
        get() = selectedFiles.sumOf { max(0L, it.sizeBytes) }

    val totalTransferBytes: Long
        get() = transferItems
            .filter { it.status != FileTransferStatus.SKIPPED }
            .sumOf { max(0L, it.totalBytes) }

    val totalTransferredBytes: Long
        get() = transferItems
            .filter { it.status != FileTransferStatus.SKIPPED }
            .sumOf { item ->
                if (item.status == FileTransferStatus.COMPLETED) max(0L, item.totalBytes)
                else item.bytesTransferred.coerceIn(0L, max(0L, item.totalBytes))
            }

    val overallProgressFraction: Float
        get() {
            val active = transferItems.filter { it.status != FileTransferStatus.SKIPPED }
            if (active.isEmpty()) return if (transferItems.isNotEmpty()) 1f else 0f
            val total = totalTransferBytes
            if (total <= 0L) {
                val done = active.count { it.status == FileTransferStatus.COMPLETED }
                return done.toFloat() / active.size.toFloat()
            }
            return (totalTransferredBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
        }
}

object QuickShareUtils {

    private val audioExtensions = setOf(
        "mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "wma", "amr", "mid", "midi"
    )
    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif"
    )
    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v", "ts"
    )
    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "rtf", "odt", "epub", "md"
    )

    fun categorizeFile(fileName: String, mimeType: String?): QuickShareFileCategory {
        val normalizedMime = mimeType?.lowercase(Locale.US).orEmpty()
        when {
            normalizedMime.startsWith("audio/") -> return QuickShareFileCategory.MUSIC
            normalizedMime.startsWith("image/") -> return QuickShareFileCategory.PHOTOS
            normalizedMime.startsWith("video/") -> return QuickShareFileCategory.VIDEOS
            normalizedMime == "application/pdf" ||
                normalizedMime.startsWith("text/") ||
                normalizedMime.contains("word") ||
                normalizedMime.contains("spreadsheet") ||
                normalizedMime.contains("presentation") ||
                normalizedMime.contains("opendocument") ||
                normalizedMime.contains("msword") ||
                normalizedMime.contains("excel") ||
                normalizedMime.contains("powerpoint") -> return QuickShareFileCategory.DOCUMENTS
        }

        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            ext in audioExtensions -> QuickShareFileCategory.MUSIC
            ext in imageExtensions -> QuickShareFileCategory.PHOTOS
            ext in videoExtensions -> QuickShareFileCategory.VIDEOS
            ext in documentExtensions -> QuickShareFileCategory.DOCUMENTS
            else -> QuickShareFileCategory.OTHER_FILES
        }
    }

    /**
     * Prevents directory traversal, control characters, and illegal filesystem symbols.
     */
    fun sanitizeFileName(rawName: String, fallbackName: String = "shared_file"): String {
        val leaf = rawName
            .replace('\\', '/')
            .substringAfterLast('/')
            .replace(Regex("[\\u0000-\\u001F\\u007F]"), "")
            .replace(Regex("[<>:\"|?*]"), "_")
            .trim()
            .trimStart('.')
            .trim()

        if (leaf.isBlank() || leaf == "." || leaf == "..") {
            return fallbackName
        }

        return if (leaf.length <= 160) {
            leaf
        } else {
            val dotIdx = leaf.lastIndexOf('.')
            if (dotIdx in 1 until leaf.length - 1 && leaf.length - dotIdx <= 12) {
                val ext = leaf.substring(dotIdx)
                leaf.substring(0, 160 - ext.length) + ext
            } else {
                leaf.take(160)
            }
        }
    }

    /**
     * Generates a non-colliding filename such as "Track (1).mp3", "Track (2).mp3".
     */
    fun resolveUniqueFileName(desiredName: String, existingNames: Set<String>): String {
        val clean = sanitizeFileName(desiredName)
        val lowerExisting = existingNames.map { it.lowercase(Locale.US) }.toSet()
        if (clean.lowercase(Locale.US) !in lowerExisting) return clean

        val dotIndex = clean.lastIndexOf('.')
        val base = if (dotIndex > 0) clean.substring(0, dotIndex) else clean
        val ext = if (dotIndex > 0) clean.substring(dotIndex) else ""

        var counter = 1
        while (counter < 10_000) {
            val candidate = "$base ($counter)$ext"
            if (candidate.lowercase(Locale.US) !in lowerExisting) {
                return candidate
            }
            counter++
        }
        return "${base}_${System.currentTimeMillis()}$ext"
    }

    fun formatFileSize(bytes: Long): String {
        val safe = max(0L, bytes)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", safe / 1024.0)
            safe < 1024L * 1024L * 1024L -> String.format(Locale.US, "%.2f MB", safe / (1024.0 * 1024.0))
            else -> String.format(Locale.US, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
        }
    }

    fun formatTransferSpeed(bytesPerSecond: Long): String {
        if (bytesPerSecond <= 0L) return "Calculating…"
        return "${formatFileSize(bytesPerSecond)}/s"
    }

    fun formatEta(remainingMs: Long?): String {
        if (remainingMs == null || remainingMs <= 0L) return "—"
        val totalSec = (remainingMs / 1000L).coerceAtLeast(1L)
        val hours = totalSec / 3600L
        val minutes = (totalSec % 3600L) / 60L
        val seconds = totalSec % 60L
        return when {
            hours > 0L -> "${hours}h ${minutes}m left"
            minutes > 0L -> "${minutes}m ${seconds}s left"
            else -> "${seconds}s left"
        }
    }

    fun computeSpeedAndEta(
        bytesDelta: Long,
        elapsedMs: Long,
        previousEmaSpeed: Long,
        remainingBytes: Long
    ): Pair<Long, Long?> {
        val instantSpeed = if (elapsedMs > 0L && bytesDelta > 0L) {
            (bytesDelta * 1000L) / elapsedMs
        } else {
            0L
        }
        val smoothedSpeed = when {
            instantSpeed <= 0L -> previousEmaSpeed
            previousEmaSpeed <= 0L -> instantSpeed
            else -> ((previousEmaSpeed * 0.65) + (instantSpeed * 0.35)).toLong()
        }
        val etaMs = if (smoothedSpeed > 0L && remainingBytes > 0L) {
            (remainingBytes * 1000L) / smoothedSpeed
        } else {
            null
        }
        return smoothedSpeed to etaMs
    }

    fun buildQrSessionPayload(deviceName: String, sessionCode: String): String {
        return JSONObject().apply {
            put("app", "ICFMusicQuickShare")
            put("version", 1)
            put("device", deviceName)
            put("code", sessionCode)
        }.toString()
    }
}

/**
 * Compact JSON control messages sent via Nearby Connections Payload.Type.BYTES.
 */
object TransferManifestProtocol {
    const val TYPE_MANIFEST = "MANIFEST"
    const val TYPE_APPROVAL = "APPROVAL"
    const val TYPE_FILE_META = "FILE_META"
    const val TYPE_CANCEL = "CANCEL"
    const val TYPE_COMPLETE_ACK = "COMPLETE_ACK"

    data class ManifestMessage(
        val senderName: String,
        val files: List<IncomingManifestFile>
    )

    data class ApprovalMessage(
        val accepted: Boolean,
        val resolutions: Map<String, DuplicateResolution>
    )

    data class FileMetaMessage(
        val payloadId: Long,
        val fileId: String,
        val displayName: String,
        val mimeType: String,
        val sizeBytes: Long,
        val category: QuickShareFileCategory,
        val resolution: DuplicateResolution
    )

    fun encodeManifest(senderName: String, files: List<SelectedShareFile>): ByteArray {
        val array = JSONArray()
        files.forEach { file ->
            array.put(
                JSONObject().apply {
                    put("fileId", file.id)
                    put("displayName", QuickShareUtils.sanitizeFileName(file.displayName))
                    put("mimeType", file.mimeType)
                    put("sizeBytes", file.sizeBytes)
                    put("category", file.category.name)
                }
            )
        }
        return JSONObject().apply {
            put("type", TYPE_MANIFEST)
            put("senderName", senderName)
            put("files", array)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun encodeApproval(
        accepted: Boolean,
        resolutions: Map<String, DuplicateResolution>
    ): ByteArray {
        val resObj = JSONObject()
        resolutions.forEach { (fileId, action) ->
            resObj.put(fileId, action.name)
        }
        return JSONObject().apply {
            put("type", TYPE_APPROVAL)
            put("accepted", accepted)
            put("resolutions", resObj)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun encodeFileMeta(meta: FileMetaMessage): ByteArray {
        return JSONObject().apply {
            put("type", TYPE_FILE_META)
            put("payloadId", meta.payloadId)
            put("fileId", meta.fileId)
            put("displayName", QuickShareUtils.sanitizeFileName(meta.displayName))
            put("mimeType", meta.mimeType)
            put("sizeBytes", meta.sizeBytes)
            put("category", meta.category.name)
            put("resolution", meta.resolution.name)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun encodeCancel(reason: String = "Cancelled by user"): ByteArray {
        return JSONObject().apply {
            put("type", TYPE_CANCEL)
            put("reason", reason)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun encodeCompleteAck(): ByteArray {
        return JSONObject().apply {
            put("type", TYPE_COMPLETE_ACK)
        }.toString().toByteArray(Charsets.UTF_8)
    }

    fun parseType(bytes: ByteArray): Pair<String, JSONObject>? {
        return runCatching {
            val json = JSONObject(String(bytes, Charsets.UTF_8))
            val type = json.optString("type", "")
            if (type.isBlank()) null else type to json
        }.getOrNull()
    }

    fun decodeManifest(json: JSONObject): ManifestMessage {
        val senderName = json.optString("senderName", "Nearby ICF Music")
        val arr = json.optJSONArray("files") ?: JSONArray()
        val files = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val rawName = obj.optString("displayName", "file_$i")
                val mime = obj.optString("mimeType", "application/octet-stream")
                val cleanName = QuickShareUtils.sanitizeFileName(rawName, "file_$i")
                val catName = obj.optString("category", "")
                val category = if (catName.isNotBlank()) {
                    QuickShareFileCategory.fromNameOrDefault(catName)
                } else {
                    QuickShareUtils.categorizeFile(cleanName, mime)
                }
                add(
                    IncomingManifestFile(
                        fileId = obj.optString("fileId", "f_$i"),
                        displayName = cleanName,
                        mimeType = mime,
                        sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L),
                        category = category
                    )
                )
            }
        }
        return ManifestMessage(senderName = senderName, files = files)
    }

    fun decodeApproval(json: JSONObject): ApprovalMessage {
        val accepted = json.optBoolean("accepted", false)
        val resObj = json.optJSONObject("resolutions")
        val map = mutableMapOf<String, DuplicateResolution>()
        if (resObj != null) {
            val keys = resObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                map[key] = DuplicateResolution.fromNameOrDefault(resObj.optString(key))
            }
        }
        return ApprovalMessage(accepted = accepted, resolutions = map)
    }

    fun decodeFileMeta(json: JSONObject): FileMetaMessage {
        val cleanName = QuickShareUtils.sanitizeFileName(json.optString("displayName", "received_file"))
        val mime = json.optString("mimeType", "application/octet-stream")
        return FileMetaMessage(
            payloadId = json.optLong("payloadId", -1L),
            fileId = json.optString("fileId", ""),
            displayName = cleanName,
            mimeType = mime,
            sizeBytes = json.optLong("sizeBytes", 0L).coerceAtLeast(0L),
            category = QuickShareFileCategory.fromNameOrDefault(json.optString("category")),
            resolution = DuplicateResolution.fromNameOrDefault(json.optString("resolution"))
        )
    }
}
