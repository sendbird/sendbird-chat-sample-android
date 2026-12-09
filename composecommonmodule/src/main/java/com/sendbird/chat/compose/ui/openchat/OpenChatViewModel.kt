package com.sendbird.chat.compose.ui.openchat

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import androidx.navigation.toRoute
import com.sendbird.android.ConnectionState
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.channel.MessageResult
import com.sendbird.android.ktx.channel.ProgressMessageResult
import com.sendbird.android.ktx.extension.channel.awaitDelete
import com.sendbird.android.ktx.extension.channel.awaitEnter
import com.sendbird.android.ktx.extension.channel.awaitExit
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitGetMessageChangeLogsSinceTimestamp
import com.sendbird.android.ktx.extension.channel.awaitGetMessageChangeLogsSinceToken
import com.sendbird.android.ktx.extension.channel.awaitGetMessagesByTimestamp
import com.sendbird.android.ktx.extension.channel.awaitUpdateChannel
import com.sendbird.android.ktx.extension.channel.awaitUpdateUserMessage
import com.sendbird.android.ktx.extension.channel.resendMessageFlow
import com.sendbird.android.ktx.extension.channel.resendMessageWithProgressFlow
import com.sendbird.android.ktx.extension.channel.sendFileMessageWithProgressFlow
import com.sendbird.android.ktx.extension.channel.sendUserMessageFlow
import com.sendbird.android.ktx.extension.message.query.awaitLoad
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.message.UserMessage
import com.sendbird.android.message.query.PreviousMessageListQuery
import com.sendbird.android.params.MessageChangeLogsParams
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.OpenChannelUpdateParams
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.OpenChannelEvent
import com.sendbird.chat.compose.data.awaitDeleteMessage
import com.sendbird.chat.compose.data.connectionLosses
import com.sendbird.chat.compose.data.copyToUploads
import com.sendbird.chat.compose.data.deleteUpload
import com.sendbird.chat.compose.data.isTemporarySendbirdError
import com.sendbird.chat.compose.data.openChannelEvents
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.data.toFileMessageParams
import com.sendbird.chat.compose.ui.chat.ChatItem
import com.sendbird.chat.compose.ui.chat.DeliveryStatus
import com.sendbird.chat.compose.ui.chat.LatestMessage
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.chat.ViewModelChatHandle
import com.sendbird.chat.compose.ui.chat.baseStatus
import com.sendbird.chat.compose.ui.chat.buildChatItems
import com.sendbird.chat.compose.ui.chat.decorated
import com.sendbird.chat.compose.ui.chat.itemKey
import com.sendbird.chat.compose.ui.navigation.OpenChatDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class OpenChatUiState(
    val title: String = "",
    val participantCount: Int = 0,
    /** Only operators can rename or delete an open channel. */
    val canManageChannel: Boolean = false,
    val isLoading: Boolean = true,
    val isChannelReady: Boolean = false,
    val items: List<ChatItem> = emptyList(),
    val isLoadingPrevious: Boolean = false,
    /** Set when a page of older messages failed. No more pages load until it is retried. */
    val previousPageError: String? = null,
    val uploadProgress: Map<String, Int> = emptyMap(),
    /** The ID of the message the input edits, else null. */
    val editingMessageId: Long? = null,
)

sealed interface OpenChatEvent {
    data class ShowMessage(val text: String) : OpenChatEvent
    data object Close : OpenChatEvent
    data class FollowLatest(val message: LatestMessage) : OpenChatEvent
}

/**
 * Open chat: enters the channel on open and exits when the screen is gone.
 *
 * This view model keeps the message list itself: history from a [PreviousMessageListQuery], live
 * changes from an open channel handler, and the pending, sent or failed results of its own sends.
 */
