package com.sendbird.chat.sample.groupchannel.threading.compose

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.ReplyType
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.common.MessagePayloadFilter
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import kotlinx.serialization.Serializable

@Serializable
data class ThreadRoute(val channelUrl: String, val parentMessageId: Long)

/** The thread side of a message, copied from the SDK message when the list is built. */
@Immutable
data class ThreadSnapshot(
    /** For a reply, the text of the message it replies to. */
    val parentText: String?,
    val replyCount: Int,
)

/**
 * Replies are shown in the chat too, under the text of the message they reply to. A message with
 * replies shows their number, which opens its thread.
 */
class ThreadingCustomization(private val context: Context) : SampleCustomization() {

    override fun messageListParams(params: MessageListParams) {
        params.replyType = ReplyType.ALL
        // Without these, replies come without their parent's text and messages without their reply count.
        params.messagePayloadFilter = MessagePayloadFilter().apply {
            includeParentMessageInfo = true
            includeThreadInfo = true
        }
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val isReply = message.parentMessageId > 0
        return item.copy(
            extra = ThreadSnapshot(
                parentText = if (isReply) message.parentMessage?.previewText().orEmpty() else null,
                replyCount = message.threadInfo.replyCount,
            ),
            // A reply cannot have replies of its own.
            hasExtraActions = item.isSent && item.kind != MessageItem.Kind.Admin && !isReply,
        )
    }

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.hasExtraActions) return emptyList()
        return listOf(
            CustomAction(context.getString(R.string.reply_in_thread)) {
                chat.navigator.navigate(ThreadRoute(chat.channelUrl, item.messageId))
            },
        )
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val thread = item.extra as? ThreadSnapshot ?: return
        Column {
            if (thread.parentText != null) {
                Text(
                    stringResource(R.string.reply_to, thread.parentText),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }
            if (thread.replyCount > 0) {
                TextButton(onClick = { chat.navigator.navigate(ThreadRoute(chat.channelUrl, item.messageId)) }) {
                    Text(pluralStringResource(R.plurals.reply_count, thread.replyCount, thread.replyCount))
                }
            }
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<ThreadRoute> { entry ->
            val route = entry.toRoute<ThreadRoute>()
            ThreadScreen(
                viewModel = viewModel { ThreadViewModel(route.channelUrl, route.parentMessageId) },
                onBack = navigator::back,
            )
        }
    }
}

/** The text of a text message, or the name of a file. */
fun BaseMessage.previewText(): String = (this as? FileMessage)?.name ?: message
