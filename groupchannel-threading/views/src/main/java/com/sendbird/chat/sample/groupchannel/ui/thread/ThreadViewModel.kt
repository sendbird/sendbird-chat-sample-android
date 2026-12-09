package com.sendbird.chat.sample.groupchannel.ui.thread

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.collection.GroupChannelContext
import com.sendbird.android.collection.MessageCollection
import com.sendbird.android.collection.MessageCollectionInitPolicy
import com.sendbird.android.collection.MessageContext
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.MessageCollectionHandler
import com.sendbird.android.handler.MessageCollectionInitHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.ReplyType
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.MessageCollectionCreateParams
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.MessageRetrievalParams
import com.sendbird.android.params.ThreadMessageListParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.android.params.common.MessagePayloadFilter
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.equalDate
import com.sendbird.chat.module.utils.equalTime
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.ui.groupchannel.GroupChatItem
import com.sendbird.chat.sample.groupchannel.ui.groupchannel.previewText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** The message that the replies of a thread reply to. */
data class ThreadParent(val senderName: String, val text: String, val createdAt: Long)

data class ThreadUiState(
    /** Null until the parent message is loaded. */
    val parent: ThreadParent? = null,
    /** The replies, newest first, which matches the reversed list. */
    val items: List<GroupChatItem> = emptyList(),
)