class OpenChatViewModel(
    private val savedStateHandle: SavedStateHandle,
    private val appContext: Context,
    /** Outlives this view model, so the channel can still be exited after the screen closes. */
    private val appScope: CoroutineScope,
    private val customization: SampleCustomization,
) : ViewModel() {

    val channelUrl = savedStateHandle.toRoute<OpenChatDestination>().channelUrl

    private val _state = MutableStateFlow(OpenChatUiState(editingMessageId = savedStateHandle[EDITING_KEY]))
    val state: StateFlow<OpenChatUiState> = _state.asStateFlow()

    private val _events = Channel<OpenChatEvent>(Channel.BUFFERED)
    val events: Flow<OpenChatEvent> = _events.receiveAsFlow()

    @OptIn(SavedStateHandleSaveableApi::class)
    val input: TextFieldState = savedStateHandle.saveable(INPUT_KEY, saver = TextFieldState.Saver) { TextFieldState() }

    private var channel: OpenChannel? = null

    /** The channel being entered, so that it is exited also when the screen closes before enter() returns. */
    private var enteringChannel: OpenChannel? = null
    private var previousQuery: PreviousMessageListQuery? = null

    /** Messages by [itemKey]. Only touched on the main thread. */
    private val messages = LinkedHashMap<String, BaseMessage>()
    private val myUserId: String? get() = SendbirdChat.currentUser?.userId
    private var isCleared = false

    /** A deleted channel can't be exited. */
    private var isChannelDeleted = false
    private var isBanned = false

    /** The rename or deletion of the channel in progress. Only one runs at a time. */
    private var channelChange: Job? = null

    /**
     * The createdAt of the newest sent message when the connection dropped, or 0 when none was loaded.
     * The catch-up after the reconnection starts there. Null once a catch-up succeeded.
     */
    private var missedSince: Long? = null

    /** Conflated, so a burst of SDK events causes at most one pending rebuild. */
    private val rebuildRequests = Channel<Unit>(Channel.CONFLATED)

    /** For the samples. */
    internal val handle = ViewModelChatHandle(
        channelUrl = channelUrl,
        scope = viewModelScope,
        currentChannel = { channel },
        messageOfItem = ::messageOf,
        messageWithId = ::messageById,
        show = ::showMessage,
        rebuild = ::refresh,
        replace = ::replaceMessage,
        remove = ::removeMessage,
    )

    init {
        viewModelScope.launch {
            for (request in rebuildRequests) rebuildItems()
        }
        viewModelScope.launch {
            runCatchingCancellable {
                OpenChannel.awaitGetChannel(channelUrl).also { openChannel ->
                    enteringChannel = openChannel
                    openChannel.awaitEnter()
                }
            }.onSuccess { openChannel ->
                channel = openChannel
                viewModelScope.launch { customization.onChatOpened(handle) }
                _state.update { it.copy(isChannelReady = true) }
                updateChannelInfo(openChannel)
                previousQuery = openChannel.createPreviousMessageListQuery(previousMessageListQueryParams())
                launch { openChannelEvents(channelUrl).collect(::onChannelEvent) }
                launch { connectionLosses().collect { onConnectionLost() } }
                launch { reconnections().collectLatest { reenterAfterReconnect(openChannel) } }
                loadPrevious()
            }.onFailure { e ->
                _state.update { it.copy(isLoading = false) }
                showError(e)
            }
        }
    }

    private fun onChannelEvent(event: OpenChannelEvent) {
        when (event) {
            is OpenChannelEvent.MessageReceived -> {
                upsert(event.message)
                followLatest(event.message, isMine = false)
            }
            is OpenChannelEvent.MessageUpdated -> upsert(event.message)
            is OpenChannelEvent.MessageDeleted -> removeMessage(event.messageId)
            is OpenChannelEvent.ChannelChanged -> updateChannelInfo(event.channel)
            is OpenChannelEvent.ChannelDeleted -> onChannelDeleted()
            is OpenChannelEvent.CurrentUserBanned -> onBanned()
        }
    }

    private fun onChannelDeleted() {
        isChannelDeleted = true
        _events.trySend(OpenChatEvent.Close)
    }

    /** The SDK has removed the channel from the entered ones, so it is not exited. */
    private fun onBanned() {
        isBanned = true
        _events.trySend(OpenChatEvent.Close)
    }

    /** Also after the operators changed. */
    private fun updateChannelInfo(openChannel: OpenChannel) {
        _state.update {
            it.copy(
                title = openChannel.name,
                participantCount = openChannel.participantCount,
                canManageChannel = openChannel.isOperator(SendbirdChat.currentUser),
            )
        }
    }

    private fun upsert(message: BaseMessage) {
        put(message)
        requestRebuild()
    }

    /** Only for the messages that arrive or that the user sends, not for loaded pages or filled gaps. */
    private fun followLatest(message: BaseMessage, isMine: Boolean) {
        _events.trySend(OpenChatEvent.FollowLatest(LatestMessage(keyOf(message) ?: message.itemKey(myUserId), isMine)))
    }

    private fun put(message: BaseMessage) {
        messages[keyOf(message) ?: message.itemKey(myUserId)] = message
    }

    /** Adds a loaded message unless an event or a send already added a newer copy of it. */
    private fun add(message: BaseMessage) {
        messages.putIfAbsent(keyOf(message) ?: message.itemKey(myUserId), message)
    }

    /** The key of the loaded copy of [message]. A copy from the server may have a different [itemKey]. */
    private fun keyOf(message: BaseMessage): String? =
        messages.entries.firstOrNull { (_, m) -> m.messageId != 0L && m.messageId == message.messageId }?.key

    /**
     * The SDK enters the entered channels again while it reconnects, but when that fails, it drops the
     * channel without an event and no longer delivers its messages. So the channel is entered again
     * here: a temporary error is retried, and other errors, such as a deleted channel or a ban, close
     * the chat. Then the chat catches up on what it missed.
     */
    private suspend fun reenterAfterReconnect(openChannel: OpenChannel) {
        var attempt = 1
        while (true) {
            val error = runCatchingCancellable { openChannel.awaitEnter() }.exceptionOrNull() ?: break
            if (!error.isTemporarySendbirdError) {
                showError(error)
                _events.trySend(OpenChatEvent.Close)
                return
            }
            // While disconnected, the next reconnection enters instead.
            if (SendbirdChat.connectionState != ConnectionState.OPEN) return
            delay((RETRY_DELAY_MILLIS * attempt++).coerceAtMost(RETRY_MAX_DELAY_MILLIS))
        }
        catchUpAfterReconnect(openChannel)
    }

    /**
     * Messages that arrive once the channel is entered again are newer than the missed ones, so the
     * catch-up starts from the newest message loaded before the connection dropped. A catch-up that
     * has not succeeded yet keeps its starting point across further disconnections.
     */
    private fun onConnectionLost() {
        if (missedSince == null) missedSince = newestSentAt() ?: 0L
    }

    private fun newestSentAt(): Long? =
        messages.values.filter { it.sendingStatus == SendingStatus.SUCCEEDED }.maxOfOrNull { it.createdAt }

    /**
     * After a reconnect the channel is entered again. This fetches the messages sent while
     * disconnected, then the changelogs for edits and deletions since then. When too many messages
     * were missed, none was loaded, or the gap can't be loaded, it loads the latest page instead.
     * A temporary failure is retried while connected; once disconnected, the next reconnection
     * catches up from the same point.
     */
    private suspend fun catchUpAfterReconnect(openChannel: OpenChannel) {
        val since = missedSince ?: newestSentAt() ?: 0L
        missedSince = since
        var latestOnly = since == 0L
        var attempt = 1
        while (true) {
            val error = runCatchingCancellable {
                if (!latestOnly && !loadGap(openChannel, since)) latestOnly = true
                if (latestOnly) loadLatest(openChannel)
            }.exceptionOrNull()
            requestRebuild()
            when {
                error == null -> {
                    missedSince = null
                    return
                }
                error.isTemporarySendbirdError -> {
                    if (SendbirdChat.connectionState != ConnectionState.OPEN) return
                    delay((RETRY_DELAY_MILLIS * attempt++).coerceAtMost(RETRY_MAX_DELAY_MILLIS))
                }
                latestOnly -> {
                    showError(error)
                    return
                }
                else -> latestOnly = true
            }
        }
    }

    /**
     * Loads the latest page with a new query. Sent messages older than that page are dropped, so the
     * list has no gap. Messages that arrived meanwhile, and unsent ones, stay.
     */
    private suspend fun loadLatest(openChannel: OpenChannel) {
        val query = openChannel.createPreviousMessageListQuery(previousMessageListQueryParams())
        previousQuery = query
        _state.update { it.copy(previousPageError = null) }
        val page = query.awaitLoad()
        page.minOfOrNull { it.createdAt }?.let { oldest ->
            messages.values.removeAll { it.sendingStatus == SendingStatus.SUCCEEDED && it.createdAt < oldest }
        }
        page.forEach(::add)
    }

    /** Returns false when too many messages were missed to fill the gap. */
    private suspend fun loadGap(openChannel: OpenChannel, newest: Long): Boolean {
        // The same messages as the history, such as the replies that a sample asks for.
        val history = previousMessageListQueryParams()
        val params = MessageListParams().apply {
            nextResultSize = GAP_LIMIT
            replyType = history.replyType
            messagePayloadFilter = history.messagePayloadFilter
            messageTypeFilter = history.messageTypeFilter
            history.customTypesFilter?.let { customTypes = it }
            history.senderUserIdsFilter?.let { senderUserIds = it }
        }
        val missed = openChannel.awaitGetMessagesByTimestamp(newest, params)
        if (missed.size >= GAP_LIMIT) return false
        missed.forEach(::put)

        val changeLogsParams = MessageChangeLogsParams(history.messagePayloadFilter, history.replyType)
        var changes = openChannel.awaitGetMessageChangeLogsSinceTimestamp(newest, changeLogsParams)
        while (true) {
            // Updates to messages that were never loaded would leave holes in the list.
            changes.updatedMessages.filter { keyOf(it) != null }.forEach(::put)
            messages.values.removeAll { it.messageId in changes.deletedMessageIds }
            if (!changes.hasMore) break
            changes = openChannel.awaitGetMessageChangeLogsSinceToken(changes.token, changeLogsParams)
        }
        return true
    }

    private fun remove(key: String) {
        messages.remove(key)
        requestRebuild()
    }

    private fun requestRebuild() {
        rebuildRequests.trySend(Unit)
    }

    private suspend fun rebuildItems() {
        val myUserId = myUserId
        // Sent messages by time, then the current user's pending and failed messages.
        val (sent, unsent) = messages.values.partition { it.sendingStatus == SendingStatus.SUCCEEDED }
        val ordered = sent.sortedBy { it.createdAt } + unsent.sortedBy { it.createdAt }
        val items = withContext(Dispatchers.Default) {
            buildChatItems(ordered, myUserId) { message ->
                if (message.sendingStatus == SendingStatus.SUCCEEDED) DeliveryStatus.None else message.baseStatus()
            }
        }
        _state.update { it.copy(items = items.decorated(messages::get, customization::decorateMessage)) }
    }

    fun loadPrevious() {
        val query = previousQuery ?: return
        val state = _state.value
        if (state.isLoadingPrevious || state.previousPageError != null || !query.hasMore) return
        _state.update { it.copy(isLoadingPrevious = true) }
        viewModelScope.launch {
            val result = runCatchingCancellable { query.awaitLoad() }
            // A reconnect may have replaced the query while this page was loading.
            val isCurrent = query === previousQuery
            if (isCurrent) result.onSuccess { page -> page.forEach(::add) }
            val error = result.exceptionOrNull()?.takeIf { isCurrent }?.toUserMessage()
            _state.update { it.copy(isLoading = false, isLoadingPrevious = false, previousPageError = error) }
            requestRebuild()
        }
    }

    fun retryPreviousPage() {
        _state.update { it.copy(previousPageError = null) }
        loadPrevious()
    }

    fun onSend() {
        val openChannel = channel ?: return
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        val editingMessageId = _state.value.editingMessageId
        setEditing(null)
        input.clearText()

        viewModelScope.launch {
            if (editingMessageId != null) {
                val params = UserMessageUpdateParams(text).also { customization.userMessageUpdateParams(it, openChannel) }
                runCatchingCancellable { openChannel.awaitUpdateUserMessage(editingMessageId, params) }
                    .onSuccess(::upsert)
                    .onFailure(::showError)
                return@launch
            }
            openChannel.sendUserMessageFlow(UserMessageCreateParams(text).also { customization.userMessageCreateParams(it, openChannel) }).collectResult()
        }
    }

    private suspend fun <T : BaseMessage> Flow<MessageResult<T>>.collectResult() {
        catch { showError(it) }.collect { result ->
            when (result) {
                is MessageResult.Pending -> {
                    upsert(result.message)
                    followLatest(result.message, isMine = true)
                }
                is MessageResult.Success -> {
                    upsert(result.message)
                    reportSent(result.message)
                }
                is MessageResult.Failure -> {
                    upsert(result.failedMessage)
                    showError(result.e)
                }
            }
        }
    }

    fun onFilePicked(uri: Uri) {
        val openChannel = channel ?: return
        viewModelScope.launch {
            val picked = runCatchingCancellable { appContext.copyToUploads(uri) }
                .onFailure(::showError)
                .getOrNull() ?: return@launch
            openChannel.sendFileMessageWithProgressFlow(picked.toFileMessageParams()).collectFileResult(picked.file)
        }
    }

    /**
     * Collected in [appScope]: cancelling the flow does not stop the SDK upload, so its result must
     * still be seen after this view model is gone.
     */
    private fun Flow<ProgressMessageResult<FileMessage>>.collectFileResult(upload: File?) {
        appScope.launch { collectFileResultHere(upload) }
    }

    private suspend fun Flow<ProgressMessageResult<FileMessage>>.collectFileResultHere(upload: File?) {
        var requestId: String? = null
        catch { showError(it) }.collect { result ->
            when (result) {
                is ProgressMessageResult.Pending -> {
                    requestId = result.message.requestId
                    upsert(result.message)
                    followLatest(result.message, isMine = true)
                }
                is ProgressMessageResult.Progress -> requestId?.let { id ->
                    val percent = if (result.totalBytesToSend > 0) {
                        (result.totalBytesSent * 100L / result.totalBytesToSend).toInt()
                    } else {
                        0
                    }
                    _state.update { it.copy(uploadProgress = it.uploadProgress + (id to percent)) }
                }
                is ProgressMessageResult.Success -> {
                    clearProgress(requestId)
                    upsert(result.message)
                    reportSent(result.message)
                    appContext.deleteUpload(upload)
                }
                is ProgressMessageResult.Failure -> {
                    clearProgress(requestId)
                    upsert(result.failedMessage)
                    showError(result.e)
                    // The screen is gone, so nothing can resend this message.
                    if (isCleared) appContext.deleteUpload(upload)
                }
            }
        }
    }

    private fun reportSent(message: BaseMessage) {
        viewModelScope.launch { customization.onMessageSent(message, handle) }
    }

    private fun clearProgress(requestId: String?) {
        if (requestId != null) _state.update { it.copy(uploadProgress = it.uploadProgress - requestId) }
    }

    fun onStartEdit(item: MessageItem) {
        setEditing(item.messageId)
        input.setTextAndPlaceCursorAtEnd(item.text)
    }

    fun onCancelEdit() {
        setEditing(null)
        input.clearText()
    }

    private fun setEditing(messageId: Long?) {
        savedStateHandle[EDITING_KEY] = messageId
        _state.update { it.copy(editingMessageId = messageId) }
    }

    fun onDelete(item: MessageItem) {
        val openChannel = channel ?: return
        val message = messages[item.key] ?: return
        if (message.sendingStatus != SendingStatus.SUCCEEDED) {
            // Failed messages only exist on this device.
            remove(item.key)
            if (message is FileMessage) {
                viewModelScope.launch { appContext.deleteUpload(message.messageCreateParams?.file) }
            }
            return
        }
        viewModelScope.launch {
            runCatchingCancellable { openChannel.awaitDeleteMessage(message) }
                .onSuccess { remove(item.key) }
                .onFailure(::showError)
        }
    }

    /** The participants see the new name through the channel's change event. */
    fun onRenameChannel(name: String) {
        val openChannel = channel ?: return
        if (channelChange?.isActive == true) return
        channelChange = viewModelScope.launch {
            runCatchingCancellable { openChannel.awaitUpdateChannel(OpenChannelUpdateParams().apply { this.name = name }) }
                .onSuccess(::updateChannelInfo)
                .onFailure(::showError)
        }
    }

    /** The chats of the participants close on the deletion event of the channel. */
    fun onDeleteChannel() {
        val openChannel = channel ?: return
        if (channelChange?.isActive == true) return
        channelChange = viewModelScope.launch {
            runCatchingCancellable { openChannel.awaitDelete() }
                .onSuccess { onChannelDeleted() }
                .onFailure(::showError)
        }
    }

    fun onResend(item: MessageItem) {
        val openChannel = channel ?: return
        val message = messages[item.key] ?: return
        viewModelScope.launch {
            when (message) {
                is UserMessage -> openChannel.resendMessageFlow(message).collectResult()
                is FileMessage -> openChannel.resendMessageWithProgressFlow(message)
                    .collectFileResult(message.messageCreateParams?.file)
                else -> Unit
            }
        }
    }

    private fun showError(throwable: Throwable) {
        _events.trySend(OpenChatEvent.ShowMessage(throwable.toUserMessage()))
    }

    private fun previousMessageListQueryParams() =
        PreviousMessageListQueryParams(limit = PAGE_SIZE).also { customization.previousMessageListQueryParams(it) }

    // For the samples, through ChatHandle.

    val currentChannel: OpenChannel? get() = channel

    fun messageOf(item: MessageItem): BaseMessage? = messages[item.key]

    fun messageById(messageId: Long): BaseMessage? = messages.values.firstOrNull { it.messageId == messageId }

    fun showMessage(text: String) {
        _events.trySend(OpenChatEvent.ShowMessage(text))
    }

    /** Builds the list again, for example after a sample changed a message in place. */
    fun refresh() = requestRebuild()

    fun replaceMessage(message: BaseMessage) {
        val key = keyOf(message) ?: return
        if (messages.getValue(key).updatedAt > message.updatedAt) return
        messages[key] = message
        requestRebuild()
    }

    fun removeMessage(messageId: Long) {
        if (messages.values.removeAll { it.messageId == messageId }) requestRebuild()
    }

    override fun onCleared() {
        isCleared = true
        // Without local caching the SDK does not resend failed messages by itself, so nothing can
        // upload these copies once this screen is gone.
        val failedUploads = messages.values
            .filter { it.sendingStatus == SendingStatus.FAILED || it.sendingStatus == SendingStatus.CANCELED }
            .mapNotNull { (it as? FileMessage)?.messageCreateParams?.file }
        appScope.launch { failedUploads.forEach { appContext.deleteUpload(it) } }
        // The SDK sends enter and exit in order over its connection, so an exit right after an enter
        // that has not returned yet still leaves the channel.
        val openChannel = (channel ?: enteringChannel)?.takeUnless { isChannelDeleted || isBanned } ?: return
        appScope.launch { runCatchingCancellable { openChannel.awaitExit() } }
    }

    private companion object {
        const val INPUT_KEY = "input"
        const val EDITING_KEY = "editingMessageId"
        const val PAGE_SIZE = 30
        const val GAP_LIMIT = 100
        const val RETRY_DELAY_MILLIS = 3_000L
        const val RETRY_MAX_DELAY_MILLIS = 30_000L
    }
}
