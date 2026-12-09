package com.sendbird.chat.sample.openchannel.freeze.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.handler.OpenChannelHandler
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitRefresh
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.openlist.OpenChannelItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/** Marks a frozen channel in the open channel list, copied from the SDK channel when the list loads it. */
private data object Frozen

/**
 * Shows when an open channel is frozen. Only operators can send messages to a frozen channel.
 * The SDK cannot freeze an open channel: that is done from the Sendbird Dashboard or the Platform API.
 */
class FreezeUnfreezeCustomization : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateOpenChannel(channel: OpenChannel, item: OpenChannelItem): OpenChannelItem =
        if (channel.isFrozen) item.copy(extra = Frozen) else item

    @Composable
    override fun OpenChannelRowAccessory(item: OpenChannelItem) {
        if (item.extra != Frozen) return
        Text(stringResource(R.string.frozen), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        var isFrozen by remember(chat) { mutableStateOf(false) }
        LaunchedEffect(chat) {
            frozenStates(chat).collect { isFrozen = it }
        }
        if (!isFrozen) return
        Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.channel_frozen),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** Whether the channel is frozen: first its current state, then each change. */
private fun frozenStates(chat: ChatHandle): Flow<Boolean> = callbackFlow {
    val channelUrl = chat.channelUrl
    val handlerId = "freeze-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onChannelFrozen(channel: BaseChannel) {
            if (channel.url == channelUrl) trySend(true)
        }

        override fun onChannelUnfrozen(channel: BaseChannel) {
            if (channel.url == channelUrl) trySend(false)
        }
    })
    // Launched, so that the handler is removed also when the flow is cancelled during the load.
    // The SDK caches the channel that the chat loaded, so this rarely goes to the server.
    launch {
        runCatchingCancellable { OpenChannel.awaitGetChannel(channelUrl) }
            .onSuccess { trySend(it.isFrozen) }
            .onFailure { chat.showMessage(it.toUserMessage()) }
    }
    // The freeze events of the time offline are not sent again.
    launch {
        reconnections().collect {
            runCatchingCancellable { OpenChannel.awaitGetChannel(channelUrl).also { it.awaitRefresh() } }
                .onSuccess { trySend(it.isFrozen) }
        }
    }
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
