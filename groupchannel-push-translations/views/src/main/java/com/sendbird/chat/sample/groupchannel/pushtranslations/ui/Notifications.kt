package com.sendbird.chat.sample.groupchannel.pushtranslations.ui

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.sample.groupchannel.pushtranslations.R

private const val CHANNEL_ID = "channel_id"
private const val NOTIFICATION_ID = 1

fun createNotificationChannel(context: Context) {
    val channel = NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
        .setName(context.getString(R.string.channel_name))
        .setDescription(context.getString(R.string.channel_description))
        .build()
    NotificationManagerCompat.from(context).createNotificationChannel(channel)
}

/** A tap opens the app. Each channel shows its latest message, so messages of other channels stay. */
fun sendNotification(context: Context, channelUrl: String, messageTitle: String?, messageBody: String) {
    // From Android 13 the user grants this permission. MainActivity asks for it.
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    val pendingIntent = launchIntent?.let {
        PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
    val notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(CommonR.drawable.ic_logo_symbol)
        .setColor("#7469C4".toColorInt())
        .setLargeIcon(BitmapFactory.decodeResource(context.resources, CommonR.drawable.ic_logo_horizontal))
        .setContentTitle(messageTitle)
        .setContentText(messageBody)
        .setContentIntent(pendingIntent)
        .setAutoCancel(true)
        .build()
    try {
        NotificationManagerCompat.from(context).notify(channelUrl, NOTIFICATION_ID, notification)
    } catch (e: SecurityException) {
        // The user revoked the notification permission after the check above.
    }
}

fun cancelNotifications(context: Context) {
    NotificationManagerCompat.from(context).cancelAll()
}
