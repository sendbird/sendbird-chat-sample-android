package com.sendbird.chat.sample.openchannel.report.compose

import android.content.Context
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ReportCategoryInfo
import com.sendbird.android.ktx.extension.awaitGetReportCategoryInfoList
import com.sendbird.android.ktx.extension.channel.awaitReport
import com.sendbird.android.ktx.extension.channel.awaitReportMessage
import com.sendbird.android.ktx.extension.channel.awaitReportUser
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/** Reports a message, its sender, or the channel to the moderators of the application. */
class ReportCustomization(private val context: Context) : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.canReport)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.canReport) return emptyList()
        return listOf(
            CustomAction(context.getString(R.string.report_message)) {
                val message = chat.messageOf(item) ?: return@CustomAction
                report(chat) { category -> awaitReportMessage(message, category, DESCRIPTION) }
            },
            CustomAction(context.getString(R.string.report_user)) {
                val sender = chat.messageOf(item)?.sender ?: return@CustomAction
                report(chat) { category -> awaitReportUser(sender, category, DESCRIPTION) }
            },
        )
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { report(chat) { category -> awaitReport(category, DESCRIPTION) } }) {
            Icon(painterResource(R.drawable.ic_flag), contentDescription = stringResource(R.string.report_channel))
        }
    }

    private fun report(chat: ChatHandle, send: suspend BaseChannel.(ReportCategoryInfo) -> Unit) {
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.send(reportCategory()) }
                .onSuccess { chat.showMessage(context.getString(R.string.report_sent)) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    /**
     * Reports take a category from the list the server returns. This sample reports as suspicious,
     * or with the first category when the list has no suspicious one.
     */
    private suspend fun reportCategory(): ReportCategoryInfo {
        val categories = SendbirdChat.awaitGetReportCategoryInfoList()
        return categories.firstOrNull { it.name == "suspicious" }
            ?: categories.firstOrNull()
            ?: error(context.getString(R.string.no_report_category))
    }

    private companion object {
        const val DESCRIPTION = "Reported from the open channel report sample"
    }
}

/** Only messages of other users that reached the server can be reported. */
private val MessageItem.canReport: Boolean
    get() = isSent && !isMine && kind != MessageItem.Kind.Admin
