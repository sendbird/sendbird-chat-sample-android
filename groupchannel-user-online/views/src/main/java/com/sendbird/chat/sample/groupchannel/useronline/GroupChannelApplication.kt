package com.sendbird.chat.sample.groupchannel.useronline

import com.sendbird.android.SendbirdChat
import com.sendbird.android.handler.ConnectionHandler
import com.sendbird.chat.module.ui.base.BaseApplication
import com.sendbird.chat.module.utils.showToast

/**
 * Shows every change of the connection of the current user, on any screen. The handler stays for
 * the lifetime of the app, and the SDK calls it on the main thread.
 */
class GroupChannelApplication : BaseApplication() {

    /** The SDK can't take a handler before init has started it. */
    override fun onSdkReady() {
        SendbirdChat.addConnectionHandler(CONNECTION_HANDLER_ID, object : ConnectionHandler {
            override fun onConnected(userId: String) {
                showToast(R.string.connected_msg)
            }

            /** Called once logged out, by disconnect() or by the server, but not when the app goes to the background. */
            override fun onDisconnected(userId: String) {
                showToast(R.string.disconnected_msg)
            }

            /** Also called on a return from the background, where the SDK disconnects by itself after a while. */
            override fun onReconnectStarted() {
                showToast(R.string.reconnecting_msg)
            }

            override fun onReconnectSucceeded() {
                showToast(R.string.reconnected_msg)
            }

            /** The SDK tries again by itself once the network comes back or the app returns to the foreground. */
            override fun onReconnectFailed() {
                showToast(R.string.reconnect_failed_msg)
            }
        })
    }

    private companion object {
        const val CONNECTION_HANDLER_ID = "CONNECTION_STATE_TOASTS"
    }
}
