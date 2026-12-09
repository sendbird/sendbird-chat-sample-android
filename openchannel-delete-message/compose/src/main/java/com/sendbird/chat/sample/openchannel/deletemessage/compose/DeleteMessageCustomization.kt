package com.sendbird.chat.sample.openchannel.deletemessage.compose

import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.awaitRefresh
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.OpenChannelEvent
import com.sendbird.chat.compose.data.awaitDeleteMessage
import com.sendbird.chat.compose.data.openChannelEvents
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * The shared chat deletes the current user's own messages. This sample also lets operators of the
 * channel delete the messages of other users, which the server refuses for anyone else.
 */
class DeleteMessageCustomization(private val deleteLabel: String) : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    /** Read while the message list is built off the main thread. */
    private val operatorChannelUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun onSignedOut() {
        operatorChannelUrls.clear()
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        if (canDelete(item, message.channelUrl)) item.copy(hasExtraActions = true) else item

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!canDelete(item, chat.channelUrl)) return emptyList()
        return listOf(CustomAction(deleteLabel) { delete(item, chat) })
    }

    /**
     * Follows the role of the current user in the chat. The operator events of the time offline
     * are not sent again, so the channel is read again after a reconnection.
     */
    override suspend fun onChatOpened(chat: ChatHandle) {
        val opened = chat.channel as? OpenChannel ?: return
        val changes = openChannelEvents(chat.channelUrl)
            .filterIsInstance<OpenChannelEvent.ChannelChanged>()
            .map { it.channel }
        val refreshes = reconnections().mapNotNull {
            runCatchingCancellable { opened.awaitRefresh() }.map { opened }.getOrNull()
        }
        merge(changes, refreshes).onStart { emit(opened) }.collect { channel ->
            val changed = if (channel.isOperator(SendbirdChat.currentUser)) {
                operatorChannelUrls.add(chat.channelUrl)
            } else {
                operatorChannelUrls.remove(chat.channelUrl)
            }
            if (changed) chat.refresh()
        }
    }

    /** Removes the message once deleted, as the deletion event may not come to the user who deleted it. */
    private fun delete(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel ?: return
        val message = chat.messageOf(item) ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitDeleteMessage(message) }
                .onSuccess { chat.removeMessage(message.messageId) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private fun canDelete(item: MessageItem, channelUrl: String): Boolean =
        !item.isMine && item.isSent && item.kind != MessageItem.Kind.Admin && channelUrl in operatorChannelUrls
}
