package com.sendbird.chat.sample.groupchannel.pushtranslations.ui

import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.firebase.FirebaseApp
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.PushRequestCompleteHandler
import com.sendbird.android.push.SendbirdPushHelper
import com.sendbird.chat.module.ui.base.BaseApplication
import com.sendbird.chat.module.utils.SharedPreferenceUtils

class PushTranslationsApplication : BaseApplication() {

    /** False without a google-services.json, because Firebase is then not initialized (see the README). */
    var isFirebaseReady = false
        private set

    override fun onCreate() {
        super.onCreate()
        isFirebaseReady = FirebaseApp.getApps(this).isNotEmpty()
        if (!isFirebaseReady) {
            Log.w(TAG, "Firebase is not set up. Add the google-services.json of your Firebase project to this module.")
            return
        }
        createNotificationChannel(this)
        // A push can start the process, and the SDK drops a push that arrives before a handler is
        // registered, so this must happen before onCreate() returns.
        if (!SharedPreferenceUtils.userId.isNullOrBlank()) registerPushHandler()
    }

    /**
     * Registers the FCM push handler and this device's token for the current user. The SDK keeps
     * the handler only in memory, so call it on every app start while logged in and after login.
     * When not connected yet, the SDK registers the token once the connection is made.
     */
    fun registerPushHandler() {
        if (isFirebaseReady) SendbirdPushHelper.registerHandler(MessagePushHandler())
    }

    /**
     * SendbirdPushHelper.unregisterHandler() first asks FCM for the token again and has no timeout
     * of its own, so logout waits for it only a few seconds. A token left registered keeps receiving
     * pushes, which MessagePushHandler drops while logged out.
     */
    override fun unregisterPushToken(onFinished: () -> Unit) {
        cancelNotifications(this)
        if (!isFirebaseReady) {
            onFinished()
            return
        }
        val mainHandler = Handler(Looper.getMainLooper())
        var finished = false
        val finish = {
            if (!finished) {
                finished = true
                mainHandler.removeCallbacksAndMessages(null)
                onFinished()
            }
        }
        mainHandler.postDelayed({ finish() }, UNREGISTER_TIMEOUT_MILLIS)
        SendbirdPushHelper.unregisterHandler(false, object : PushRequestCompleteHandler {
            override fun onComplete(isRegistered: Boolean, token: String?) {
                mainHandler.post { finish() }
            }

            override fun onError(e: SendbirdException) {
                Log.w(TAG, "Unregistering the push token failed.", e)
                mainHandler.post { finish() }
            }
        })
    }

    private companion object {
        const val TAG = "PushTranslationsApp"
        const val UNREGISTER_TIMEOUT_MILLIS = 5_000L
    }
}