/**
 * Shows a message and its replies, and sends new replies to it.
 *
 * The SDK has no collection for the replies of one message. The replies are loaded page by page
 * with the thread query of the parent message, and a message collection of the channel, which also
 * includes replies (ReplyType.ALL), reports new, edited and deleted replies as well as this user's
 * pending and failed ones. Its events are filtered by the parent message ID.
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

    // The state below is touched only on the main thread, where the SDK calls handlers, callbacks
    // and collection handlers by default.

    private var channel: GroupChannel? = null
    private var parent: BaseMessage? = null
    private var collection: MessageCollection? = null
    private var isLoadingParent = false

    /** The replies are found by message ID once sent, and by request ID before. */
    private val sentReplies = mutableListOf<BaseMessage>()
    private val unsentReplies = mutableListOf<BaseMessage>()
    private var isFirstPageLoaded = false
    private var hasPrevious = false
    private var isLoadingPrevious = false

    init {
        if (channelUrl.isBlank() || parentMessageId <= 0) {
            close(getString(R.string.channel_url_error))
        } else {
            viewModelScope.launch {
                var loggedIn = false
                ChatSession.connections().collect {
                    loggedIn = true
                    load()
                }
                if (!loggedIn) close(getString(CommonR.string.user_id_info_error))
            }
        }
    }

    /**
     * Loads the channel and the parent message with its newest replies on the first call. After a
     * reconnection the collection adds the replies that were missed, and the newest replies and the
     * parent are loaded again for the edits and deletions of older ones.
     */
    private fun load() {
        val channel = channel
        if (channel != null) {
            loadParent()
            return
        }
        GroupChannel.getChannel(channelUrl) { groupChannel, e ->
            if (!viewModelScope.isActive) return@getChannel
            if (e != null || groupChannel == null) {
                close("${e?.message}")
                return@getChannel
            }
            this.channel = groupChannel
            createCollection(groupChannel)
            loadParent()
        }
    }

    /** Tries again when the parent could not be loaded, for example while offline. */
    fun onScreenResumed() {
        if (channel != null && parent == null) loadParent()
    }

    /** The thread query is a method of the parent message, so the parent is loaded first. */
    private fun loadParent() {
        if (isLoadingParent) return
        isLoadingParent = true
        val params = MessageRetrievalParams(channelUrl, ChannelType.GROUP, parentMessageId)
        BaseMessage.getMessage(params) { message, e ->
            isLoadingParent = false
            if (e != null || message == null) {
                _toasts.trySend("${e?.message}")
                return@getMessage
            }
            onParentChanged(message)
            loadReplies(before = Long.MAX_VALUE)
        }
    }

    private fun onParentChanged(message: BaseMessage) {
        parent = message
        _state.update {
            it.copy(parent = ThreadParent(message.senderName(), message.previewText(), message.createdAt))
        }
    }

    /** Called when the oldest loaded reply is visible. */
    fun loadPreviousReplies() {
        val oldest = sentReplies.lastOrNull() ?: return
        if (!hasPrevious) return
        loadReplies(before = oldest.createdAt)
    }

    /** Loads the replies created before [before], which is Long.MAX_VALUE for the newest ones. */
    private fun loadReplies(before: Long) {
        val parent = parent ?: return
        val isNewest = before == Long.MAX_VALUE
        if (!isNewest) {
            if (isLoadingPrevious) return
            isLoadingPrevious = true
        }
        val params = ThreadMessageListParams().apply {
            previousResultSize = PAGE_SIZE
            nextResultSize = 0
        }
        parent.getThreadedMessagesByTimestamp(before, params) { updatedParent, replies, e ->
            if (!isNewest) isLoadingPrevious = false
            if (e != null || replies == null) {
                _toasts.trySend("${e?.message}")
                return@getThreadedMessagesByTimestamp
            }
            if (updatedParent != null) onParentChanged(updatedParent)
            if (!isNewest || !isFirstPageLoaded) hasPrevious = replies.size >= PAGE_SIZE
            isFirstPageLoaded = true
            upsertReplies(replies)
        }
    }

    private fun createCollection(channel: GroupChannel) {
        collection?.dispose()
        val params = MessageListParams().apply {
            reverse = true
            previousResultSize = PAGE_SIZE
            nextResultSize = PAGE_SIZE
            replyType = ReplyType.ALL
            messagePayloadFilter = MessagePayloadFilter(includeParentMessageInfo = true)
        }
        val newCollection = SendbirdChat.createMessageCollection(
            MessageCollectionCreateParams(channel, params).apply { startingPoint = Long.MAX_VALUE }
        )
        newCollection.messageCollectionHandler = CollectionHandler(newCollection)
        collection = newCollection

        newCollection.initialize(MessageCollectionInitPolicy.CACHE_AND_REPLACE_BY_API, object : MessageCollectionInitHandler {
            /** Shows the cached replies and the unsent ones also while offline. */
            override fun onCacheResult(cachedList: List<BaseMessage>?, e: SendbirdException?) {
                if (newCollection !== collection) return
                unsentReplies.clear()
                unsentReplies += (newCollection.pendingMessages + newCollection.failedMessages).filter(::isReply).sortedWith(NEWEST_FIRST)
                upsertReplies(cachedList.orEmpty())
            }

            override fun onApiResult(apiResultList: List<BaseMessage>?, e: SendbirdException?) {
                if (newCollection !== collection) return
                upsertReplies(apiResultList.orEmpty())
            }
        })
    }

    private fun isReply(message: BaseMessage) = message.parentMessageId == parentMessageId

    private inner class CollectionHandler(private val handlerCollection: MessageCollection) : MessageCollectionHandler {

        private val isStale: Boolean get() = handlerCollection !== collection

        override fun onMessagesAdded(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return
            upsertReplies(messages)
        }

        override fun onMessagesUpdated(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return
            messages.firstOrNull { it.messageId == parentMessageId }?.let(::onParentChanged)
            upsertReplies(messages)
        }

        override fun onMessagesDeleted(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return
            if (messages.any { it.messageId == parentMessageId }) {
                close(getString(R.string.thread_deleted_msg))
                return
            }
            removeReplies(messages)
        }

        override fun onChannelUpdated(context: GroupChannelContext, channel: GroupChannel) {
            if (isStale) return
            this@ThreadViewModel.channel = channel
        }

        /** Also called when the current user left the channel or was banned from it. */
        override fun onChannelDeleted(context: GroupChannelContext, channelUrl: String) {
            if (isStale) return
            close(getString(R.string.channel_deleted_event_msg))
        }

        /** Too many messages were missed to fill in, so the collection and the newest replies are loaded again. */
        override fun onHugeGapDetected() {
            if (isStale) return
            val channel = channel ?: return
            createCollection(channel)
            loadReplies(before = Long.MAX_VALUE)
        }
    }

    /**
     * The collection shows the reply as pending, then as sent or failed, and the SDK sends it once
     * connected when it is sent offline.
     *
     * @return False when the reply cannot be sent yet, so the screen keeps the text.
     */
    fun sendReply(text: String): Boolean {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return false
        }
        val channel = channel
        if (channel == null || parent == null) {
            _toasts.trySend(getString(R.string.message_collection_init_msg))
            return false
        }
        val params = UserMessageCreateParams(text.trim()).apply { parentMessageId = this@ThreadViewModel.parentMessageId }
        channel.sendUserMessage(params, null)
        return true
    }

    /** Resends the failed reply itself, which keeps its request ID and its parent. */
    fun resendReply(key: String) {
        val channel = channel ?: return
        val message = find(key) as? UserMessage ?: return
        if (!message.isResendable) return
        channel.resendMessage(message, null)
    }

    /** Removing a failed message does not raise a collection event, so the row is removed here. */
    fun removeFailedReply(key: String) {
        val collection = collection ?: return
        val message = find(key) ?: return
        collection.removeFailedMessages(listOf(message)) { _, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@removeFailedMessages
            }
            removeReplies(listOf(message))
        }
    }

    /** The collection shows the edited reply (onMessagesUpdated). */
    fun updateReply(key: String, text: String) {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return
        }
        val channel = channel ?: return
        val message = find(key) as? UserMessage ?: return
        channel.updateUserMessage(message.messageId, UserMessageUpdateParams(text.trim())) { _, e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    /** The collection removes the deleted reply (onMessagesDeleted). */
    fun deleteReply(key: String) {
        val channel = channel ?: return
        val message = find(key) ?: return
        channel.deleteMessage(message) { e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    private fun close(reason: String) {
        if (isClosed) return
        isClosed = true
        _closed.trySend(reason)
    }

    private fun find(key: String): BaseMessage? =
        unsentReplies.firstOrNull { it.key == key } ?: sentReplies.firstOrNull { it.key == key }

    /** Adds the replies of this thread among [messages], or replaces the ones already shown. */
    private fun upsertReplies(messages: List<BaseMessage>) {
        for (message in messages.filter(::isReply)) {
            removeUnsent(message.requestId)
            if (message.sendingStatus == SendingStatus.SUCCEEDED) {
                val index = sentReplies.indexOfFirst { it.messageId == message.messageId }
                if (index >= 0) sentReplies[index] = message else sentReplies.insertSorted(message)
            } else {
                unsentReplies.insertSorted(message)
            }
        }
        publish()
    }

    private fun removeReplies(messages: List<BaseMessage>) {
        for (message in messages) {
            if (message.sendingStatus == SendingStatus.SUCCEEDED) {
                sentReplies.removeAll { it.messageId == message.messageId }
            } else {
                removeUnsent(message.requestId)
            }
        }
        publish()
    }

    private fun removeUnsent(requestId: String) {
        if (requestId.isNotEmpty()) unsentReplies.removeAll { it.requestId == requestId }
    }

    private fun publish() {
        val currentUserId = SendbirdChat.currentUser?.userId
        val messages = unsentReplies + sentReplies
        val items = messages.mapIndexed { index, message ->
            message.toItem(
                isMine = currentUserId != null && message.sender?.userId == currentUserId,
                newer = messages.getOrNull(index - 1),
                older = messages.getOrNull(index + 1),
            )
        }
        _state.update { it.copy(items = items) }
    }

    /** Replies are text messages in this sample. */
    private fun BaseMessage.toItem(isMine: Boolean, newer: BaseMessage?, older: BaseMessage?): GroupChatItem {
        val isSent = sendingStatus == SendingStatus.SUCCEEDED
        val senderId = sender?.userId
        return GroupChatItem(
            key = key,
            messageId = messageId,
            type = if (isMine) GroupChatItem.Type.SEND else GroupChatItem.Type.RECEIVE,
            text = message,
            isEdited = updatedAt > 0,
            createdAt = createdAt,
            senderName = senderName(),
            showName = isSent && (senderId == null || older?.sender?.userId != senderId),
            showDate = isSent && (older == null || !createdAt.equalDate(older.createdAt)),
            showTime = isSent && (newer == null || !createdAt.equalTime(newer.createdAt) || newer.sender?.userId != senderId),
            status = when (sendingStatus) {
                SendingStatus.SUCCEEDED -> GroupChatItem.Status.SENT
                SendingStatus.PENDING -> GroupChatItem.Status.PENDING
                else -> GroupChatItem.Status.FAILED
            },
            isResendable = isResendable,
            imageUrl = "",
            imageCacheKey = "",
            uploadFile = null,
        )
    }

    override fun onCleared() {
        collection?.dispose()
        collection = null
    }

    companion object {
        const val KEY_PARENT_MESSAGE_ID = "parent_message_id"

        private const val PAGE_SIZE = 20

        private val NEWEST_FIRST: Comparator<BaseMessage> =
            compareByDescending<BaseMessage> { it.createdAt }.thenByDescending { it.messageId }

        private fun MutableList<BaseMessage>.insertSorted(message: BaseMessage) {
            val index = indexOfFirst { NEWEST_FIRST.compare(it, message) >= 0 }
            add(if (index >= 0) index else size, message)
        }

        private fun BaseMessage.senderName(): String = sender?.nickname?.ifBlank { null } ?: sender?.userId.orEmpty()

        /** The request ID for the current user's replies, which stays the same while a reply is pending, failed or sent. */
        private val BaseMessage.key: String
            get() = if (requestId.isNotEmpty() && sender?.userId == SendbirdChat.currentUser?.userId) "req-$requestId" else "id-$messageId"
    }
}
