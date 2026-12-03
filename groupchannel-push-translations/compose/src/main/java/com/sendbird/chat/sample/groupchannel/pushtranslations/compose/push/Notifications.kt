package com.sendbird.chat.sample.groupchannel.pushtranslations.compose.push

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sendbird.chat.compose.SampleActivity
import com.sendbird.chat.compose.push.PushSupport
import com.sendbird.chat.sample.groupchannel.pushtranslations.compose.R
import com.sendbird.chat.compose.R as CommonR

object Notifications {
    private const val CHANNEL_ID = "messages"

    fun createChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_HIGH)
            .setName(context.getString(CommonR.string.notification_channel_name))
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    /** One notification per channel. A tap opens the channel. */
    fun show(context: Context, push: PushMessage, showPreview: Boolean) {
        if (!canPostNotifications(context)) return

        val intent = Intent(context, SampleActivity::class.java)
            .putExtra(PushSupport.EXTRA_CHANNEL_URL, push.channelUrl)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pendingIntent = PendingIntent.getActivity(
            context,
            push.channelUrl.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(CommonR.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, CommonR.color.notification_accent))
            .setContentTitle(push.title.ifBlank { context.getString(R.string.app_name) })
            .setContentText(if (showPreview) push.text else context.getString(CommonR.string.notification_hidden_preview))
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(push.channelUrl.hashCode(), notification)
        } catch (e: SecurityException) {
            // The user revoked the notification permission after the check above.
        }
    }

    fun cancelAll(context: Context) {
        NotificationManagerCompat.from(context).cancelAll()
    }

    private fun canPostNotifications(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
}
