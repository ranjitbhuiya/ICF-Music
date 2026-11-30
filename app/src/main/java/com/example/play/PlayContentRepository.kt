package com.example.play

import android.content.Context
import android.net.Uri
import com.example.R
import com.example.notifications.OperationType
import com.example.notifications.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.storage.storage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.util.UUID

sealed interface PlaySyncResult {
    data class Success(val items: List<PlayContentItem>) : PlaySyncResult
    data class Failure(val message: String) : PlaySyncResult
}

class PlayContentRepository(private val context: Context) {

    private fun firestoreOrNull(): FirebaseFirestore? = runCatching {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }.getOrNull()

    fun observePublishedContent(signedInUid: String): Flow<PlaySyncResult> = callbackFlow<PlaySyncResult> {
        val db = firestoreOrNull()
        if (db == null || signedInUid.isBlank()) {
            trySend(PlaySyncResult.Success(emptyList()))
            close()
            return@callbackFlow
        }

        val registration = db.collection("playContent")
            .whereEqualTo("published", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(handleFirestoreError(error, OperationType.LIST, "playContent"))
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                CloudPlayContent::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.toUiModel()
                        }.getOrNull()
                    }
                    ?.filter { it.published }
                    ?.sortedByDescending { it.sortTimestampMs }
                    .orEmpty()
                trySend(PlaySyncResult.Success(items))
            }

        awaitClose { registration.remove() }
    }.catch { error ->
        val cause = error.cause
        if (cause is FirebaseFirestoreException) {
            handleFirestoreError(cause, OperationType.LIST, "playContent")
            emit(PlaySyncResult.Failure(cause.localizedMessage ?: "Unable to sync Play content."))
        } else {
            emit(PlaySyncResult.Failure(error.localizedMessage ?: "Unable to sync Play content."))
        }
    }

    fun observeAllOwnerContent(ownerUid: String): Flow<List<PlayContentItem>> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || ownerUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = db.collection("playContent")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(handleFirestoreError(error, OperationType.LIST, "playContent"))
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                CloudPlayContent::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.toUiModel()
                        }.getOrNull()
                    }
                    ?.sortedByDescending { maxOf(it.publishedAtMs, it.createdAtMs) }
                    .orEmpty()
                trySend(items)
            }

        awaitClose { registration.remove() }
    }.catch { error ->
        val cause = error.cause
        if (cause is FirebaseFirestoreException) {
            handleFirestoreError(cause, OperationType.LIST, "playContent")
        }
        emit(emptyList())
    }

    fun observeUserLiked(contentId: String, uid: String): Flow<Boolean> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || contentId.isBlank() || uid.isBlank()) {
            trySend(false)
            close()
            return@callbackFlow
        }
        val path = "playContent/$contentId/likes/$uid"
        val registration = db.collection("playContent")
            .document(contentId)
            .collection("likes")
            .document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    handleFirestoreError(error, OperationType.GET, path)
                    trySend(false)
                    return@addSnapshotListener
                }
                trySend(snapshot?.exists() == true)
            }

        awaitClose { registration.remove() }
    }.catch {
        emit(false)
    }

    suspend fun toggleLike(
        contentId: String,
        uid: String,
        currentlyLiked: Boolean
    ): Result<Boolean> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable."))
        if (contentId.isBlank() || uid.isBlank()) {
            return Result.failure(IllegalArgumentException("Sign in to like content."))
        }

        val contentRef = db.collection("playContent").document(contentId)
        val likeRef = contentRef.collection("likes").document(uid)
        val path = "playContent/$contentId/likes/$uid"

        return try {
            val batch = db.batch()
            if (currentlyLiked) {
                batch.delete(likeRef)
                batch.update(contentRef, mapOf("likeCount" to FieldValue.increment(-1L)))
            } else {
                batch.set(
                    likeRef,
                    mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.update(contentRef, mapOf("likeCount" to FieldValue.increment(1L)))
            }
            batch.commit().await()
            Result.success(!currentlyLiked)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    suspend fun uploadMediaToStorage(
        contentHintId: String,
        mediaUri: Uri,
        isVideo: Boolean,
        onProgress: (Float) -> Unit
    ): Result<String> {
        return try {
            val storage = Firebase.storage
            val safeFolder = contentHintId
                .replace(Regex("[^a-zA-Z0-9_-]"), "")
                .ifBlank { "media_${System.currentTimeMillis()}" }
            val ext = if (isVideo) "mp4" else "jpg"
            val prefix = if (isVideo) "video" else "thumb"
            val fileName = "${prefix}_${UUID.randomUUID().toString().replace("-", "").take(10)}.$ext"
            val ref = storage.reference.child("play_media/$safeFolder/$fileName")

            val uploadTask = ref.putFile(mediaUri)
            uploadTask.addOnProgressListener { snap ->
                val total = snap.totalByteCount
                if (total > 0L) {
                    onProgress((snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                }
            }
            uploadTask.await()
            val downloadUrl = ref.downloadUrl.await().toString()
            if (!PlayUrlValidator.isValidOptionalHttpsUrl(downloadUrl)) {
                return Result.failure(IllegalStateException("Storage returned a non-HTTPS URL."))
            }
            Result.success(downloadUrl)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(
                IllegalStateException(
                    "Storage upload failed (${e.localizedMessage ?: "check Firebase Storage setup"}). You can also paste an authorized https:// URL directly.",
                    e
                )
            )
        }
    }

    suspend fun saveContent(
        draft: PlayContentDraft,
        publishNow: Boolean,
        authorUid: String,
        authorEmail: String
    ): Result<String> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable."))

        val title = draft.title.trim()
        val description = draft.description.trim()
        val streamUrl = draft.streamUrl.trim()
        val thumbnailUrl = draft.thumbnailUrl.trim()
        val durationSec = draft.durationSecText.trim().toLongOrNull()?.coerceIn(0L, PlayConstants.MAX_DURATION_SEC.toLong()) ?: 0L

        if (title.isEmpty() || title.length > PlayConstants.MAX_TITLE_LENGTH) {
            return Result.failure(IllegalArgumentException("Title must be 1–${PlayConstants.MAX_TITLE_LENGTH} characters."))
        }
        if (description.length > PlayConstants.MAX_DESCRIPTION_LENGTH) {
            return Result.failure(IllegalArgumentException("Description must be ${PlayConstants.MAX_DESCRIPTION_LENGTH} characters or fewer."))
        }
        if (!PlayUrlValidator.isValidOptionalHttpsUrl(streamUrl)) {
            return Result.failure(IllegalArgumentException("Video streaming URL must start with https://"))
        }
        if (!PlayUrlValidator.isValidOptionalHttpsUrl(thumbnailUrl)) {
            return Result.failure(IllegalArgumentException("Thumbnail / image URL must start with https://"))
        }
        if (draft.contentType.isVideoType && streamUrl.isEmpty()) {
            return Result.failure(IllegalArgumentException("Please upload a video or enter an authorized https:// video streaming URL."))
        }

        val nowMs = System.currentTimeMillis()
        val existingId = draft.editingId?.takeIf { it.isNotBlank() }

        return if (existingId == null) {
            val docId = "play_${nowMs}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
            val path = "playContent/$docId"
            val payload = mapOf(
                "title" to title,
                "description" to description,
                "contentType" to draft.contentType.wireValue,
                "category" to draft.category.wireValue,
                "streamUrl" to streamUrl,
                "thumbnailUrl" to thumbnailUrl,
                "durationSec" to durationSec,
                "featured" to draft.featured,
                "trending" to draft.trending,
                "likesEnabled" to draft.likesEnabled,
                "likeCount" to 0L,
                "viewCount" to 0L,
                "published" to publishNow,
                "authorUid" to authorUid,
                "authorEmail" to authorEmail,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
                "publishedAtMs" to if (publishNow) nowMs else 0L
            ).filterValues { it != null }

            try {
                db.collection("playContent").document(docId).set(payload).await()
                Result.success(docId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(handleFirestoreError(e, OperationType.CREATE, path))
            }
        } else {
            val path = "playContent/$existingId"
            val updates = mapOf(
                "title" to title,
                "description" to description,
                "contentType" to draft.contentType.wireValue,
                "category" to draft.category.wireValue,
                "streamUrl" to streamUrl,
                "thumbnailUrl" to thumbnailUrl,
                "durationSec" to durationSec,
                "featured" to draft.featured,
                "trending" to draft.trending,
                "likesEnabled" to draft.likesEnabled,
                "published" to publishNow,
                "publishedAtMs" to if (publishNow) nowMs else 0L,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            try {
                db.collection("playContent").document(existingId).update(updates).await()
                Result.success(existingId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Result.failure(handleFirestoreError(e, OperationType.UPDATE, path))
            }
        }
    }

    suspend fun setPublishedStatus(
        contentId: String,
        publish: Boolean
    ): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable."))
        val path = "playContent/$contentId"
        val updates = mutableMapOf<String, Any>(
            "published" to publish,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (publish) {
            updates["publishedAtMs"] = System.currentTimeMillis()
        }
        return try {
            db.collection("playContent").document(contentId).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.UPDATE, path))
        }
    }

    suspend fun deleteContent(contentId: String): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud database unavailable."))
        val path = "playContent/$contentId"
        return try {
            db.collection("playContent").document(contentId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.DELETE, path))
        }
    }
}
