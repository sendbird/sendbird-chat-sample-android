package com.sendbird.chat.sample.groupchannel.push.compose.push

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.sendbird.android.ktx.extension.push.awaitUnregisterHandler
import com.sendbird.android.push.SendbirdPushHelper
import com.sendbird.chat.compose.push.PushSupport
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Push notifications through Firebase Cloud Messaging. The SDK receives the FCM messages in its own
 * messaging service and passes them to the [SamplePushHandler] registered here.
 */
class FcmPushSupport : PushSupport {

    /** False without a google-services.json, because Firebase is then not initialized. */
    private var isFirebaseReady = false

    override val isEnabled: Boolean get() = isFirebaseReady

    override fun onAppCreated(context: Context) {
        isFirebaseReady = FirebaseApp.getApps(context).isNotEmpty()
        if (!isFirebaseReady) {
            Log.w(TAG, "Firebase is not set up. Add the google-services.json of your Firebase project to this module.")
            return
        }
        Notifications.createChannel(context)
        // A push can start the process, and the SDK drops a push that arrives before a handler is
        // registered, so this must happen before Application.onCreate returns.
        register()
    }

    /**
     * sendbird-chat-ktx has no coroutine version of `registerHandler`. The SDK fetches the token
     * itself and registers it right away when connected, or after the next connect.
     */
    override fun register() {
        if (isFirebaseReady) SendbirdPushHelper.registerHandler(SamplePushHandler())
    }

    /**
     * Throws when removing the token fails, for example while disconnected. The SDK then keeps the
     * handler registered. It first asks FCM for the token again and has no timeout of its own, so the
     * wait is bounded here.
     */
    override suspend fun unregister() {
        if (!isFirebaseReady) return
        val completed = withTimeoutOrNull(UNREGISTER_TIMEOUT_MILLIS) {
            SendbirdPushHelper.awaitUnregisterHandler()
            true
        }
        checkNotNull(completed) { "Unregistering the push token timed out." }
    }

    override fun onSignedOut(context: Context) {
        Notifications.cancelAll(context)
    }

    private companion object {
        const val TAG = "FcmPushSupport"
        const val UNREGISTER_TIMEOUT_MILLIS = 5_000L
    }
}
