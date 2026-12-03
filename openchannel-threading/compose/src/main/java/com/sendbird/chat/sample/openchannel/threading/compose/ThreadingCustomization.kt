package com.sendbird.chat.sample.openchannel.threading.compose

import android.content.Context
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.ReplyType
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.common.MessagePayloadFilter
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** The message that the next text message of a chat replies to. */
@Immutable
data class ReplyTarget(val messageId: Long, val text: String)

/** The parent of a reply. [parentText] is null when the server sent no parent message info. */
@Immutable
data class ParentInfo(val parentMessageId: Long, val parentText: String?)

/**
 * Replies to a message: the Reply action of a message makes the next text message a reply, sent
 * with `parentMessageId`, and every reply shows the text of its parent.
 */
class ThreadingCustomization(private val context: Context) : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    /** By channel URL. */
    private val replyTargets = MutableStateFlow<Map<String, ReplyTarget>>(emptyMap())

    override fun onSignedOut() {
        replyTargets.value = emptyMap()
    }

    override fun previousMessageListQueryParams(params: PreviousMessageListQueryParams) {
        // Without these, the history has no replies, and replies have no parent message.
        params.replyType = ReplyType.ALL
        params.messagePayloadFilter = MessagePayloadFilter(includeParentMessageInfo = true)
    }

    override fun userMessageCreateParams(params: UserMessageCreateParams, channel: BaseChannel) {
        val target = replyTargets.value[channel.url] ?: return
        params.parentMessageId = target.messageId
        setReplyTarget(channel.url, null)
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val canReply = item.isSent && item.kind == MessageItem.Kind.Text
        val parent = if (message.parentMessageId != 0L) {
            ParentInfo(message.parentMessageId, message.parentMessage?.let { (it as? FileMessage)?.name ?: it.message })
        } else {
            null
        }
        return item.copy(extra = parent, hasExtraActions = canReply)
    }

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isSent || item.kind != MessageItem.Kind.Text) return emptyList()
        return listOf(
            CustomAction(context.getString(R.string.reply)) {
                setReplyTarget(chat.channelUrl, ReplyTarget(item.messageId, item.text))
            },
        )
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val parent = item.extra as? ParentInfo ?: return
        // A parent loaded in this chat is the fallback for a reply the server sent without its parent.
        val parentText = parent.parentText ?: chat.messageById(parent.parentMessageId)?.message
        Text(
            if (parentText != null) stringResource(R.string.reply_to, parentText) else stringResource(R.string.reply_to_unknown),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp, start = 4.dp, end = 4.dp),
        )
    }

    @Composable
    override fun ChatInputAccessory(chat: ChatHandle) {
        val targets by replyTargets.collectAsStateWithLifecycle()
        val target = targets[chat.channelUrl] ?: return
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
            ) {
                Text(
                    stringResource(R.string.replying_to, target.text),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { setReplyTarget(chat.channelUrl, null) }) {
                    Text(stringResource(R.string.cancel_reply))
                }
            }
        }
    }

    private fun setReplyTarget(channelUrl: String, target: ReplyTarget?) {
        replyTargets.update { if (target == null) it - channelUrl else it + (channelUrl to target) }
    }
}
