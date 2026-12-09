package com.sendbird.chat.sample.groupchannel.scheduled.message.ui.scheduledmessages

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.ScheduledFileMessageUpdateParams
import com.sendbird.android.params.ScheduledMessageListQueryParams
import com.sendbird.android.params.ScheduledUserMessageUpdateParams
import com.sendbird.android.scheduled.ScheduledStatus
import com.sendbird.android.scheduled.query.ScheduledMessageListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.R
import com.sendbird.chat.sample.groupchannel.scheduled.message.ui.groupchannel.displayTitle
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** A snapshot of one scheduled message. */
data class ScheduledMessageItem(
    val scheduledMessageId: Long,
    val isImage: Boolean,
    val text: String,
    val scheduledAt: Long,
    val imageUrl: String,
    /** The image URL without the auth token, which stays the same while the URL changes. */
    val imageCacheKey: String,
)

data class ScheduledMessagesUiState(
    /** Null until the channel is loaded. */
    val channelTitle: String? = null,
    /** In the order of the server. */
    val items: List<ScheduledMessageItem> = emptyList(),
    /** True once every page has been loaded and no message is left. */
    val isEmpty: Boolean = false,
)

/**
 * Lists the scheduled messages of a group channel that have not been sent yet, page by page with a
 * scheduled message list query, and sends, cancels, reschedules or edits them.
 *
 * No event tells about scheduled messages, so the list is loaded again after every change, on every
 * return to the screen and after every reconnection.
 */
class ScheduledMessagesViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _state = MutableStateFlow(ScheduledMessagesUiState())
    val state: StateFlow<ScheduledMessagesUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits with the reason once the screen must close. */
    private val _closed = Channel<String>(Channel.CONFLATED)
    val closed: Flow<String> = _closed.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls back by default.
    private var channel: GroupChannel? = null

    /** A page of a replaced query is ignored. */
    private var query: ScheduledMessageListQuery? = null
    private var messages: List<BaseMessage> = emptyList()

    /** The scheduled messages with a change in progress, one change per message at a time. */
    private val changesInProgress = mutableSetOf<Long>()

    /**
     * Loads the first page now and after every reconnection, for as long as the caller collects.
     * The screen collects it while resumed, so that the list is current on every return, when
     * messages may have been sent at their time. Closes the screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            load()
        }
        if (!loggedIn) _closed.trySend(getString(CommonR.string.user_id_info_error))
    }

    private fun load() {
        if (channelUrl.isBlank()) {
            _closed.trySend(getString(R.string.channel_url_error))
            return
        }
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _closed.trySend("${e?.message}")
                return@getChannel
            }
            this.channel = channel
            _state.update { it.copy(channelTitle = channel.displayTitle()) }
            reload()
        }
    }

    /** The list shown before stays until the first page arrives. */
    private fun reload() {
        query = SendbirdChat.createScheduledMessageListQuery(
            ScheduledMessageListQueryParams(
                channelUrl = channelUrl,
                scheduledStatus = listOf(ScheduledStatus.PENDING),
                limit = PAGE_SIZE,
            )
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
            messages = messages + page
            publish()
        }
    }

    /** The message is sent to the channel right away, where the chat shows it, and leaves this list. */
    fun sendNow(scheduledMessageId: Long) = change(scheduledMessageId) { channel, onResult ->
        channel.sendScheduledMessageNow(scheduledMessageId) { onResult(it) }
    }

    fun cancel(scheduledMessageId: Long) = change(scheduledMessageId) { channel, onResult ->
        channel.cancelScheduledMessage(scheduledMessageId) { onResult(it) }
    }

    /** The server takes times from 5 minutes to 30 days ahead, and reports the others as an error. */
    fun reschedule(scheduledMessageId: Long, scheduledAt: Long) {
        when (find(scheduledMessageId)) {
            is UserMessage -> change(scheduledMessageId) { channel, onResult ->
                val params = ScheduledUserMessageUpdateParams().apply { this.scheduledAt = scheduledAt }
                channel.updateScheduledUserMessage(scheduledMessageId, params) { _, e -> onResult(e) }
            }
            is FileMessage -> change(scheduledMessageId) { channel, onResult ->
                val params = ScheduledFileMessageUpdateParams().apply { this.scheduledAt = scheduledAt }
                channel.updateScheduledFileMessage(scheduledMessageId, params) { _, e -> onResult(e) }
            }
            else -> Unit
        }
    }

    fun updateText(scheduledMessageId: Long, text: String) {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return
        }
        if (find(scheduledMessageId) !is UserMessage) return
        change(scheduledMessageId) { channel, onResult ->
            val params = ScheduledUserMessageUpdateParams().apply { message = text.trim() }
            channel.updateScheduledUserMessage(scheduledMessageId, params) { _, e -> onResult(e) }
        }
    }

    /** Runs [action] unless a change of the message is in progress, then loads the list again. */
    private fun change(scheduledMessageId: Long, action: (GroupChannel, (SendbirdException?) -> Unit) -> Unit) {
        val channel = channel ?: return
        if (!changesInProgress.add(scheduledMessageId)) return
        action(channel) { e ->
            changesInProgress -= scheduledMessageId
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@action
            }
            reload()
        }
    }

    private fun find(scheduledMessageId: Long): BaseMessage? =
        messages.firstOrNull { it.scheduledInfo?.scheduledMessageId == scheduledMessageId }

    private fun publish() {
        _state.update { state ->
            state.copy(
                items = messages.mapNotNull { it.toItem() },
                isEmpty = messages.isEmpty() && query?.hasNext == false,
            )
        }
    }

    private fun BaseMessage.toItem(): ScheduledMessageItem? {
        val info = scheduledInfo ?: return null
        val file = this as? FileMessage
        return ScheduledMessageItem(
            scheduledMessageId = info.scheduledMessageId,
            isImage = file != null,
            text = message,
            scheduledAt = info.scheduledAt,
            imageUrl = file?.url.orEmpty(),
            imageCacheKey = file?.plainUrl.orEmpty(),
        )
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
