package com.sendbird.chat.sample.groupchannel.pinnedmessage.ui.pinned

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.query.PinnedMessageListQuery
import com.sendbird.android.params.PinnedMessageListQueryParams
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.UUID

/** A snapshot of one pinned message. */
data class PinnedMessageItem(
    val messageId: Long,
    val isImage: Boolean,
    val text: String,
    val isEdited: Boolean,
    val senderName: String,
    val createdAt: Long,
    val imageUrl: String,
    /** The image URL without the auth token, which stays the same while the URL changes. */
    val imageCacheKey: String,
)

data class PinnedMessagesUiState(
    /** In the order of the server. */
    val items: List<PinnedMessageItem> = emptyList(),
    /** True once every page has been loaded and no message is left. */
    val isEmpty: Boolean = false,
)

sealed interface PinnedMessagesEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : PinnedMessagesEvent
}

/**
 * Lists all pinned messages of a group channel page by page with a pinned message list query, also
 * the ones that the chat screen has not loaded. Any member can unpin them.
 */
class PinnedMessagesViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _state = MutableStateFlow(PinnedMessagesUiState())
    val state: StateFlow<PinnedMessagesUiState> = _state.asStateFlow()

    private val _events = Channel<PinnedMessagesEvent>(Channel.CONFLATED)
    val events: Flow<PinnedMessagesEvent> = _events.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls handlers and callbacks by default.
    private var channel: GroupChannel? = null

    /** A page of a replaced query is ignored. */
    private var query: PinnedMessageListQuery? = null
    private var messages: List<BaseMessage> = emptyList()
    private val unpinsInProgress = mutableSetOf<Long>()

    private val handlerId = "PINNED_MESSAGES_HANDLER_${UUID.randomUUID()}"

    init {
        SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
            override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

            /** A member pinned or unpinned a message, this user included. */
            override fun onPinnedMessageUpdated(channel: GroupChannel) {
                if (channel.url == channelUrl) showList(channel)
            }
        })
    }

    /**
     * Loads the first page now and after every reconnection, for as long as the caller collects.
     * The screen collects it while resumed, so that the list is current on every return. Closes the
     * screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            load()
        }
        if (!loggedIn) _events.trySend(PinnedMessagesEvent.Close(getString(CommonR.string.user_id_info_error)))
    }

    private fun load() {
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _events.trySend(PinnedMessagesEvent.Close("${e?.message}"))
                return@getChannel
            }
            showList(channel)
        }
    }

    /** The list shown before stays until the first page arrives. */
    private fun showList(channel: GroupChannel) {
        this.channel = channel
        query = SendbirdChat.createPinnedMessageListQuery(
            PinnedMessageListQueryParams(ChannelType.GROUP, channel.url).apply { limit = PAGE_SIZE }
        )
        messages = emptyList()
        loadNext()
    }

    /** Loads the next page. A page that failed, for example while offline, is tried again on the next scroll. */
    fun loadNext() {
        val query = query ?: return
        if (query.isLoading || !query.hasNext) return
        query.next { page, e ->
            if (query !== this.query) return@next
            if (e != null || page == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            messages = messages + page.map { it.message }
            publish()
        }
    }

    /** The row is removed once the server has unpinned the message. The pinned message event then reloads the list. */
    fun unpin(messageId: Long) {
        val channel = channel ?: return
        if (!unpinsInProgress.add(messageId)) return
        channel.unpinMessage(messageId) { e ->
            unpinsInProgress -= messageId
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@unpinMessage
            }
            messages = messages.filter { it.messageId != messageId }
            publish()
        }
    }

    private fun publish() {
        _state.value = PinnedMessagesUiState(
            items = messages.map { it.toItem() },
            isEmpty = messages.isEmpty() && query?.hasNext == false,
        )
    }

    private fun BaseMessage.toItem(): PinnedMessageItem {
        val file = this as? FileMessage
        return PinnedMessageItem(
            messageId = messageId,
            isImage = file != null,
            text = message,
            isEdited = updatedAt > 0,
            senderName = sender?.nickname?.ifBlank { null } ?: sender?.userId.orEmpty(),
            createdAt = createdAt,
            imageUrl = file?.url.orEmpty(),
            imageCacheKey = file?.plainUrl.orEmpty(),
        )
    }

    override fun onCleared() {
        SendbirdChat.removeChannelHandler(handlerId)
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
