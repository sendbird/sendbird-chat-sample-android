package com.sendbird.chat.sample.groupchannel.report.compose

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ReportCategoryInfo
import com.sendbird.android.ktx.extension.awaitGetReportCategoryInfoList
import com.sendbird.android.ktx.extension.channel.awaitReport
import com.sendbird.android.ktx.extension.channel.awaitReportMessage
import com.sendbird.android.ktx.extension.channel.awaitReportUser
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/** Reports the messages and the users of a chat, and the chat itself. */
class ReportCustomization(private val context: Context) : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = isReportable(item))

    /** Admin messages have no sender to report. */
    private fun isReportable(item: MessageItem) = !item.isMine && item.isSent && item.kind != MessageItem.Kind.Admin

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!isReportable(item)) return emptyList()
        return listOf(
            CustomAction(context.getString(R.string.report_message)) {
                val message = chat.messageOf(item) ?: return@CustomAction
                report(chat) { channel, category -> channel.awaitReportMessage(message, category, DESCRIPTION) }
            },
            CustomAction(context.getString(R.string.report_user)) {
                val sender = chat.messageOf(item)?.sender ?: return@CustomAction
                report(chat) { channel, category -> channel.awaitReportUser(sender, category, DESCRIPTION) }
            },
        )
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        TextButton(onClick = { report(chat) { channel, category -> channel.awaitReport(category, DESCRIPTION) } }) {
            Text(stringResource(R.string.report_channel))
        }
    }

    /**
     * A report takes one of the categories the server lists. This sample reports as suspicious, or
     * with the first category when the list has no suspicious one.
     */
    private fun report(chat: ChatHandle, send: suspend (BaseChannel, ReportCategoryInfo) -> Unit) {
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable {
                val categories = SendbirdChat.awaitGetReportCategoryInfoList()
                val category = categories.firstOrNull { it.name == "suspicious" } ?: categories.firstOrNull()
                    ?: error(context.getString(R.string.report_no_category))
                send(channel, category)
            }
                .onSuccess { chat.showMessage(context.getString(R.string.report_sent)) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private companion object {
        /** Read by the moderators of the application in the Sendbird dashboard. */
        const val DESCRIPTION = "Reported from the Compose sample"
    }
}
