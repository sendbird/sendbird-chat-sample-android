package com.sendbird.chat.sample.groupchannel.unreceivedmessage.compose

import android.content.Context
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem

/**
 * Adds an action that tells how many members have not received one of the user's messages. The
 * shared app already shows a delivery status under the user's messages: composecommonmodule's
 * `ui/groupchat/GroupChatViewModel.kt` reads `getUndeliveredMemberCount()` and rebuilds the list when
 * the collection reports a channel update, such as a new delivery receipt.
 */
class UnreceivedMessageApplication : SampleApplication() {
    override fun createCustomization() = UnreceivedMessageCustomization(this)
}

class UnreceivedMessageCustomization(private val context: Context) : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.isMine && item.isSent)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isMine || !item.isSent) return emptyList()
        return listOf(CustomAction(context.getString(R.string.delivery_status)) { showDeliveryStatus(item, chat) })
    }

    private fun showDeliveryStatus(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel as? GroupChannel ?: return
        val message = chat.messageOf(item) ?: return
        // The count is also 0 when the channel has no delivery receipts: always in a Supergroup
        // channel, and in the others while the application has delivery receipts turned off.
        val hasDeliveryReceipts = channel.getDeliveryStatus(true).values.any { it.timestamp > 0 }
        if (!hasDeliveryReceipts) {
            chat.showMessage(context.getString(R.string.no_delivery_receipts))
            return
        }
        val undelivered = channel.getUndeliveredMemberCount(message)
        chat.showMessage(
            if (undelivered == 0) {
                context.getString(R.string.delivered_to_all)
            } else {
                context.resources.getQuantityString(R.plurals.undelivered_to_members, undelivered, undelivered)
            },
        )
    }
}
