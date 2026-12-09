package com.sendbird.chat.sample.openchannel.mentionuser.compose

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.handler.OpenChannelHandler
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.android.user.User
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** The names of the users a message mentions, copied from the SDK message when the list is built. */
@Immutable
private data class Mentions(val names: List<String>)

private sealed interface ParticipantEvent {
    data class Entered(val userId: String) : ParticipantEvent
    data class Exited(val userId: String) : ParticipantEvent
}

/**
 * Typing `@` and a participant's user ID in a message mentions that participant. The mentioned
 * users show under the message, and a mentioned user is told so when the message arrives.
 */
class MentionUserCustomization(private val context: Context) : SampleCustomization() {

    /** The user IDs of the participants of each open chat. Only used on the main thread. */
    private val participantIds = HashMap<String, MutableSet<String>>()

    override val channelKinds = listOf(ChannelKind.Open)

    override fun userMessageCreateParams(params: UserMessageCreateParams, channel: BaseChannel) {
        val mentioned = mentionedUserIds(params.message, channel)
        if (mentioned.isNotEmpty()) params.mentionedUserIds = mentioned
    }

    /**
     * The mentions of an edited message are found again in its new text. They are sent also when
     * there are none: an empty list removes the old ones, while no list keeps them.
     */
    override fun userMessageUpdateParams(params: UserMessageUpdateParams, channel: BaseChannel) {
        params.mentionedUserIds = mentionedUserIds(params.message.orEmpty(), channel)
    }

    private fun mentionedUserIds(text: String, channel: BaseChannel): List<String> =
        participantIds[channel.url].orEmpty().filter { userId -> mentionPattern(userId).containsMatchIn(text) }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val names = message.mentionedUsers.map { it.nickname.ifBlank { it.userId } }
        return if (names.isEmpty()) item else item.copy(extra = Mentions(names))
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val names = (item.extra as? Mentions)?.names ?: return
        Text(
            stringResource(R.string.mentions, names.joinToString { "@$it" }),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 2.dp),
        )
    }

    /**
     * Keeps the participants of the chat up to date while the chat is open, and tells the user when
     * a message mentions them. After a reconnection the SDK only enters the channel again, so the
     * list is loaded again for those who entered or exited meanwhile.
     */
    override suspend fun onChatOpened(chat: ChatHandle) {
        val channelUrl = chat.channelUrl
        val ids = mutableSetOf<String>()
        participantIds[channelUrl] = ids
        // The events that arrive while a load runs, applied again over its result, which may predate them.
        var eventsDuringLoad: MutableList<ParticipantEvent>? = null
        try {
            coroutineScope {
                launch {
                    mentionsOfMe(channelUrl).collect { chat.showMessage(context.getString(R.string.you_were_mentioned)) }
                }
                launch {
                    participantEvents(channelUrl).collect { event ->
                        eventsDuringLoad?.add(event)
                        ids.applyEvent(event)
                    }
                }
                reconnections().onStart { emit(Unit) }.collect {
                    val events = mutableListOf<ParticipantEvent>()
                    eventsDuringLoad = events
                    runCatchingCancellable { loadParticipantIds(channelUrl) }
                        .onSuccess { loaded ->
                            ids.clear()
                            ids += loaded
                            events.forEach(ids::applyEvent)
                        }
                        .onFailure { chat.showMessage(it.toUserMessage()) }
                    eventsDuringLoad = null
                }
            }
        } finally {
            if (participantIds[channelUrl] === ids) participantIds.remove(channelUrl)
        }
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

private fun MutableSet<String>.applyEvent(event: ParticipantEvent) {
    when (event) {
        is ParticipantEvent.Entered -> add(event.userId)
        is ParticipantEvent.Exited -> remove(event.userId)
    }
}

private suspend fun loadParticipantIds(channelUrl: String): List<String> {
    val query = OpenChannel.awaitGetChannel(channelUrl).createParticipantListQuery()
    val ids = mutableListOf<String>()
    while (query.hasNext) ids += query.awaitNext().map(User::userId)
    return ids
}

private fun participantEvents(channelUrl: String): Flow<ParticipantEvent> = callbackFlow {
    val handlerId = "participants-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onUserEntered(channel: OpenChannel, user: User) {
            if (channel.url == channelUrl) trySend(ParticipantEvent.Entered(user.userId))
        }

        override fun onUserExited(channel: OpenChannel, user: User) {
            if (channel.url == channelUrl) trySend(ParticipantEvent.Exited(user.userId))
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}

private fun mentionsOfMe(channelUrl: String): Flow<BaseMessage> = callbackFlow {
    val handlerId = "mentions-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onMentionReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl) trySend(message)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
