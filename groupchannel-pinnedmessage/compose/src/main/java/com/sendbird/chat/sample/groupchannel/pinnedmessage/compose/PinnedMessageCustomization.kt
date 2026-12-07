package com.sendbird.chat.sample.groupchannel.pinnedmessage.compose

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitPinMessage
import com.sendbird.android.ktx.extension.channel.awaitRefresh
import com.sendbird.android.ktx.extension.channel.awaitUnpinMessage
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.R as CommonR
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class PinnedMessagesRoute(val channelUrl: String)

/** Set in [MessageItem.extra] for pinned messages. */
data object PinnedMark

/** The pins of a channel, copied from the SDK channel. */
@Immutable
data class ChannelPins(val messageIds: Set<Long>, val lastPinned: MessageRow?)

/**
 * The channel keeps the IDs of its pinned messages and its last pinned message. Pins are kept by
 * channel URL because decorateMessage() gets only the message.
 */
class PinnedMessageCustomization(private val context: Context) : SampleCustomization() {

    private val pinsByChannel = MutableStateFlow<Map<String, ChannelPins>>(emptyMap())

    override fun onSignedOut() {
        pinsByChannel.value = emptyMap()
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val isPinned = pinsByChannel.value[message.channelUrl]?.messageIds?.contains(message.messageId) == true
        return item.copy(
            extra = if (isPinned) PinnedMark else null,
            hasExtraActions = item.isSent && item.kind != MessageItem.Kind.Admin,
        )
    }

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.hasExtraActions) return emptyList()
        val isPinned = item.extra == PinnedMark
        val label = context.getString(if (isPinned) R.string.unpin else R.string.pin)
        return listOf(CustomAction(label) { setPinned(item, !isPinned, chat) })
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        if (item.extra != PinnedMark) return
        Icon(
            painterResource(R.drawable.ic_push_pin),
            contentDescription = stringResource(R.string.pinned),
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).size(16.dp),
        )
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(PinnedMessagesRoute(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_push_pin), contentDescription = stringResource(R.string.pinned_messages))
        }
    }

    /** Follows the pins of the channel and shows its last pinned message. */
    override suspend fun onChatOpened(chat: ChatHandle) = coroutineScope {
        launch {
            pinUpdates(chat.channelUrl).collect { channel -> if (savePins(channel)) chat.refresh() }
        }
        runCatchingCancellable { GroupChannel.awaitGetChannel(chat.channelUrl) }
            .onSuccess { channel -> if (savePins(channel)) chat.refresh() }
        Unit
    }

    /**
     * The pin events are sent only while connected. The pins changed while offline come with the
     * changes of the channel.
     */
    override fun onGroupChannelUpdated(channel: GroupChannel, chat: ChatHandle) {
        if (savePins(channel)) chat.refresh()
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        val pinsFlow = remember(chat.channelUrl) { pinsByChannel.map { it[chat.channelUrl] } }
        val pins by pinsFlow.collectAsStateWithLifecycle(null)
        // Pinning another message shows the banner again.
        var dismissedId by rememberSaveable { mutableStateOf<Long?>(null) }
        val lastPinned = pins?.lastPinned ?: return
        if (dismissedId == lastPinned.messageId) return
        LastPinnedBanner(
            message = lastPinned,
            onClick = { chat.navigator.navigate(PinnedMessagesRoute(chat.channelUrl)) },
            onClose = { dismissedId = lastPinned.messageId },
        )
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<PinnedMessagesRoute> { entry ->
            val channelUrl = entry.toRoute<PinnedMessagesRoute>().channelUrl
            PinnedMessagesScreen(
                viewModel = viewModel { PinnedMessagesViewModel(channelUrl) },
                onBack = navigator::back,
            )
        }
    }

    private fun setPinned(item: MessageItem, pin: Boolean, chat: ChatHandle) {
        val channel = chat.channel as? GroupChannel ?: return
        chat.scope.launch {
            runCatchingCancellable {
                if (pin) channel.awaitPinMessage(item.messageId) else channel.awaitUnpinMessage(item.messageId)
                // The pin event can come later, so the channel is fetched to show the change at once.
                channel.awaitRefresh()
            }.onSuccess {
                if (savePins(channel)) chat.refresh()
            }.onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    /** Returns true when the pins changed. */
    private fun savePins(channel: GroupChannel): Boolean {
        val pins = ChannelPins(channel.pinnedMessageIds.toSet(), channel.lastPinnedMessage?.toMessageRow())
        if (pinsByChannel.value[channel.url] == pins) return false
        pinsByChannel.update { it + (channel.url to pins) }
        return true
    }
}

@Composable
private fun LastPinnedBanner(message: MessageRow, onClick: () -> Unit, onClose: () -> Unit) {
    Surface(onClick = onClick, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_push_pin), contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                stringResource(R.string.last_pinned_message, message.senderName, message.text),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
            )
            IconButton(onClick = onClose) {
                Icon(painterResource(CommonR.drawable.ic_close), contentDescription = stringResource(R.string.hide_last_pinned_message))
            }
        }
    }
}

/** The channel each time its pins change. Sent only while connected. */
internal fun pinUpdates(channelUrl: String): Flow<GroupChannel> = callbackFlow {
    val handlerId = "pins-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onPinnedMessageUpdated(channel: GroupChannel) {
            if (channel.url == channelUrl) trySend(channel)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
