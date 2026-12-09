package com.sendbird.chat.sample.groupchannel.mentionmembers.compose

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.UUID

/** The users a message mentions, copied from the SDK message when the list is built. */
@Immutable
data class Mentions(val names: List<String>, val mentionsMe: Boolean)

/** Typing `@` and a member's user ID in a message mentions that member. */
class MentionMembersCustomization(private val context: Context) : SampleCustomization() {

    override fun userMessageCreateParams(params: UserMessageCreateParams, channel: BaseChannel) {
        val mentioned = mentionedUserIds(params.message, channel)
        if (mentioned.isNotEmpty()) params.mentionedUserIds = mentioned
    }

    /**
     * As in the views app, the mentions of an edited message are found again in its new text. They
     * are sent also when there are none: an empty list removes the old ones, while no list keeps
     * them.
     */
    override fun userMessageUpdateParams(params: UserMessageUpdateParams, channel: BaseChannel) {
        params.mentionedUserIds = mentionedUserIds(params.message.orEmpty(), channel)
    }

    private fun mentionedUserIds(text: String, channel: BaseChannel): List<String> =
        (channel as? GroupChannel)?.members.orEmpty()
            .map { it.userId }
            .filter { userId -> mentionPattern(userId).containsMatchIn(text) }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val users = message.mentionedUsers
        if (users.isEmpty()) return item
        val myUserId = SendbirdChat.currentUser?.userId
        return item.copy(
            extra = Mentions(
                names = users.map { it.nickname.ifBlank { it.userId } },
                mentionsMe = users.any { it.userId == myUserId },
            ),
        )
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val mentions = item.extra as? Mentions ?: return
        Text(
            stringResource(R.string.mentioned_users, mentions.names.joinToString()),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (mentions.mentionsMe) FontWeight.Bold else null,
            color = if (mentions.mentionsMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }

    /** Tells the user when someone mentions them in this chat. */
    override suspend fun onChatOpened(chat: ChatHandle) {
        mentionsOfMe(chat.channelUrl).collect { chat.showMessage(context.getString(R.string.you_were_mentioned)) }
    }

    @Composable
    override fun ChatInputAccessory(chat: ChatHandle) {
        Text(
            stringResource(R.string.mention_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
        )
    }

    /**
     * So that `@al` does not mention `alice`. A `.` or `-` is part of a user ID only before a
     * letter, digit or underscore, so `@alice.` mentions `alice`.
     */
    private fun mentionPattern(userId: String) = Regex("@" + Regex.escape(userId) + "(?!\\w|[.-]\\w)")
}

private fun mentionsOfMe(channelUrl: String): Flow<BaseMessage> = callbackFlow {
    val handlerId = "mentions-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onMentionReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl) trySend(message)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
