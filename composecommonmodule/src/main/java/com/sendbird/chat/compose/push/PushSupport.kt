package com.sendbird.chat.compose.push

import android.content.Context

/**
 * Push notifications in a sample app. Only the push notification samples receive pushes: they
 * need the google-services.json of a Firebase project, which the other samples don't have.
 */
interface PushSupport {
    /** True when the app shows notifications, so it asks for the notification permission. */
    val isEnabled: Boolean

    /** Called when the process starts, before any screen, because a push can start the process. */
    fun onAppCreated(context: Context) = Unit

    /** Registers this device's push token for the connected user. Called after every connect. */
    fun register() = Unit

    /** Removes this device's push token from the server. Called at logout and may throw. */
    suspend fun unregister() = Unit

    /** Called after logout, for example to remove the notifications of the user who left. */
    fun onSignedOut(context: Context) = Unit

    companion object {
        /** The intent extra with the URL of the channel to open, for notifications that open a chat. */
        const val EXTRA_CHANNEL_URL = "com.sendbird.chat.compose.CHANNEL_URL"
    }
}

/** For the samples without push notifications. */
object NoPushSupport : PushSupport {
    override val isEnabled: Boolean = false
}
