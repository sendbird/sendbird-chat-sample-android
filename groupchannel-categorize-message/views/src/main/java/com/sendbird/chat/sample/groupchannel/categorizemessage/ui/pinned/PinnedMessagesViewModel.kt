package com.sendbird.chat.sample.groupchannel.categorizemessage.ui.pinned

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.query.PreviousMessageListQuery
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.categorizemessage.ui.groupchannel.PINNED_MESSAGE_TYPE
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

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
    /** Newest first. */
    val items: List<PinnedMessageItem> = emptyList(),
    /** True once the first page has been loaded and holds no message. */
    val isEmpty: Boolean = false,
)

sealed interface PinnedMessagesEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : PinnedMessagesEvent
}

/** Lists the messages of a group channel that have the pinned custom type, newest first. */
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

    // Touched only on the main thread, where the SDK calls back by default.
    private var query: PreviousMessageListQuery? = null
    private var messages: List<BaseMessage> = emptyList()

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
            // Filtered by the server, so that pages are full even when few messages are pinned.
            query = channel.createPreviousMessageListQuery(
                PreviousMessageListQueryParams(customTypesFilter = listOf(PINNED_MESSAGE_TYPE), reverse = true)
            )
            messages = emptyList()
            loadNext()
        }
    }

    /** Loads the next, older page. */
    fun loadNext() {
        val query = query ?: return
        if (query.isLoading || !query.hasMore) return
        query.load { page, e ->
            if (query !== this.query) return@load
            if (e != null || page == null) {
                _toasts.trySend("${e?.message}")
                return@load
            }
            messages = messages + page
            _state.update { PinnedMessagesUiState(items = messages.map { it.toItem() }, isEmpty = messages.isEmpty()) }
        }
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
}
