package com.example.quickshare

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class QuickShareNotificationHelper(private val context: Context) {

    companion object {
        private const val CHANNEL_ID = "icf_quick_share_channel"
        private const val NOTIFICATION_ID_COMPLETE = 4102
    }

    init {
        ensureChannel()
    }

    private fun ensureChannel() {
        runCatching {
            val localized = com.example.localization.LanguageManager.wrapContext(context)
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                localized.getString(R.string.notification_channel_quick_share),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = localized.getString(R.string.notification_channel_quick_share_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun notifyTransferComplete(
        direction: TransferDirection,
        peerName: String,
        completedCount: Int,
        totalBytes: Long
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureChannel()
        val localized = com.example.localization.LanguageManager.wrapContext(context)
        val title = if (direction == TransferDirection.SENT) {
            localized.getString(R.string.qs_notif_sent_title, completedCount)
        } else {
            localized.getString(R.string.qs_notif_received_title, completedCount)
        }
        val formattedSize = QuickShareUtils.formatFileSize(totalBytes)
        val body = if (direction == TransferDirection.SENT) {
            localized.getString(R.string.qs_notif_sent_body, formattedSize, peerName)
        } else {
            localized.getString(R.string.qs_notif_received_body, formattedSize, peerName)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID_COMPLETE,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_icf_music)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_COMPLETE, notification)
        }
    }
}
