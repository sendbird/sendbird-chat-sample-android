package com.sendbird.chat.sample.groupchannel.pushtranslations.compose.push

import android.content.Context
import android.util.Log
import com.google.firebase.messaging.RemoteMessage
import com.sendbird.android.SendbirdChat
import com.sendbird.android.push.SendbirdPushHandler
import com.sendbird.chat.compose.SampleApplication
import kotlinx.coroutines.runBlocking
import org.json.JSONException
import org.json.JSONObject
import java.util.Locale

/**
 * Shows a notification for each Sendbird push, with the message translated into the language of the
 * device when the push has that translation. The SDK drops a push while the app is in the
 * foreground and connected, because the message already arrives over the socket. See
 * [SendbirdPushHandler.alwaysReceiveMessage].
 */
class SamplePushHandler : SendbirdPushHandler() {

    override fun onMessageReceived(context: Context, remoteMessage: RemoteMessage) {
        val push = parse(remoteMessage.data) ?: return
        // FCM calls this on a background thread, so a blocking DataStore read is fine here.
        val settings = runBlocking {
            (context.applicationContext as SampleApplication).container.preferences.current()
        }
        // A failed unregister at logout can leave the handler and the server token in place.
        if (!settings.isLoggedIn) return

        // Updates the delivery receipt of the sender, also without a connection.
        SendbirdChat.markAsDelivered(remoteMessage.data) { e ->
            if (e != null) Log.w(TAG, "markAsDelivered failed", e)
        }
        Notifications.show(context, push, showPreview = settings.showPreviews)
    }

    private fun parse(data: Map<String, String>): PushMessage? {
        val payload = data[KEY_SENDBIRD] ?: return null
        return try {
            val sendbird = JSONObject(payload)
            val channel = sendbird.getJSONObject("channel")
            // The translations hold the message text in each preferred language of the user.
            val translation = sendbird.optJSONObject("translations")?.stringOrEmpty(Locale.getDefault().language).orEmpty()
            PushMessage(
                channelUrl = channel.getString("channel_url"),
                title = sendbird.stringOrEmpty("push_title").ifBlank { channel.stringOrEmpty("name") },
                // The top-level message is formatted by the push template, for example with the sender's name.
                text = translation.ifBlank { data[KEY_MESSAGE].orEmpty() }.ifBlank { sendbird.stringOrEmpty("message") },
            )
        } catch (e: JSONException) {
            Log.w(TAG, "Unexpected push payload", e)
            null
        }
    }

    private companion object {
        const val TAG = "SamplePushHandler"
        const val KEY_SENDBIRD = "sendbird"
        const val KEY_MESSAGE = "message"
    }
}

data class PushMessage(val channelUrl: String, val title: String, val text: String)

/** [JSONObject.optString] returns "null" for a JSON null. */
private fun JSONObject.stringOrEmpty(key: String): String = if (isNull(key)) "" else optString(key)
