package com.sendbird.chat.sample.openchannel.deletemessage.compose

import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.awaitDeleteMessage
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/**
 * The shared chat deletes the current user's own messages. This sample also offers to delete the
 * messages of other users, which the server allows only for operators of the channel. For anyone
 * else the request fails and the error is shown.
 */
class DeleteMessageCustomization(private val deleteLabel: String) : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.isDeletableByOperator)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isDeletableByOperator) return emptyList()
        return listOf(CustomAction(deleteLabel) { delete(item, chat) })
    }

    // As in the views app, the open channel handler's onMessageDeleted then removes the message from the list.
    private fun delete(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel ?: return
        val message = chat.messageOf(item) ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitDeleteMessage(message) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private val MessageItem.isDeletableByOperator: Boolean
        get() = !isMine && isSent && kind != MessageItem.Kind.Admin
}
