package com.sendbird.chat.sample.openchannel.useronline.compose

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.android.ConnectionState
import com.sendbird.android.SendbirdChat
import com.sendbird.android.handler.ConnectionHandler
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop

/** Shows whether the current user is connected, from the connection handler of the SDK. */
class UserOnlineCustomization : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        ConnectionStatusLabel()
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        ConnectionStatusLabel()
    }

    /** Reports each change of the connection, like the toasts of the views app. */
    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        val messages = ConnectionStatus.entries.associateWith { stringResource(it.message) }
        LaunchedEffect(chat) {
            // The first value is the status when the chat opens, not a change.
            connectionStatus().drop(1).collect { chat.showMessage(messages.getValue(it)) }
        }
    }
}

enum class ConnectionStatus(@StringRes val label: Int, @StringRes val message: Int) {
    Online(R.string.status_online, R.string.connected),
    Connecting(R.string.status_connecting, R.string.reconnecting),
    Offline(R.string.status_offline, R.string.disconnected),
}

@Composable
private fun ConnectionStatusLabel() {
    val flow = remember { connectionStatus() }
    val status by flow.collectAsStateWithLifecycle(SendbirdChat.connectionState.toStatus())
    val color = when (status) {
        ConnectionStatus.Online -> Color(0xFF2E7D32)
        ConnectionStatus.Connecting -> MaterialTheme.colorScheme.tertiary
        ConnectionStatus.Offline -> MaterialTheme.colorScheme.error
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(horizontal = 8.dp),
    ) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Text(stringResource(status.label), style = MaterialTheme.typography.labelMedium)
    }
}

/** The status of the connection now, then after each connection event. */
private fun connectionStatus(): Flow<ConnectionStatus> = callbackFlow {
    val handlerId = "user-online-${UUID.randomUUID()}"
    SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
        override fun onConnected(userId: String) {
            trySend(ConnectionStatus.Online)
        }

        override fun onDisconnected(userId: String) {
            trySend(ConnectionStatus.Offline)
        }

        override fun onReconnectStarted() {
            trySend(ConnectionStatus.Connecting)
        }

        override fun onReconnectSucceeded() {
            trySend(ConnectionStatus.Online)
        }

        override fun onReconnectFailed() {
            trySend(ConnectionStatus.Offline)
        }
    })
    // Read after adding the handler, so that no change is missed in between.
    trySend(SendbirdChat.connectionState.toStatus())
    awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
}.distinctUntilChanged()

private fun ConnectionState.toStatus(): ConnectionStatus = when (this) {
    ConnectionState.OPEN -> ConnectionStatus.Online
    ConnectionState.CONNECTING -> ConnectionStatus.Connecting
    ConnectionState.CLOSED -> ConnectionStatus.Offline
}
