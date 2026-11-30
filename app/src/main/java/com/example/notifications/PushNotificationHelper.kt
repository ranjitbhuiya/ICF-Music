package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.net.HttpURLConnection
import java.net.URL

object PushNotificationHelper {

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                val existing = manager.getNotificationChannel(NotificationConstants.ANNOUNCEMENTS_CHANNEL_ID)
                if (existing == null) {
                    val channel = NotificationChannel(
                        NotificationConstants.ANNOUNCEMENTS_CHANNEL_ID,
                        context.getString(R.string.notification_channel_announcements),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply {
                        description = context.getString(R.string.notification_channel_announcements_desc)
                        enableVibration(true)
                        setShowBadge(true)
                    }
                    manager.createNotificationChannel(channel)
                }
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showSystemNotification(
        context: Context,
        item: NotificationItem,
        optionalBitmap: Bitmap? = null
    ) {
        ensureNotificationChannel(context)
        if (!hasNotificationPermission(context)) return

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(NotificationConstants.EXTRA_OPEN_NOTIFICATION_ID, item.id)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            item.id.hashCode(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val categoryLabel = context.getString(item.category.labelRes)
        val subText = if (item.releaseVersion.isNotBlank()) {
            "$categoryLabel • v${item.releaseVersion}"
        } else {
            categoryLabel
        }

        val builder = NotificationCompat.Builder(context, NotificationConstants.ANNOUNCEMENTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_icf_music)
            .setContentTitle(item.title)
            .setContentText(item.message)
            .setSubText(subText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (optionalBitmap != null) {
            builder.setLargeIcon(optionalBitmap)
                .setStyle(
                    NotificationCompat.BigPictureStyle()
                        .bigPicture(optionalBitmap)
                        .bigLargeIcon(null as Bitmap?)
                        .setSummaryText(item.message)
                )
        } else {
            builder.setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(item.message)
            )
        }

        runCatching {
            NotificationManagerCompat.from(context).notify(
                item.id.hashCode(),
                builder.build()
            )
        }
    }

    fun loadHttpsImageBitmap(imageUrl: String): Bitmap? {
        if (imageUrl.isBlank() || !NotificationUrlValidator.isValidOptionalHttpsUrl(imageUrl)) {
            return null
        }
        return runCatching {
            val connection = (URL(imageUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 5000
                doInput = true
                instanceFollowRedirects = false
            }
            try {
                if (connection.responseCode == HttpURLConnection.HTTP_OK) {
                    val bytes = connection.inputStream.use { stream ->
                        val buffer = java.io.ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var total = 0
                        val maxBytes = 4 * 1024 * 1024 // 4 MB safety cap
                        while (true) {
                            val read = stream.read(chunk)
                            if (read <= 0) break
                            total += read
                            if (total > maxBytes) return@use null
                            buffer.write(chunk, 0, read)
                        }
                        buffer.toByteArray()
                    } ?: return null

                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                    var sampleSize = 1
                    val maxDim = 1024
                    while (bounds.outWidth / sampleSize > maxDim || bounds.outHeight / sampleSize > maxDim) {
                        sampleSize *= 2
                    }
                    val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                } else {
                    null
                }
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }
}
