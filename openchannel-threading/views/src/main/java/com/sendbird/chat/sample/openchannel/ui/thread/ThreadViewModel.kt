package com.sendbird.chat.sample.openchannel.ui.thread

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.ConnectionState
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.OpenChannelHandler
import com.sendbird.android.handler.UserMessageHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.MessageRetrievalParams
import com.sendbird.android.params.ThreadMessageListParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.android.user.RestrictedUser
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.openchannel.R
import com.sendbird.chat.sample.openchannel.ui.openchannel.ChannelHolds
import com.sendbird.chat.sample.openchannel.ui.openchannel.MyMessageChanges
import com.sendbird.chat.sample.openchannel.ui.openchannel.OpenChatItem
import com.sendbird.chat.sample.openchannel.ui.openchannel.previewText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/** The message that the replies of a thread reply to. */
data class ThreadParent(val senderName: String, val text: String, val createdAt: Long)

data class ThreadUiState(
    /** Null until the parent message is loaded. */
    val parent: ThreadParent? = null,
    /** The replies, newest first, which matches the reversed list. */
    val items: List<OpenChatItem> = emptyList(),
)

/**
 * Shows a message of an open channel and its replies, and sends new replies to it.
 *
 * The replies are loaded page by page with the thread query of the parent message. Open channels
 * have no message collection, so new, edited and deleted replies come from the channel events,
 * which arrive only while the channel is entered, so after a reconnection the channel is entered
 * again and the newest replies are loaded again. This screen enters the channel itself, because it is restored on its own after
 * process death. Unsent replies live only in this ViewModel.
 */
class ThreadViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""
    private val parentMessageId: Long = savedStateHandle[KEY_PARENT_MESSAGE_ID] ?: 0L

    private val _state = MutableStateFlow(ThreadUiState())
    val state: StateFlow<ThreadUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits with the reason once the screen must close. */
    private val _closed = Channel<String>(Channel.CONFLATED)
    val closed: Flow<String> = _closed.receiveAsFlow()
    private var isClosed = false

    /** The SDK has removed the channel from the entered ones, so it is not exited. */
    private var isBanned = false

    private val handlerId = "OPEN_CHANNEL_THREAD_${UUID.randomUUID()}"

    // The state below is touched only on the main thread, where the SDK calls handlers and
    // callbacks by default.

    private var channel: OpenChannel? = null
    private var isEntering = false

    // A reconnection asked to enter while an enter was running, which may fail because of the
    // disconnection.
    private var isEnterPending = false

    /** Increased by every reconnection, which makes the attempts to enter again before it out of date. */
    private var reenterGeneration = 0

    private var parent: BaseMessage? = null
    private var isLoadingParent = false

    /** Newest first. Unsent replies, which have no message ID yet, are found by their request ID. */
    private val sentReplies = mutableListOf<BaseMessage>()
    private val unsentReplies = mutableListOf<BaseMessage>()
    private var hasPrevious = false
    private var isLoadingPrevious = false

    /** Increased by every load of the newest replies, which makes the pages loaded before out of date. */
    private var loadGeneration = 0

    private val replyHandler = UserMessageHandler { message, e -> onSendResult(message, e) }

    init {
        if (channelUrl.isBlank() || parentMessageId <= 0) {
            close(getString(R.string.channel_url_error))
        } else {
            ChannelHolds.hold(channelUrl)
            SendbirdChat.addChannelHandler(handlerId, ChannelHandler())
            viewModelScope.launch { MyMessageChanges.changes.collect(::onMyMessageChanged) }
            viewModelScope.launch {
                var isLoggedIn = false
                ChatSession.connections().collect { isReconnection ->
                    isLoggedIn = true
                    onConnected(isReconnection)
                }
                if (!isLoggedIn) close(getString(CommonR.string.user_id_info_error))
            }
        }
    }

    /** Enters the channel once connected, and again after a reconnection (see [reenterChannel]). */
    private fun onConnected(isReconnection: Boolean) {
        when {
            channel == null && isEntering -> isEnterPending = true
            channel == null -> enterChannel()
            isReconnection -> reenterChannel()
        }
    }

    /**
     * The SDK enters the entered channels again while it reconnects, but when that fails, it drops the
     * channel without an event and no longer delivers its messages. So the channel is entered again
     * here: a temporary error is retried, and other errors, such as a deleted channel or a ban, close
     * the screen. The replies sent, edited or deleted while disconnected are not delivered as events,
     * so the thread is loaded again.
     */
    private fun reenterChannel(generation: Int = ++reenterGeneration, attempt: Int = 1) {
        val channel = channel ?: return
        channel.enter { e ->
            if (!viewModelScope.isActive || generation != reenterGeneration) return@enter
            when {
                e == null -> loadParent()
                !ChatSession.isTemporary(e) -> close("${e.message}")
                // While disconnected, the next reconnection enters instead.
                SendbirdChat.connectionState == ConnectionState.OPEN -> viewModelScope.launch {
                    delay((ENTER_RETRY_DELAY_MS * attempt).coerceAtMost(ENTER_RETRY_MAX_DELAY_MS))
                    if (generation == reenterGeneration) reenterChannel(generation, attempt + 1)
                }
            }
        }
    }

    private fun enterChannel() {
        isEntering = true
        OpenChannel.getChannel(channelUrl) { openChannel, e ->
            if (e != null || openChannel == null || !viewModelScope.isActive) {
                onEnterFailed(e)
                return@getChannel
            }
            openChannel.enter { enterError ->
                if (enterError != null) {
                    onEnterFailed(enterError)
                    return@enter
                }
                isEntering = false
                isEnterPending = false
                // onCleared() ran while entering, so it could not exit the channel.
                if (!viewModelScope.isActive) {
                    if (!ChannelHolds.isHeld(channelUrl)) openChannel.exit(null)
                    return@enter
                }
                channel = openChannel
                loadParent()
            }
        }
    }

    private fun onEnterFailed(e: SendbirdException?) {
        isEntering = false
        if (!viewModelScope.isActive) return
        if (isEnterPending) {
            isEnterPending = false
            enterChannel()
            return
        }
        e?.let { _toasts.trySend("${it.message}") }
    }

    /** Tries again when the parent could not be loaded, for example while offline. */
    fun onScreenResumed() {
        if (channel != null && parent == null) loadParent()
    }

    /** The thread query is a method of the parent message, so the parent is loaded first. */
    private fun loadParent() {
        if (isLoadingParent) return
        isLoadingParent = true
        val params = MessageRetrievalParams(channelUrl, ChannelType.OPEN, parentMessageId)
        BaseMessage.getMessage(params) { message, e ->
            isLoadingParent = false
            if (e != null || message == null) {
                _toasts.trySend("${e?.message}")
                return@getMessage
            }
            onParentChanged(message)
            loadNewestReplies()
        }
    }

    private fun onParentChanged(message: BaseMessage) {
        parent = message
        _state.update { it.copy(parent = ThreadParent(message.senderName(), message.previewText(), message.createdAt)) }
    }

    /** Replaces the loaded replies with the newest ones. */
    private fun loadNewestReplies() {
        val parent = parent ?: return
        val generation = ++loadGeneration
        isLoadingPrevious = false
        parent.getThreadedMessagesByTimestamp(Long.MAX_VALUE, threadParams()) { updatedParent, replies, e ->
            if (generation != loadGeneration) return@getThreadedMessagesByTimestamp
            if (e != null || replies == null) {
                _toasts.trySend("${e?.message}")
                return@getThreadedMessagesByTimestamp
            }
            if (updatedParent != null) onParentChanged(updatedParent)
            hasPrevious = replies.size >= PAGE_SIZE
            sentReplies.clear()
            sentReplies += replies.sortedWith(NEWEST_FIRST)
            publish()
        }
    }

    /** Called when the oldest loaded reply is visible. */
    fun loadPreviousReplies() {
        val parent = parent ?: return
        val oldest = sentReplies.lastOrNull() ?: return
        if (!hasPrevious || isLoadingPrevious) return
        isLoadingPrevious = true
        val generation = loadGeneration
        parent.getThreadedMessagesByTimestamp(oldest.createdAt, threadParams()) { _, replies, e ->
            if (generation != loadGeneration) return@getThreadedMessagesByTimestamp
            isLoadingPrevious = false
            if (e != null || replies == null) {
                _toasts.trySend("${e?.message}")
                return@getThreadedMessagesByTimestamp
            }
            hasPrevious = replies.size >= PAGE_SIZE
            val loadedIds = sentReplies.mapTo(HashSet()) { it.messageId }
            sentReplies += replies.filter { it.messageId !in loadedIds }.sortedWith(NEWEST_FIRST)
            publish()
        }
    }

    private fun threadParams() = ThreadMessageListParams().apply {
        previousResultSize = PAGE_SIZE
        nextResultSize = 0
    }

    /** @return False when the reply cannot be sent yet, so the screen keeps the text. */
    fun sendReply(text: String): Boolean {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return false
        }
        val channel = channel
        if (channel == null || parent == null) {
            _toasts.trySend(getString(R.string.channel_entering_msg))
            return false
        }
        val params = UserMessageCreateParams(text.trim()).apply { parentMessageId = this@ThreadViewModel.parentMessageId }
        unsentReplies.add(0, channel.sendUserMessage(params, replyHandler))
        publish()
        return true
    }

    /** Resends the failed reply itself, which keeps its request ID and its parent. */
    fun resendReply(key: String) {
        val channel = channel ?: return
        val message = unsentReplies.firstOrNull { it.key == key } as? UserMessage ?: return
        if (!message.isResendable) return
        replaceUnsent(channel.resendMessage(message, replyHandler))
    }

    fun removeFailedReply(key: String) {
        if (unsentReplies.removeAll { it.key == key }) publish()
    }

    fun updateReply(key: String, text: String) {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return
        }
        val channel = channel ?: return
        val message = sentReplies.firstOrNull { it.key == key } as? UserMessage ?: return
        channel.updateUserMessage(message.messageId, UserMessageUpdateParams(text.trim())) { updated, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@updateUserMessage
            }
            updated ?: return@updateUserMessage
            replaceSent(updated)
            MyMessageChanges.post(MyMessageChanges.Saved(channelUrl, updated))
        }
    }

    /** Removes the reply once deleted, as the event of a deletion by this user may not come. */
    fun deleteReply(key: String) {
        val channel = channel ?: return
        val message = sentReplies.firstOrNull { it.key == key } ?: return
        channel.deleteMessage(message) { e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@deleteMessage
            }
            removeSent(message.messageId)
            MyMessageChanges.post(MyMessageChanges.Deleted(channelUrl, message.messageId))
        }
    }

    private fun onSendResult(message: BaseMessage?, e: SendbirdException?) {
        if (e != null) _toasts.trySend("${e.message}")
        message ?: return
        if (message.sendingStatus == SendingStatus.SUCCEEDED) {
            unsentReplies.removeAll { it.requestId == message.requestId }
            replaceOrAddSent(message)
            MyMessageChanges.post(MyMessageChanges.Saved(channelUrl, message))
        } else {
            replaceUnsent(message)
        }
    }

    /**
     * Applies the changes made in the chat of this channel: an edit of the parent message, its
     * deletion, and the replies of this thread.
     */
    private fun onMyMessageChanged(change: MyMessageChanges.Change) {
        if (change.channelUrl != channelUrl) return
        when (change) {
            is MyMessageChanges.Saved -> when {
                change.message.messageId == parentMessageId -> onParentChanged(change.message)
                change.message.parentMessageId == parentMessageId -> replaceSent(change.message)
            }
            is MyMessageChanges.Deleted -> onDeleted(change.messageId)
        }
    }

    private fun onDeleted(messageId: Long) {
        if (messageId == parentMessageId) {
            close(getString(R.string.thread_deleted_msg))
        } else {
            removeSent(messageId)
        }
    }

    private fun replaceUnsent(message: BaseMessage) {
        val index = unsentReplies.indexOfFirst { it.requestId == message.requestId }
        if (index < 0) return
        unsentReplies[index] = message
        publish()
    }

    /** A send result or an event can bring a reply that a reload after a reconnection has already loaded. */
    private fun replaceOrAddSent(message: BaseMessage) {
        val index = sentReplies.indexOfFirst { it.messageId == message.messageId }
        if (index >= 0) sentReplies[index] = message else sentReplies.add(0, message)
        publish()
    }

    private fun replaceSent(message: BaseMessage) {
        val index = sentReplies.indexOfFirst { it.messageId == message.messageId }
        if (index < 0) return
        sentReplies[index] = message
        publish()
    }

    private fun removeSent(messageId: Long) {
        if (sentReplies.removeAll { it.messageId == messageId }) publish()
    }

    private fun close(reason: String) {
        if (isClosed) return
        isClosed = true
        _closed.trySend(reason)
    }

    private fun publish() {
        val currentUserId = SendbirdChat.currentUser?.userId
        val items = (unsentReplies + sentReplies).map { message ->
            message.toItem(isMine = currentUserId != null && message.sender?.userId == currentUserId)
        }
        _state.update { it.copy(items = items) }
    }

    /** Replies are text messages in this sample. */
    private fun BaseMessage.toItem(isMine: Boolean): OpenChatItem = OpenChatItem(
        key = key,
        messageId = messageId,
        type = if (isMine) OpenChatItem.Type.SEND else OpenChatItem.Type.RECEIVE,
        text = message,
        isEdited = updatedAt > 0,
        createdAt = createdAt,
        senderName = senderName(),
        status = when (sendingStatus) {
            SendingStatus.SUCCEEDED -> OpenChatItem.Status.SENT
            SendingStatus.PENDING -> OpenChatItem.Status.PENDING
            else -> OpenChatItem.Status.FAILED
        },
        isResendable = isResendable,
        imageUrl = "",
        imageCacheKey = "",
        uploadFile = null,
    )

    override fun onCleared() {
        if (channelUrl.isBlank() || parentMessageId <= 0) return
        SendbirdChat.removeChannelHandler(handlerId)
        if (ChannelHolds.release(channelUrl) && !isBanned) channel?.exit(null)
    }

    private inner class ChannelHandler : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl && message.parentMessageId == parentMessageId) replaceOrAddSent(message)
        }

        override fun onMessageUpdated(channel: BaseChannel, message: BaseMessage) {
            if (channel.url != channelUrl) return
            when {
                message.messageId == parentMessageId -> onParentChanged(message)
                message.parentMessageId == parentMessageId -> replaceSent(message)
            }
        }

        override fun onMessageDeleted(channel: BaseChannel, msgId: Long) {
            if (channel.url == channelUrl) onDeleted(msgId)
        }

        // The SDK sends these events of every channel, group channels included, to every channel handler.
        override fun onChannelDeleted(channelUrl: String, channelType: ChannelType) {
            if (channelUrl == this@ThreadViewModel.channelUrl) close(getString(R.string.channel_deleted_event_msg))
        }

        /** Also for the current user, who then no longer receives the messages of the channel. */
        override fun onUserBanned(channel: BaseChannel, restrictedUser: RestrictedUser) {
            if (channel.url != channelUrl || restrictedUser.userId != SendbirdChat.currentUser?.userId) return
            isBanned = true
            close(getString(CommonR.string.banned_from_channel_msg))
        }
    }

    companion object {
        const val KEY_PARENT_MESSAGE_ID = "parent_message_id"

        private const val PAGE_SIZE = 20
        private const val ENTER_RETRY_DELAY_MS = 3_000L
        private const val ENTER_RETRY_MAX_DELAY_MS = 30_000L

        private val NEWEST_FIRST: Comparator<BaseMessage> =
            compareByDescending<BaseMessage> { it.createdAt }.thenByDescending { it.messageId }

        private fun BaseMessage.senderName(): String = sender?.nickname?.ifBlank { null } ?: sender?.userId.orEmpty()

        /** The request ID for the current user's replies, which stays the same while a reply is pending, failed or sent. */
        private val BaseMessage.key: String
            get() = if (requestId.isNotEmpty() && sender?.userId == SendbirdChat.currentUser?.userId) "req-$requestId" else "id-$messageId"
    }
}
