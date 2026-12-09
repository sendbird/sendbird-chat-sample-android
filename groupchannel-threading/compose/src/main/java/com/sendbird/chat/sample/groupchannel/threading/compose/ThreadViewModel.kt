package com.sendbird.chat.sample.groupchannel.threading.compose

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.ktx.channel.MessageResult
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.sendUserMessageFlow
import com.sendbird.android.ktx.extension.message.awaitGetMessage
import com.sendbird.android.ktx.extension.message.awaitGetThreadedMessagesByTimestamp
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.MessageRetrievalParams
import com.sendbird.android.params.ThreadMessageListParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

@Immutable
data class ThreadMessage(
    val messageId: Long,
    val senderName: String,
    val senderProfileUrl: String,
    /** The profile URL without the auth token, which keys the image in the caches. */
    val senderProfileCacheKey: String,
    val text: String,
    val createdAt: Long,
)

data class ThreadUiState(
    val parent: ThreadMessage? = null,
    /** Oldest first. */
    val replies: List<ThreadMessage> = emptyList(),
    val isLoading: Boolean = true,
    val hasEarlierReplies: Boolean = false,
    val isLoadingEarlier: Boolean = false,
    val isSending: Boolean = false,
)

/** A message and its replies. New replies are sent with the message as their parent. */
class ThreadViewModel(private val channelUrl: String, private val parentMessageId: Long) : ViewModel() {

    private val _state = MutableStateFlow(ThreadUiState())
    val state: StateFlow<ThreadUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    val input = TextFieldState()

    private var parent: BaseMessage? = null
    private var reloadJob: Job? = null
    private var earlierJob: Job? = null

    /** The events received while the replies are loaded again, applied on top of the loaded replies. */
    private var eventsDuringReload: MutableList<ThreadEvent>? = null

    init {
        viewModelScope.launch {
            threadEvents(channelUrl, parentMessageId).collect(::onThreadEvent)
        }
        reload()
        viewModelScope.launch {
            // The events of the time offline are not sent again, and the first load may have failed
            // offline. The loaded replies replace the shown ones, so that the replies deleted meanwhile
            // go too, and the rows get the profile URLs with the eKey of the new connection.
            reconnections().collect { reload() }
        }
    }

    /** Loads the parent and its newest replies. The earlier replies are dropped, to be loaded again. */
    private fun reload() {
        reloadJob?.cancel()
        earlierJob?.cancel()
        _state.update { it.copy(isLoadingEarlier = false) }
        reloadJob = viewModelScope.launch {
            val events = mutableListOf<ThreadEvent>().also { eventsDuringReload = it }
            try {
                runCatchingCancellable {
                    val message = BaseMessage.awaitGetMessage(MessageRetrievalParams(channelUrl, ChannelType.GROUP, parentMessageId))
                    val result = message.awaitGetThreadedMessagesByTimestamp(Long.MAX_VALUE, threadParams())
                    parent = result.parentMessage
                    _state.update {
                        it.copy(
                            parent = result.parentMessage.toThreadMessage(),
                            replies = result.threadMessages.map { reply -> reply.toThreadMessage() }.sortedBy { reply -> reply.createdAt },
                            hasEarlierReplies = result.threadMessages.size >= PAGE_SIZE,
                        )
                    }
                    events.forEach(::applyThreadEvent)
                }.onFailure(::showError)
                _state.update { it.copy(isLoading = false) }
            } finally {
                if (eventsDuringReload === events) eventsDuringReload = null
            }
        }
    }

    fun loadEarlierReplies() {
        val state = _state.value
        if (state.isLoadingEarlier || !state.hasEarlierReplies || reloadJob?.isActive == true) return
        val message = parent ?: return
        val oldest = state.replies.firstOrNull()?.createdAt ?: return
        _state.update { it.copy(isLoadingEarlier = true) }
        earlierJob = viewModelScope.launch {
            runCatchingCancellable {
                val page = message.awaitGetThreadedMessagesByTimestamp(oldest, threadParams()).threadMessages
                addReplies(page.map { it.toThreadMessage() })
                _state.update { it.copy(hasEarlierReplies = page.size >= PAGE_SIZE) }
            }.onFailure(::showError)
            _state.update { it.copy(isLoadingEarlier = false) }
        }
    }

    private fun threadParams() = ThreadMessageListParams().apply {
        previousResultSize = PAGE_SIZE
        nextResultSize = 0
        inclusive = false
    }

    fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty() || _state.value.isSending) return
        _state.update { it.copy(isSending = true) }
        viewModelScope.launch {
            runCatchingCancellable {
                val channel = GroupChannel.awaitGetChannel(channelUrl)
                val params = UserMessageCreateParams(text).apply { parentMessageId = this@ThreadViewModel.parentMessageId }
                when (val result = channel.sendUserMessageFlow(params).first { it !is MessageResult.Pending }) {
                    is MessageResult.Success -> {
                        input.clearText()
                        onThreadEvent(ThreadEvent.Received(result.message))
                    }
                    is MessageResult.Failure -> throw result.e
                    else -> Unit
                }
            }.onFailure(::showError)
            _state.update { it.copy(isSending = false) }
        }
    }

    private fun onThreadEvent(event: ThreadEvent) {
        eventsDuringReload?.add(event)
        applyThreadEvent(event)
    }

    private fun applyThreadEvent(event: ThreadEvent) {
        when (event) {
            is ThreadEvent.Received -> addReplies(listOf(event.message.toThreadMessage()))
            is ThreadEvent.Deleted -> _state.update { state ->
                state.copy(replies = state.replies.filterNot { it.messageId == event.messageId })
            }
        }
    }

    /** Replaces replies with the same ID, so an edited reply also comes through here. */
    private fun addReplies(replies: List<ThreadMessage>) = _state.update { state ->
        val byId = (state.replies + replies).associateBy { it.messageId }
        state.copy(replies = byId.values.sortedBy { it.createdAt })
    }

    private fun showError(e: Throwable) {
        _messages.trySend(e.toUserMessage())
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

private fun BaseMessage.toThreadMessage() = ThreadMessage(
    messageId = messageId,
    senderName = sender?.nickname.orEmpty().ifBlank { sender?.userId.orEmpty() },
    senderProfileUrl = sender?.profileUrl.orEmpty(),
    senderProfileCacheKey = sender?.plainProfileImageUrl.orEmpty(),
    text = previewText(),
    createdAt = createdAt,
)

private sealed interface ThreadEvent {
    data class Received(val message: BaseMessage) : ThreadEvent
    data class Deleted(val messageId: Long) : ThreadEvent
}

/** New, edited and deleted replies of one message, sent by others. */
private fun threadEvents(channelUrl: String, parentMessageId: Long): Flow<ThreadEvent> = callbackFlow {
    val handlerId = "thread-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl && message.parentMessageId == parentMessageId) trySend(ThreadEvent.Received(message))
        }

        override fun onMessageUpdated(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl && message.parentMessageId == parentMessageId) trySend(ThreadEvent.Received(message))
        }

        override fun onMessageDeleted(channel: BaseChannel, msgId: Long) {
            if (channel.url == channelUrl) trySend(ThreadEvent.Deleted(msgId))
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
