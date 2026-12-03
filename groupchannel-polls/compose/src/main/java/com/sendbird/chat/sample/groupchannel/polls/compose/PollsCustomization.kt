package com.sendbird.chat.sample.groupchannel.polls.compose

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.ktx.extension.channel.awaitAddPollOption
import com.sendbird.android.ktx.extension.channel.awaitClosePoll
import com.sendbird.android.ktx.extension.channel.awaitDeletePollOption
import com.sendbird.android.ktx.extension.channel.awaitVotePoll
import com.sendbird.android.ktx.extension.poll.awaitGet
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.PollRetrievalParams
import com.sendbird.android.poll.Poll
import com.sendbird.android.poll.PollStatus
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class CreatePollRoute(val channelUrl: String)

/** The poll of a message, copied from the SDK poll when the list is built. */
@Immutable
data class PollSnapshot(
    val id: Long,
    val messageId: Long,
    val title: String,
    val isOpen: Boolean,
    /** In seconds, 0 when the poll has no end time. */
    val closeAt: Long,
    val allowMultipleVotes: Boolean,
    val allowUserSuggestion: Boolean,
    val isMine: Boolean,
    val options: List<PollOptionSnapshot>,
) {
    val votedOptionIds: Set<Long> get() = options.filter { it.isVoted }.map { it.id }.toSet()
}

@Immutable
data class PollOptionSnapshot(val id: Long, val text: String, val voteCount: Long, val isVoted: Boolean)

/** Polls are sent as text messages with a poll ID. Members vote under the message. */
class PollsCustomization : SampleCustomization() {

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        val poll = (message as? UserMessage)?.poll ?: return item
        return item.copy(extra = poll.toSnapshot())
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val poll = item.extra as? PollSnapshot ?: return
        PollCard(
            poll = poll,
            onVote = { optionId -> vote(poll, optionId, chat) },
            onAddOption = { text -> updatePoll(poll, chat) { channel -> channel.awaitAddPollOption(poll.id, text) } },
            onDeleteOption = { optionId ->
                updatePoll(poll, chat) { channel ->
                    channel.awaitDeletePollOption(poll.id, optionId)
                    Poll.awaitGet(PollRetrievalParams(poll.id, ChannelType.GROUP, chat.channelUrl))
                }
            },
            onClose = { updatePoll(poll, chat) { channel -> channel.awaitClosePoll(poll.id) } },
        )
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(CreatePollRoute(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_poll), contentDescription = stringResource(R.string.create_poll))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<CreatePollRoute> { entry ->
            val channelUrl = entry.toRoute<CreatePollRoute>().channelUrl
            CreatePollScreen(
                viewModel = viewModel { CreatePollViewModel(channelUrl) },
                onBack = navigator::back,
            )
        }
    }

    /** A tap on an option votes for it, or takes the vote back. */
    private fun vote(poll: PollSnapshot, optionId: Long, chat: ChatHandle) {
        val voted = poll.votedOptionIds
        val optionIds = when {
            optionId in voted -> voted - optionId
            poll.allowMultipleVotes -> voted + optionId
            else -> setOf(optionId)
        }
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitVotePoll(poll.id, optionIds.toList()) }
                // The collection applies votes, also those of the current user, by itself.
                .onSuccess { chat.refresh() }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    /** Runs [change] and shows the poll it returns. */
    private fun updatePoll(poll: PollSnapshot, chat: ChatHandle, change: suspend (BaseChannel) -> Poll) {
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { change(channel) }
                .onSuccess { updated ->
                    (chat.messageById(poll.messageId) as? UserMessage)?.applyPoll(updated)
                    chat.refresh()
                }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }
}

private fun Poll.toSnapshot(): PollSnapshot {
    val voted = votedPollOptionIds.toSet()
    return PollSnapshot(
        id = id,
        messageId = messageId,
        title = title,
        isOpen = status == PollStatus.OPEN,
        closeAt = closeAt,
        allowMultipleVotes = allowMultipleVotes,
        allowUserSuggestion = allowUserSuggestion,
        isMine = createdBy == SendbirdChat.currentUser?.userId,
        options = options.map { PollOptionSnapshot(it.id, it.text, it.voteCount, it.id in voted) },
    )
}
