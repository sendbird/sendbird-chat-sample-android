package com.sendbird.chat.sample.groupchannel.useronline.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

enum class ConnectionStatus { Online, Connecting, Reconnecting, Offline }

/** Shows whether the current user is connected, as the connection handler reports it. */
class UserOnlineCustomization : SampleCustomization() {

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        val status by rememberConnectionStatus()
        ConnectionStatusLabel(status, Modifier.padding(end = 4.dp))
    }

    /** Over the messages of a chat while the user is not connected. */
    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        val status by rememberConnectionStatus()
        val text = when (status) {
            ConnectionStatus.Online, ConnectionStatus.Connecting -> return
            ConnectionStatus.Reconnecting -> stringResource(R.string.reconnecting_banner)
            ConnectionStatus.Offline -> stringResource(R.string.offline_banner)
        }
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

@Composable
private fun rememberConnectionStatus() =
    remember { connectionStatuses() }.collectAsStateWithLifecycle(initialValue = currentConnectionStatus())

@Composable
private fun ConnectionStatusLabel(status: ConnectionStatus, modifier: Modifier = Modifier) {
    val (label, color) = when (status) {
        ConnectionStatus.Online -> R.string.status_online to MaterialTheme.colorScheme.primary
        ConnectionStatus.Connecting -> R.string.status_connecting to MaterialTheme.colorScheme.outline
        ConnectionStatus.Reconnecting -> R.string.status_reconnecting to MaterialTheme.colorScheme.outline
        ConnectionStatus.Offline -> R.string.status_offline to MaterialTheme.colorScheme.error
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        StatusDot(color)
        Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun StatusDot(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

private fun currentConnectionStatus(): ConnectionStatus = when (SendbirdChat.connectionState) {
    ConnectionState.OPEN -> ConnectionStatus.Online
    ConnectionState.CONNECTING -> ConnectionStatus.Connecting
    ConnectionState.CLOSED -> ConnectionStatus.Offline
}

/** The connection status after each event of the connection handler. */
private fun connectionStatuses(): Flow<ConnectionStatus> = callbackFlow {
    val handlerId = "connection-${UUID.randomUUID()}"
    // The state may have changed between the first composition and the handler being added.
    trySend(currentConnectionStatus())
    SendbirdChat.addConnectionHandler(handlerId, object : ConnectionHandler {
        override fun onConnected(userId: String) {
            trySend(ConnectionStatus.Online)
        }

        override fun onDisconnected(userId: String) {
            trySend(ConnectionStatus.Offline)
        }

        override fun onReconnectStarted() {
            trySend(ConnectionStatus.Reconnecting)
        }

        override fun onReconnectSucceeded() {
            trySend(ConnectionStatus.Online)
        }

        override fun onReconnectFailed() {
            trySend(ConnectionStatus.Offline)
        }
    })
    awaitClose { SendbirdChat.removeConnectionHandler(handlerId) }
}
