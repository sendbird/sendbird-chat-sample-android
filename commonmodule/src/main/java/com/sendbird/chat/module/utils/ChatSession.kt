package com.sendbird.chat.module.utils

import android.content.Context
import androidx.annotation.MainThread
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdError
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.ConnectionHandler
import com.sendbird.chat.module.ui.base.BaseApplication
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

/** The session of the saved user, shared by every screen. */
object ChatSession {

    /**
     * The connect errors for which the SDK does not log in with the user cached on this device
     * (isClearUserDataErrorCode in sendbird-auth). Trying again cannot help.
     */
    private val REJECTED_USER_ERRORS = setOf(
        SendbirdError.ERR_USER_DEACTIVATED,
        SendbirdError.ERR_USER_NOT_EXIST,
        SendbirdError.ERR_INVALID_TOKEN,
        SendbirdError.ERR_SESSION_TOKEN_REVOKED,
    )

    /** The errors of the connection, the network or a busy server. Trying again later can help. */
    private val TEMPORARY_ERRORS = setOf(
        SendbirdError.ERR_CONNECTION_REQUIRED,
        SendbirdError.ERR_NETWORK,
        SendbirdError.ERR_NETWORK_ROUTING_ERROR,
        SendbirdError.ERR_ACK_TIMEOUT,
        SendbirdError.ERR_WEBSOCKET_CONNECTION_CLOSED,
        SendbirdError.ERR_WEBSOCKET_CONNECTION_CLOSED_AFTER_DNS_FALLBACK,
        SendbirdError.ERR_WEBSOCKET_CONNECTION_FAILED,
        SendbirdError.ERR_CONNECTION_DELAYED,
        SendbirdError.ERR_INTERNAL_SERVER_ERROR,
        SendbirdError.ERR_RATE_LIMIT_EXCEEDED,
    )

    // Touched only on the main thread, where the SDK calls back by default.
    private val actionsWaitingForLogin = mutableListOf<(loggedIn: Boolean) -> Unit>()

    private val _rejections = MutableSharedFlow<SendbirdException>(extraBufferCapacity = 1)

    /**
     * Emits when [runWhenLoggedIn] could not log in again with the saved user because the server
     * rejected it (see [isRejected]). The saved user is forgotten by then, so the app must show the
     * sign-up screen. The splash screen handles its own login.
     */
    val rejections: SharedFlow<SendbirdException> = _rejections.asSharedFlow()

    /** True when logging in again with the saved user cannot succeed. */
    fun isRejected(e: SendbirdException?): Boolean = e != null && e.code in REJECTED_USER_ERRORS

    /** True when the same request can succeed later, such as once connected again. */
    fun isTemporary(e: SendbirdException?): Boolean = e != null && e.code in TEMPORARY_ERRORS

    /**
     * Runs [action] once the SDK has a current user, right away in most cases, and tells it whether
     * the login succeeded.
     *
     * The current user is missing when the system restored a screen after it had stopped the
     * process in the background, because the splash screen that logs in did not run. This logs in
     * with the saved user then. Callers that come while that login is in progress wait for it.
     *
     * With local caching, connect() also returns the user while offline when the user has connected
     * on this device before. It reports the error too, and the SDK keeps connecting by itself. Only
     * a missing user means that the login failed. When the server rejected the saved user, this
     * also forgets the user and emits [rejections].
     */
    @MainThread
    fun runWhenLoggedIn(action: (loggedIn: Boolean) -> Unit) {
        if (SendbirdChat.currentUser != null) {
            action(true)
            return
        }
        val userId = SharedPreferenceUtils.userId
        if (userId.isNullOrBlank()) {
            action(false)
            return
        }

        actionsWaitingForLogin += action
        if (actionsWaitingForLogin.size > 1) return

        SendbirdChat.connect(userId) { user, e ->
            if (user == null && e != null && isRejected(e)) {
                SharedPreferenceUtils.clear()
                _rejections.tryEmit(e)
            }
            val actions = actionsWaitingForLogin.toList()
            actionsWaitingForLogin.clear()
            actions.forEach { it(user != null) }
        }
    }

    /**
     * Emits false once the SDK has a current user (see [runWhenLoggedIn]), then true after each
     * reconnection. Ends without emitting when the login fails, so a caller that collects again,
     * such as on its next resume, tries the login again.
     *
     * Channel events are not delivered while disconnected, so collectors load what they show again
     * on a reconnection. After a login with the cached user while offline, the SDK reports its first
     * successful connection as a reconnection too.
     */
    fun connections(): Flow<Boolean> = callbackFlow {
        val handlerId = "CONNECTION_HANDLER_${UUID.randomUUID()}"
        SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
            override fun onConnected(userId: String) = Unit
            override fun onDisconnected(userId: String) = Unit
            override fun onReconnectStarted() = Unit
            override fun onReconnectFailed() = Unit
            override fun onReconnectSucceeded() {
                trySend(true)
            }
        })

        runWhenLoggedIn { loggedIn -> if (loggedIn) trySend(false) else close() }

        awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
    }

    /**
     * Keeps the connection open while another app's activity is in front, such as a picker.
     * Otherwise the SDK disconnects as if this app went to the background.
     */
    fun keepConnectedInBackground(keep: Boolean) {
        SendbirdChat.autoBackgroundDetection = !keep
    }

    /**
     * Unregisters this device's push token, then disconnects, which also deletes the local cache of
     * the user, and forgets the user. Logout completes even when the token cannot be unregistered.
     */
    fun logout(context: Context, onLoggedOut: () -> Unit) {
        val appContext = context.applicationContext
        val application = appContext as? BaseApplication
        val disconnect = {
            SendbirdChat.disconnect {
                SharedPreferenceUtils.clear()
                // The local cache is gone, so no pending or failed message needs a copy any more.
                UploadCopies.deleteAll(appContext)
                onLoggedOut()
            }
        }
        if (application != null) application.unregisterPushToken(disconnect) else disconnect()
    }
}
