package com.sendbird.chat.sample.groupchannel.readmessage.compose

import android.content.Context
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem

/**
 * Adds an action that lists who read one of the user's messages. The shared app already marks
 * messages as read and shows a read status under them, in composecommonmodule's
 * `ui/groupchat/GroupChatViewModel.kt` and `ui/chat/MessageList.kt`.
 */
class ReadMessageApplication : SampleApplication() {
    override fun createCustomization() = ReadMessageCustomization(this)
}

class ReadMessageCustomization(private val context: Context) : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.isMine && item.isSent)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isMine || !item.isSent) return emptyList()
        return listOf(CustomAction(context.getString(R.string.read_by)) { showReaders(item, chat) })
    }

    /**
     * The channel keeps every member's read status, so this needs no request. False leaves out the
     * current user, who is also the sender here and has read the message once the chat marked it as read.
     */
    private fun showReaders(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel as? GroupChannel ?: return
        val message = chat.messageOf(item) ?: return
        if (channel.isSuper) {
            chat.showMessage(context.getString(R.string.no_read_receipts))
            return
        }
        val readers = channel.getReadMembers(message, false).map { it.nickname.ifBlank { it.userId } }
        chat.showMessage(
            if (readers.isEmpty()) {
                context.getString(R.string.read_by_nobody)
            } else {
                context.getString(R.string.read_by_members, readers.joinToString())
            },
        )
    }
}
