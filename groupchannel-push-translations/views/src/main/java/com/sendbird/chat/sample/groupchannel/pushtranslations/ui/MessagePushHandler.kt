package com.sendbird.chat.sample.groupchannel.pushtranslations.ui

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.RemoteMessage
import com.sendbird.android.SendbirdChat
import com.sendbird.android.push.SendbirdPushHandler
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

/**
 * Shows a notification for each Sendbird push, with the message translated into the language of the
 * device when the push has that translation. The SDK declares its own FirebaseMessagingService and
 * passes the pushes to the handler registered with SendbirdPushHelper.registerHandler(). It drops a
 * push while the app is in the foreground and connected, because the message arrives over the
 * connection then. See [SendbirdPushHandler.alwaysReceiveMessage].
 */
class MessagePushHandler : SendbirdPushHandler() {

    override fun onMessageReceived(context: Context, remoteMessage: RemoteMessage) {
        val payload = remoteMessage.data[KEY_SENDBIRD] ?: return
        // Logout does not wait for a failed token unregistration, so pushes for the previous user
        // can still arrive.
        if (SharedPreferenceUtils.userId.isNullOrBlank()) return

        try {
            val sendbird = JSONObject(payload)
            val title = sendbird.stringOrEmpty("push_title").ifBlank { sendbird.getJSONObject("channel").stringOrEmpty("name") }
            // The translations hold the message in each preferred language of the user (MainViewModel sets them).
            val translation = sendbird.optJSONObject("translations")?.stringOrEmpty(Locale.getDefault().language).orEmpty()
            // The top-level message is formatted by the push template, for example with the sender's name.
            val text = translation.ifBlank { remoteMessage.data[KEY_MESSAGE].orEmpty() }.ifBlank { sendbird.stringOrEmpty("message") }
            // Updates the delivery receipt of the sender, also without a connection.
            SendbirdChat.markAsDelivered(remoteMessage.data)
            val channelUrl = sendbird.getJSONObject("channel").stringOrEmpty("channel_url")
            sendNotification(context, channelUrl, title, text)
        } catch (e: JSONException) {
            Log.w(TAG, "Unexpected push payload.", e)
        }
    }

    private companion object {
        const val TAG = "MessagePushHandler"
        const val KEY_SENDBIRD = "sendbird"
        const val KEY_MESSAGE = "message"
    }
}

/** [JSONObject.optString] returns "null" for a JSON null. */
private fun JSONObject.stringOrEmpty(key: String): String = if (isNull(key)) "" else optString(key)
