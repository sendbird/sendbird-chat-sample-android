package com.sendbird.chat.sample.groupchannel.unreadmessages.compose

import android.content.Context
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem

/**
 * Adds an action that tells how many members have not read one of the user's messages. The shared
 * app already shows the unread message count of each channel in
 * composecommonmodule's `ui/grouplist/GroupChannelListScreen.kt`, and a read status under the user's
 * messages, from `ui/groupchat/GroupChatViewModel.kt`.
 */
class UnreadMessagesApplication : SampleApplication() {
    override fun createCustomization() = UnreadMessagesCustomization(this)
}

class UnreadMessagesCustomization(private val context: Context) : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.isMine && item.isSent)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isMine || !item.isSent) return emptyList()
        return listOf(CustomAction(context.getString(R.string.read_status)) { showReadStatus(item, chat) })
    }

    private fun showReadStatus(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel as? GroupChannel ?: return
        val message = chat.messageOf(item) ?: return
        // The count is always 0 in a Supergroup channel, which has no read receipts.
        if (channel.isSuper) {
            chat.showMessage(context.getString(R.string.no_read_receipts))
            return
        }
        val unread = channel.getUnreadMemberCount(message)
        chat.showMessage(
            if (unread == 0) {
                context.getString(R.string.read_by_all)
            } else {
                context.resources.getQuantityString(R.plurals.unread_by_members, unread, unread)
            },
        )
    }
}
