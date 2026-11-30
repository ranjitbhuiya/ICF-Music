package com.example.notifications

import android.util.Log
import com.example.IcfMusicApplication
import com.example.data.local.LocalNotificationEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class IcfFirebaseMessagingService : FirebaseMessagingService() {

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e("IcfFcmService", "Background FCM coroutine error", throwable)
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val app = applicationContext as? IcfMusicApplication ?: return
        serviceScope.launch {
            runCatching {
                val prefs = runCatching { app.preferencesStore.preferencesFlow.first() }.getOrNull()
                val enabled = prefs?.pushNotificationsEnabled ?: true
                // Always maintain topic subscription independently of Google Sign-In
                app.notificationCloudRepository.syncTopicSubscription(enabled)
                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return@launch
                app.notificationCloudRepository.registerDeviceToken(
                    uid = uid,
                    fcmToken = token,
                    notificationsEnabled = enabled
                )
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val app = applicationContext as? IcfMusicApplication ?: return

        val data = remoteMessage.data
        val rawId = data["notificationId"]?.takeIf { it.isNotBlank() }
            ?: remoteMessage.messageId?.takeIf { it.isNotBlank() }
            ?: "fcm_${UUID.randomUUID().toString().replace("-", "").take(16)}"

        val title = data["title"]?.takeIf { it.isNotBlank() }
            ?: remoteMessage.notification?.title?.takeIf { it.isNotBlank() }
            ?: "ICF Music"
        val message = data["message"]?.takeIf { it.isNotBlank() }
            ?: remoteMessage.notification?.body?.takeIf { it.isNotBlank() }
            ?: return

        val category = NotificationCategory.fromWire(data["category"])
        val imageUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(
            data["imageUrl"]?.takeIf { it.isNotBlank() }
                ?: remoteMessage.notification?.imageUrl?.toString()
        )
        val releaseVersion = data["releaseVersion"].orEmpty().take(NotificationConstants.MAX_VERSION_LENGTH)
        val updateInfo = data["updateInfo"].orEmpty().take(NotificationConstants.MAX_UPDATE_INFO_LENGTH)
        val updateUrl = NotificationUrlValidator.sanitizeOptionalHttpsUrl(data["updateUrl"])
        val createdAtMs = data["createdAtMs"]?.toLongOrNull() ?: System.currentTimeMillis()

        serviceScope.launch {
            runCatching {
                val prefs = runCatching { app.preferencesStore.preferencesFlow.first() }.getOrNull()
                val enabled = prefs?.pushNotificationsEnabled ?: true

                val entity = LocalNotificationEntity(
                    id = rawId,
                    title = title.take(NotificationConstants.MAX_TITLE_LENGTH),
                    message = message.take(NotificationConstants.MAX_MESSAGE_LENGTH),
                    category = category.wireValue,
                    imageUrl = imageUrl,
                    releaseVersion = releaseVersion,
                    updateInfo = updateInfo,
                    updateUrl = updateUrl,
                    targetTopic = NotificationConstants.BROADCAST_TOPIC,
                    deliveryStatus = DeliveryStatus.SENT.wireValue,
                    createdAtMs = createdAtMs,
                    receivedAtMs = System.currentTimeMillis(),
                    isRead = false,
                    isCleared = false
                )

                // Insert with IGNORE to prevent duplicate notifications
                val insertedRowId = app.database.notificationDao().insertIfAbsent(entity)
                if (insertedRowId != -1L && enabled) {
                    val bitmap = if (imageUrl.isNotBlank()) {
                        PushNotificationHelper.loadHttpsImageBitmap(imageUrl)
                    } else {
                        null
                    }
                    PushNotificationHelper.showSystemNotification(
                        context = applicationContext,
                        item = entity.toUiModel(),
                        optionalBitmap = bitmap
                    )
                }
            }
        }
    }
}
