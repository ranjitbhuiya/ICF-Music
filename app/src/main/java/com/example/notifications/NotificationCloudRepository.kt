package com.example.notifications

import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.example.data.local.AppPreferencesStore
import com.example.data.local.LocalNotificationEntity
import com.example.data.local.NotificationDao
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.messaging.messaging
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import java.util.UUID

class NotificationCloudRepository(
    private val context: Context,
    private val notificationDao: NotificationDao,
    private val preferencesStore: AppPreferencesStore
) {

    private fun firestoreOrNull(): FirebaseFirestore? = runCatching {
        val dbId = context.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }.getOrNull()

    suspend fun syncTopicSubscription(enabled: Boolean): Result<Unit> {
        return runCatching {
            val messaging = Firebase.messaging
            if (enabled) {
                messaging.subscribeToTopic(NotificationConstants.BROADCAST_TOPIC).await()
            } else {
                messaging.unsubscribeFromTopic(NotificationConstants.BROADCAST_TOPIC).await()
            }
            Unit
        }
    }

    suspend fun registerCurrentDeviceToken(
        uid: String,
        notificationsEnabled: Boolean
    ): Result<Unit> {
        val token = runCatching { Firebase.messaging.token.await() }.getOrNull()
        if (token.isNullOrBlank() || token.length < 16) {
            return Result.success(Unit)
        }
        return registerDeviceToken(uid, token, notificationsEnabled)
    }

    suspend fun registerDeviceToken(
        uid: String,
        fcmToken: String,
        notificationsEnabled: Boolean
    ): Result<Unit> {
        val db = firestoreOrNull() ?: return Result.failure(IllegalStateException("Firestore unavailable"))
        if (uid.isBlank() || fcmToken.length < 16 || fcmToken.length > 512) {
            return Result.failure(IllegalArgumentException("Invalid token or user ID"))
        }

        val deviceId = preferencesStore.getOrCreateDeviceInstallId()
        val path = "users/$uid/fcmTokens/$deviceId"
        return try {
            val payload = mapOf(
                "token" to fcmToken,
                "userId" to uid,
                "deviceId" to deviceId,
                "appVersion" to BuildConfig.VERSION_NAME.take(32),
                "platform" to "android",
                "subscribedTopic" to if (notificationsEnabled) NotificationConstants.BROADCAST_TOPIC else "",
                "notificationsEnabled" to notificationsEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("users")
                .document(uid)
                .collection("fcmTokens")
                .document(deviceId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.WRITE, path))
        }
    }

    suspend fun verifyOwnerAccess(
        uid: String?,
        email: String?,
        emailVerified: Boolean
    ): Boolean {
        if (uid.isNullOrBlank()) return false
        if (OwnerAuthManager.isVerifiedOwnerEmail(email, emailVerified)) {
            return true
        }
        val db = firestoreOrNull() ?: return false
        val path = "admins/$uid"
        return try {
            val snap = db.collection("admins").document(uid).get().await()
            snap.exists()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            handleFirestoreError(e, OperationType.GET, path)
            false
        }
    }

    fun observePublishedAnnouncements(signedInUid: String): Flow<List<CloudAnnouncement>> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || signedInUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = db.collection("announcements")
            .whereEqualTo("published", true)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(handleFirestoreError(error, OperationType.LIST, "announcements"))
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                CloudAnnouncement::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }
                    ?.sortedByDescending { it.createdAt?.time ?: 0L }
                    .orEmpty()
                trySend(items)
            }

        awaitClose { registration.remove() }
    }.catch { error ->
        val cause = error.cause
        if (cause is FirebaseFirestoreException) {
            handleFirestoreError(cause, OperationType.LIST, "announcements")
        }
        emit(emptyList())
    }

    fun observeAdminAnnouncements(signedInUid: String): Flow<List<CloudAnnouncement>> = callbackFlow {
        val db = firestoreOrNull()
        if (db == null || signedInUid.isBlank()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val registration = db.collection("announcements")
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(handleFirestoreError(error, OperationType.LIST, "announcements"))
                    return@addSnapshotListener
                }
                val items = snapshot?.documents
                    ?.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(
                                CloudAnnouncement::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                        }.getOrNull()
                    }
                    .orEmpty()
                trySend(items)
            }

        awaitClose { registration.remove() }
    }.catch { error ->
        val cause = error.cause
        if (cause is FirebaseFirestoreException) {
            handleFirestoreError(cause, OperationType.LIST, "announcements")
        }
        emit(emptyList())
    }

    suspend fun syncAnnouncementsToLocal(
        announcements: List<CloudAnnouncement>,
        notifyForNewlyArrived: Boolean
    ): List<NotificationItem> {
        val newlyInserted = mutableListOf<NotificationItem>()
        for (cloud in announcements) {
            if (cloud.id.isBlank() || cloud.title.isBlank() || cloud.message.isBlank()) continue
            val createdMs = cloud.createdAt?.time ?: System.currentTimeMillis()
            val safeImageUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(cloud.imageUrl)
            val safeUpdateUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(cloud.updateUrl)

            val entity = LocalNotificationEntity(
                id = cloud.id,
                title = cloud.title.take(NotificationConstants.MAX_TITLE_LENGTH),
                message = cloud.message.take(NotificationConstants.MAX_MESSAGE_LENGTH),
                category = NotificationCategory.fromWire(cloud.category).wireValue,
                imageUrl = safeImageUrl,
                releaseVersion = cloud.releaseVersion.take(NotificationConstants.MAX_VERSION_LENGTH),
                updateInfo = cloud.updateInfo.take(NotificationConstants.MAX_UPDATE_INFO_LENGTH),
                updateUrl = safeUpdateUrl,
                targetTopic = NotificationConstants.BROADCAST_TOPIC,
                deliveryStatus = DeliveryStatus.fromWire(cloud.deliveryStatus).wireValue,
                createdAtMs = createdMs,
                receivedAtMs = System.currentTimeMillis(),
                isRead = false,
                isCleared = false
            )

            val insertedRow = notificationDao.insertIfAbsent(entity)
            if (insertedRow != -1L) {
                if (notifyForNewlyArrived) {
                    newlyInserted.add(entity.toUiModel())
                }
            } else {
                notificationDao.updateMetadata(
                    id = entity.id,
                    title = entity.title,
                    message = entity.message,
                    category = entity.category,
                    imageUrl = entity.imageUrl,
                    releaseVersion = entity.releaseVersion,
                    updateInfo = entity.updateInfo,
                    updateUrl = entity.updateUrl,
                    deliveryStatus = entity.deliveryStatus,
                    createdAtMs = entity.createdAtMs
                )
            }
        }
        return newlyInserted
    }

    suspend fun publishAnnouncement(
        draft: NotificationComposeDraft,
        authorUid: String,
        authorEmail: String
    ): Result<String> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud service unavailable"))

        val title = draft.title.trim()
        val message = draft.message.trim()
        val imageUrl = draft.imageUrl.trim()
        val releaseVersion = draft.releaseVersion.trim()
        val updateInfo = draft.updateInfo.trim()
        val updateUrl = draft.updateUrl.trim()

        if (title.isEmpty() || title.length > NotificationConstants.MAX_TITLE_LENGTH) {
            return Result.failure(IllegalArgumentException("Title must be 1–${NotificationConstants.MAX_TITLE_LENGTH} characters."))
        }
        if (message.isEmpty() || message.length > NotificationConstants.MAX_MESSAGE_LENGTH) {
            return Result.failure(IllegalArgumentException("Message must be 1–${NotificationConstants.MAX_MESSAGE_LENGTH} characters."))
        }
        if (!NotificationUrlValidator.isValidOptionalHttpsUrl(imageUrl)) {
            return Result.failure(IllegalArgumentException("Notification image must be a valid https:// URL."))
        }
        if (!NotificationUrlValidator.isValidOptionalHttpsUrl(updateUrl)) {
            return Result.failure(IllegalArgumentException("Official update link must be a valid https:// URL."))
        }
        if (releaseVersion.length > NotificationConstants.MAX_VERSION_LENGTH) {
            return Result.failure(IllegalArgumentException("App version must be ${NotificationConstants.MAX_VERSION_LENGTH} characters or fewer."))
        }
        if (updateInfo.length > NotificationConstants.MAX_UPDATE_INFO_LENGTH) {
            return Result.failure(IllegalArgumentException("Update details must be ${NotificationConstants.MAX_UPDATE_INFO_LENGTH} characters or fewer."))
        }

        val scheduledAtMs = if (draft.scheduleEnabled && draft.scheduleDelayMinutes > 0) {
            System.currentTimeMillis() + (draft.scheduleDelayMinutes.toLong() * 60_000L)
        } else {
            0L
        }
        val isScheduled = scheduledAtMs > System.currentTimeMillis()
        val deliveryStatus = if (isScheduled) DeliveryStatus.SCHEDULED else DeliveryStatus.QUEUED
        val docId = "notif_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(8)}"
        val path = "announcements/$docId"

        val payload = mapOf(
            "title" to title,
            "message" to message,
            "category" to draft.category.wireValue,
            "imageUrl" to imageUrl,
            "releaseVersion" to releaseVersion,
            "updateInfo" to updateInfo,
            "updateUrl" to updateUrl,
            "targetTopic" to NotificationConstants.BROADCAST_TOPIC,
            "deliveryStatus" to deliveryStatus.wireValue,
            "published" to !isScheduled,
            "authorUid" to authorUid,
            "authorEmail" to authorEmail,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
            "scheduledAtMs" to scheduledAtMs,
            "deliveredCount" to 0L,
            "failedTokenCount" to 0L
        ).filterValues { it != null }

        return try {
            db.collection("announcements").document(docId).set(payload).await()
            Result.success(docId)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.CREATE, path))
        }
    }

    suspend fun deleteAnnouncement(notificationId: String): Result<Unit> {
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("Cloud service unavailable"))
        val path = "announcements/$notificationId"
        return try {
            db.collection("announcements").document(notificationId).delete().await()
            notificationDao.deleteById(notificationId)
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(handleFirestoreError(e, OperationType.DELETE, path))
        }
    }
}
