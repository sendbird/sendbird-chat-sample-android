package com.sendbird.chat.sample.openchannel.ui.openchannel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.ConnectionState
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.ConnectionHandler
import com.sendbird.android.handler.FileMessageHandler
import com.sendbird.android.handler.GetMessageChangeLogsHandler
import com.sendbird.android.handler.OpenChannelHandler
import com.sendbird.android.handler.UserMessageHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.ReplyType
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.message.ThumbnailSize
import com.sendbird.android.message.UserMessage
import com.sendbird.android.message.query.PreviousMessageListQuery
import com.sendbird.android.params.FileMessageCreateParams
import com.sendbird.android.params.MessageChangeLogsParams
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.OpenChannelUpdateParams
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.android.params.common.MessagePayloadFilter
import com.sendbird.android.user.RestrictedUser
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.UploadCopies
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.openchannel.R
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
import java.io.File
import java.util.UUID

/** A snapshot of one message row. The SDK changes messages in place, so rows are rebuilt on every change. */
data class OpenChatItem(
    val key: String,
    val type: Type,
    val text: String,
    val isEdited: Boolean,
    val createdAt: Long,
    val senderName: String,
    val status: Status,
    /** Only failures such as network errors can be resent. The SDK refuses the others. */
    val isResendable: Boolean,
    val imageUrl: String,
    /** The image URL without the auth token, which stays the same while the URL changes. */
    val imageCacheKey: String,
    /** The copy of the picked file, shown until the message is sent. */
    val uploadFile: File?,
) {
    enum class Type { SEND, RECEIVE, SEND_IMAGE, RECEIVE_IMAGE }
    enum class Status { SENT, PENDING, FAILED }
}

data class OpenChatUiState(
    /** Null until the channel is entered. */
    val title: String? = null,
    val channelName: String = "",
    /** Newest first, which matches the reversed list. */
    val items: List<OpenChatItem> = emptyList(),
    /** Deleting the channel. */
    val isBusy: Boolean = false,
    /** Kept in the channel metadata, so it is the same for every participant. */
    val isDarkMode: Boolean = false,
    /** Asks the screen to show the newest message once these items are shown, until it reports onScrollRequestHandled(). */
    val scrollRequest: Long? = null,
)

/** @property reason Shown when the screen closes, if any. */
data class OpenChatClose(val reason: String?)

/**
 * Shows the messages of an open channel, which a user must enter to send and receive its messages.
 *
 * Open channels are not cached, and their messages missed while disconnected are not delivered as
 * events. So this screen enters the channel once connected, and enters it again and loads what it
 * missed after every reconnection. Unsent messages live only in this ViewModel.
 */
class OpenChatViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _state = MutableStateFlow(OpenChatUiState(title = savedStateHandle[Constants.INTENT_KEY_CHANNEL_TITLE]))
    val state: StateFlow<OpenChatUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits once the screen must close. */
    private val _closed = Channel<OpenChatClose>(Channel.CONFLATED)
    val closed: Flow<OpenChatClose> = _closed.receiveAsFlow()
    private var isClosed = false

    /** The SDK has removed the channel from the entered ones, so it is not exited. */
    private var isBanned = false

    private val handlerId = "OPEN_CHANNEL_CHAT_${UUID.randomUUID()}"

    // The state below is touched only on the main thread, where the SDK calls handlers and
    // callbacks by default.

    private var channel: OpenChannel? = null
    private var isEntering = false

    // A reconnection asked to enter while an enter was running, which may fail because of the
    // disconnection.
    private var isEnterPending = false
    private var enterRetries = 0

    /** Increased by every reconnection, which makes the attempts to enter again before it out of date. */
    private var reenterGeneration = 0

    private var query: PreviousMessageListQuery? = null

    /** Increased by every catch-up after a reconnection, which makes the results of the earlier ones out of date. */
    private var catchUpGeneration = 0

    /**
     * The createdAt of the newest sent message when the connection dropped, or 0 when none was loaded.
     * The catch-up after the reconnection starts there. Null once a catch-up succeeded.
     */
    private var missedSince: Long? = null

    /**
     * The changes to the sent messages while the latest messages load, such as a message received
     * or sent meanwhile. The result may miss them, so they are applied to it again. Null while no
     * such load runs.
     */
    private var changesDuringLoad: MutableList<() -> Unit>? = null

    /** Newest first. Unsent messages, which have no message ID yet, are found by their request ID. */
    private val unsentMessages = mutableListOf<BaseMessage>()
    private val sentMessages = mutableListOf<BaseMessage>()

    /**
     * The user's actions that came before the channel was entered, such as the result of a picker
     * or a dialog that arrives right after the screen was recreated.
     */
    private val actionsWaitingForEnter = mutableListOf<() -> Unit>()

    private var nextScrollRequestId = 0L

    private var isChangingDarkMode = false

    private val userMessageHandler = UserMessageHandler { message, e -> onSendResult(message, e) }

    init {
        if (channelUrl.isBlank()) {
            close(getString(R.string.channel_url_error))
        } else {
            holdChannel(channelUrl)
            SendbirdChat.addChannelHandler(handlerId, ChannelHandler())
            SendbirdChat.addConnectionHandler(handlerId, ConnectionLossHandler())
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

    /**
     * Enters the channel once connected, also when entering failed before, for example after
     * starting offline. After a reconnection it enters the channel again (see [reenterChannel]).
     */
    private fun onConnected(isReconnection: Boolean) {
        when {
            channel == null && isEntering -> isEnterPending = true
            channel == null -> enterChannel()
            isReconnection -> {
                reenterChannel()
                loadDarkMode()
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
                    if (!isChannelHeld(channelUrl)) openChannel.exit(null)
                    return@enter
                }
                onEntered(openChannel)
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
        // Such as a deleted channel, or a user banned from it.
        if (!ChatSession.isTemporary(e)) {
            close(e?.message)
            return
        }
        _toasts.trySend("${e?.message}")
        retryEnter()
    }

    /**
     * Enters again after a delay that grows with each failure. While disconnected, the next
     * reconnection enters instead (onConnected()).
     */
    private fun retryEnter() {
        if (SendbirdChat.connectionState != ConnectionState.OPEN) return
        val delayMs = (RETRY_DELAY_MS * ++enterRetries).coerceAtMost(RETRY_MAX_DELAY_MS)
        viewModelScope.launch {
            delay(delayMs)
            if (channel == null && !isEntering) enterChannel()
        }
    }

    /**
     * The SDK enters the entered channels again while it reconnects, but when that fails, it drops the
     * channel without an event and no longer delivers its messages. So the channel is entered again
     * here: a temporary error is retried, and other errors, such as a deleted channel or a ban, close
     * the screen. The messages sent while disconnected are not delivered as events, so they are loaded.
     * The list keeps the pages loaded before (see [catchUp]).
     */
    private fun reenterChannel(generation: Int = ++reenterGeneration, attempt: Int = 1) {
        val channel = channel ?: return
        channel.enter { e ->
            if (!viewModelScope.isActive || generation != reenterGeneration) return@enter
            when {
                e == null -> catchUp(channel)
                !ChatSession.isTemporary(e) -> close(e.message)
                // While disconnected, the next reconnection enters instead.
                SendbirdChat.connectionState == ConnectionState.OPEN -> viewModelScope.launch {
                    delay((RETRY_DELAY_MS * attempt).coerceAtMost(RETRY_MAX_DELAY_MS))
                    if (generation == reenterGeneration) reenterChannel(generation, attempt + 1)
                }
            }
        }
    }

    /**
     * Messages that arrive once the channel is entered again are newer than the missed ones, so the
     * catch-up starts from the newest message loaded before the connection dropped. A catch-up that
     * has not succeeded yet keeps its starting point across further disconnections.
     */
    private fun onConnectionLost() {
        if (channel == null || missedSince != null) return
        missedSince = sentMessages.maxOfOrNull { it.createdAt } ?: 0L
    }

    private fun onEntered(openChannel: OpenChannel) {
        channel = openChannel
        onChannelChanged(openChannel)
        loadLatestMessages()
        loadDarkMode()
        val actions = actionsWaitingForEnter.toList()
        actionsWaitingForEnter.clear()
        actions.forEach { it() }
    }

    private fun runWhenEntered(action: () -> Unit) {
        if (channel != null) action() else actionsWaitingForEnter += action
    }

    private fun onChannelChanged(openChannel: OpenChannel) {
        _state.update { it.copy(title = openChannel.name, channelName = openChannel.name) }
    }

    /**
     * Replaces the sent messages with the latest ones, and applies the changes made while they load.
     * A query that a later reload has replaced is out of date, so its result is dropped.
     *
     * @param onFailed Handles a failure instead of showing it.
     */
    private fun loadLatestMessages(
        scroll: Boolean = true,
        onLoaded: () -> Unit = {},
        onFailed: ((SendbirdException?) -> Unit)? = null,
    ) {
        val channel = channel ?: return
        val params = PreviousMessageListQueryParams().apply {
            limit = MESSAGE_LIST_LIMIT
            reverse = true
            // onMessageReceived() delivers thread replies too, but loading excludes them by default
            // (ReplyType.NONE), so a reply would vanish when the messages are loaded again.
            replyType = ReplyType.ALL
        }
        val newQuery = channel.createPreviousMessageListQuery(params)
        query = newQuery
        val changes = mutableListOf<() -> Unit>()
        changesDuringLoad = changes
        newQuery.load { list, e ->
            if (newQuery !== query) return@load
            changesDuringLoad = null
            if (e != null || list == null) {
                if (onFailed != null) onFailed(e) else _toasts.trySend("${e?.message}")
                return@load
            }
            sentMessages.clear()
            sentMessages += list
            changes.forEach { it() }
            publish()
            if (scroll) requestScroll()
            onLoaded()
        }
    }

    /**
     * Adds the messages sent while disconnected, then applies the edits and deletions made meanwhile,
     * so that the list keeps the pages the user scrolled to and its position. When too many messages
     * were missed, or none was loaded, it loads the latest messages instead.
     */
    private fun catchUp(channel: OpenChannel, generation: Int = ++catchUpGeneration, attempt: Int = 1) {
        val since = missedSince ?: sentMessages.maxOfOrNull { it.createdAt } ?: 0L
        missedSince = since
        if (since == 0L) {
            loadLatestInstead(channel, generation, attempt)
            return
        }
        val params = MessageListParams().apply {
            previousResultSize = 0
            nextResultSize = CATCH_UP_LIMIT
            // The same messages as the loaded ones.
            replyType = ReplyType.ALL
        }
        channel.getMessagesByTimestamp(since, params) { missed, e ->
            if (generation != catchUpGeneration) return@getMessagesByTimestamp
            if (e != null || missed == null) {
                onCatchUpFailed(channel, generation, attempt, e, isLoadingLatest = false)
                return@getMessagesByTimestamp
            }
            if (missed.size >= CATCH_UP_LIMIT) {
                loadLatestInstead(channel, generation, attempt)
                return@getMessagesByTimestamp
            }
            missed.forEach(::addLoaded)
            publish()
            applyChangeLogs(channel, generation, attempt, since, token = null)
        }
    }

    /** Applies the edits and deletions since [since], page by page. */
    private fun applyChangeLogs(channel: OpenChannel, generation: Int, attempt: Int, since: Long, token: String?) {
        val params = MessageChangeLogsParams(MessagePayloadFilter(), ReplyType.ALL)
        val handler = GetMessageChangeLogsHandler { updated, deletedIds, hasMore, nextToken, e ->
            if (generation != catchUpGeneration) return@GetMessageChangeLogsHandler
            if (e != null) {
                onCatchUpFailed(channel, generation, attempt, e, isLoadingLatest = false)
                return@GetMessageChangeLogsHandler
            }
            // Only the loaded messages are replaced: adding others would leave holes in the list.
            updated.orEmpty().forEach(::replaceSent)
            deletedIds.orEmpty().forEach(::removeSent)
            if (hasMore && !nextToken.isNullOrEmpty()) {
                applyChangeLogs(channel, generation, attempt, since, nextToken)
            } else {
                missedSince = null
            }
        }
        if (token == null) {
            channel.getMessageChangeLogsSinceTimestamp(since, params, handler)
        } else {
            channel.getMessageChangeLogsSinceToken(token, params, handler)
        }
    }

    /** Drops the pages loaded before, so that the list has no gap. */
    private fun loadLatestInstead(channel: OpenChannel, generation: Int, attempt: Int) {
        loadLatestMessages(
            scroll = false,
            onLoaded = { if (generation == catchUpGeneration) missedSince = null },
            onFailed = { e ->
                if (generation == catchUpGeneration) onCatchUpFailed(channel, generation, attempt, e, isLoadingLatest = true)
            },
        )
    }

    /**
     * Retries a temporary failure while connected; once disconnected, the next reconnection catches up
     * from the same point. After another failure to load the gap, it loads the latest messages instead.
     */
    private fun onCatchUpFailed(
        channel: OpenChannel,
        generation: Int,
        attempt: Int,
        e: SendbirdException?,
        isLoadingLatest: Boolean,
    ) {
        when {
            ChatSession.isTemporary(e) -> {
                if (SendbirdChat.connectionState != ConnectionState.OPEN) return
                viewModelScope.launch {
                    delay((RETRY_DELAY_MS * attempt).coerceAtMost(RETRY_MAX_DELAY_MS))
                    if (generation == catchUpGeneration) catchUp(channel, generation, attempt + 1)
                }
            }
            isLoadingLatest -> _toasts.trySend("${e?.message}")
            else -> loadLatestInstead(channel, generation, attempt)
        }
    }

    fun loadPreviousMessages() {
        val current = query ?: return
        // Also true while the first page of a reload loads.
        if (current.isLoading || !current.hasMore) return
        current.load { list, e ->
            if (current !== query) return@load
            if (e != null || list == null) {
                _toasts.trySend("${e?.message}")
                return@load
            }
            val loadedIds = sentMessages.mapTo(HashSet()) { it.messageId }
            sentMessages += list.filter { it.messageId !in loadedIds }
            publish()
        }
    }

    fun onScrollRequestHandled(request: Long) {
        _state.update { if (it.scrollRequest == request) it.copy(scrollRequest = null) else it }
    }

    private fun requestScroll() {
        _state.update { it.copy(scrollRequest = nextScrollRequestId++) }
    }

    /** @return False when the message cannot be sent yet, so the screen keeps the text. */
    fun sendUserMessage(text: String): Boolean {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return false
        }
        val channel = channel
        if (channel == null) {
            _toasts.trySend(getString(R.string.channel_entering_msg))
            return false
        }
        addUnsent(channel.sendUserMessage(UserMessageCreateParams(text.trim()), userMessageHandler))
        return true
    }

    fun sendFile(uri: Uri) = runWhenEntered {
        viewModelScope.launch {
            val picked = UploadCopies.create(getApplication(), uri)
            if (picked == null) {
                _toasts.trySend(getString(R.string.file_transfer_error))
                return@launch
            }
            val channel = channel ?: return@launch
            val params = FileMessageCreateParams(picked.file).apply {
                fileName = picked.name
                fileSize = picked.size
                mimeType = picked.mimeType
                thumbnailSizes = listOf(ThumbnailSize(100, 100), ThumbnailSize(200, 200))
            }
            val pendingMessage = channel.sendFileMessage(params, fileMessageHandler(picked.file))
            if (pendingMessage == null) {
                UploadCopies.delete(getApplication(), picked.file)
                _toasts.trySend(getString(R.string.file_transfer_error))
                return@launch
            }
            addUnsent(pendingMessage)
        }
    }

    /**
     * Resends the failed message itself instead of sending a new one. The SDK keeps its request ID
     * and file, so the row is replaced by the pending message and then by the result.
     */
    fun resendMessage(key: String) = runWhenEntered {
        val channel = channel ?: return@runWhenEntered
        val message = unsentMessages.firstOrNull { it.key == key }?.takeIf { it.isResendable } ?: return@runWhenEntered
        val pendingMessage = when (message) {
            is UserMessage -> channel.resendMessage(message, userMessageHandler)
            is FileMessage -> channel.resendMessage(message, fileMessageHandler(message.uploadFile))
            else -> null
        }
        pendingMessage?.let(::replaceUnsent)
    }

    fun removeFailedMessage(key: String) {
        val message = unsentMessages.firstOrNull { it.key == key } ?: return
        unsentMessages.remove(message)
        publish()
        if (message is FileMessage) UploadCopies.delete(getApplication(), message.uploadFile)
    }

    /** Removes the message once deleted, as the event of a deletion by this user may not come. */
    fun deleteMessage(key: String) = runWhenEntered {
        val channel = channel ?: return@runWhenEntered
        val message = sentMessages.firstOrNull { it.key == key } ?: return@runWhenEntered
        channel.deleteMessage(message) { e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@deleteMessage
            }
            removeSent(message.messageId)
        }
    }

    fun updateMessage(key: String, text: String) = runWhenEntered {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return@runWhenEntered
        }
        val channel = channel ?: return@runWhenEntered
        val message = sentMessages.firstOrNull { it.key == key } as? UserMessage ?: return@runWhenEntered
        channel.updateUserMessage(message.messageId, UserMessageUpdateParams(text.trim())) { updated, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@updateUserMessage
            }
            updated?.let(::replaceSent)
        }
    }

    /** The metadata changes made while disconnected are not delivered as events. */
    private fun loadDarkMode() {
        val channel = channel ?: return
        channel.getMetaData(listOf(KEY_DARK_MODE)) { metaData, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@getMetaData
            }
            onDarkModeChanged(metaData?.get(KEY_DARK_MODE))
        }
    }

    /**
     * Reads the current value first, as another participant may have changed it. updateMetaData()
     * also creates a missing key, because the SDK sends it with upsert.
     */
    fun toggleDarkMode() = runWhenEntered {
        val channel = channel ?: return@runWhenEntered
        if (isChangingDarkMode) return@runWhenEntered
        isChangingDarkMode = true
        channel.getMetaData(listOf(KEY_DARK_MODE)) { metaData, e ->
            if (e != null) {
                isChangingDarkMode = false
                _toasts.trySend("${e.message}")
                return@getMetaData
            }
            val isDarkMode = !(metaData?.get(KEY_DARK_MODE).toBoolean())
            channel.updateMetaData(mapOf(KEY_DARK_MODE to isDarkMode.toString())) { updated, updateError ->
                isChangingDarkMode = false
                if (updateError != null) {
                    _toasts.trySend("${updateError.message}")
                    return@updateMetaData
                }
                onDarkModeChanged(updated?.get(KEY_DARK_MODE))
            }
        }
    }

    private fun onDarkModeChanged(value: String?) {
        _state.update { it.copy(isDarkMode = value.toBoolean()) }
    }

    /**
     * Counts the files of each MIME type sent to the channel in a meta counter. The first file of a
     * type creates its counter, as increaseMetaCounters() does not create a missing one. When another
     * participant created it meanwhile, the creation fails and the counter is increased instead.
     */
    private fun countFile(channel: OpenChannel, mimeType: String) {
        channel.getMetaCounters(listOf(mimeType)) { counters, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@getMetaCounters
            }
            if (!counters.isNullOrEmpty()) {
                increaseFileCount(channel, mimeType)
                return@getMetaCounters
            }
            channel.createMetaCounters(mapOf(mimeType to 1)) { created, createError ->
                if (createError != null) increaseFileCount(channel, mimeType) else showFileCount(mimeType, created)
            }
        }
    }

    private fun increaseFileCount(channel: OpenChannel, mimeType: String) {
        channel.increaseMetaCounters(mapOf(mimeType to 1)) { counters, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@increaseMetaCounters
            }
            showFileCount(mimeType, counters)
        }
    }

    private fun showFileCount(mimeType: String, counters: Map<String, Int>?) {
        val count = counters?.get(mimeType) ?: return
        _toasts.trySend(getString(R.string.file_count_msg, count, mimeType))
    }

    fun updateChannelName(name: String) = runWhenEntered {
        val channel = channel ?: return@runWhenEntered
        if (name.isBlank()) {
            _toasts.trySend(getString(R.string.channel_name_enter_msg))
            return@runWhenEntered
        }
        if (name == channel.name) return@runWhenEntered
        channel.updateChannel(OpenChannelUpdateParams().apply { this.name = name }) { updated, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@updateChannel
            }
            updated?.let(::onChannelChanged)
        }
    }

    /** Closes the screen once deleted. Only operators can delete the channel. */
    fun deleteChannel() = runWhenEntered {
        val channel = channel ?: return@runWhenEntered
        if (_state.value.isBusy) return@runWhenEntered
        _state.update { it.copy(isBusy = true) }
        channel.delete { e ->
            _state.update { it.copy(isBusy = false) }
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@delete
            }
            close(null)
        }
    }

    /**
     * @param upload The copy being uploaded. It is deleted once the message is sent, also when this
     *               screen is gone by then. A failed message keeps it for a resend, unless this
     *               ViewModel is gone, because failed open channel messages live only here.
     */
    private fun fileMessageHandler(upload: File?): FileMessageHandler {
        val appContext = getApplication<Application>()
        return FileMessageHandler { message, e ->
            if (e == null || !viewModelScope.isActive) UploadCopies.delete(appContext, upload)
            onSendResult(message, e)
            val channel = channel
            if (e == null && message != null && channel != null) countFile(channel, message.type)
        }
    }

    private fun onSendResult(message: BaseMessage?, e: SendbirdException?) {
        if (e != null) _toasts.trySend("${e.message}")
        message ?: return
        if (message.sendingStatus == SendingStatus.SUCCEEDED) {
            unsentMessages.removeAll { it.requestId == message.requestId }
            replaceOrAddSent(message)
        } else {
            replaceUnsent(message)
        }
    }

    private fun addUnsent(message: BaseMessage) {
        unsentMessages.add(0, message)
        publish()
        requestScroll()
    }

    private fun replaceUnsent(message: BaseMessage) {
        val index = unsentMessages.indexOfFirst { it.requestId == message.requestId }
        if (index < 0) return
        unsentMessages[index] = message
        publish()
    }

    /** A send result or an event can bring a message that a reload after a reconnection has already loaded. */
    private fun replaceOrAddSent(message: BaseMessage) {
        changesDuringLoad?.add { replaceOrAddSent(message) }
        val index = sentMessages.indexOfFirst { it.messageId == message.messageId }
        if (index >= 0) sentMessages[index] = message else sentMessages.add(0, message)
        publish()
    }

    /** Adds a message in time order, unless an event or a send result has already added it. */
    private fun addLoaded(message: BaseMessage) {
        changesDuringLoad?.add { addLoaded(message) }
        if (sentMessages.any { it.messageId == message.messageId }) return
        val index = sentMessages.indexOfFirst { it.createdAt < message.createdAt }
        if (index >= 0) sentMessages.add(index, message) else sentMessages.add(message)
    }

    private fun replaceSent(message: BaseMessage) {
        changesDuringLoad?.add { replaceSent(message) }
        val index = sentMessages.indexOfFirst { it.messageId == message.messageId }
        if (index < 0) return
        sentMessages[index] = message
        publish()
    }

    private fun removeSent(messageId: Long) {
        changesDuringLoad?.add { removeSent(messageId) }
        if (sentMessages.removeAll { it.messageId == messageId }) publish()
    }

    private fun close(reason: String?) {
        if (isClosed) return
        isClosed = true
        _closed.trySend(OpenChatClose(reason))
    }

    private fun publish() {
        val currentUserId = SendbirdChat.currentUser?.userId
        val items = (unsentMessages + sentMessages).map { message ->
            message.toItem(isMine = currentUserId != null && message.sender?.userId == currentUserId)
        }
        _state.update { it.copy(items = items) }
    }

    private fun BaseMessage.toItem(isMine: Boolean): OpenChatItem {
        val file = this as? FileMessage
        val isSent = sendingStatus == SendingStatus.SUCCEEDED
        return OpenChatItem(
            key = key,
            type = when {
                file != null -> if (isMine) OpenChatItem.Type.SEND_IMAGE else OpenChatItem.Type.RECEIVE_IMAGE
                else -> if (isMine) OpenChatItem.Type.SEND else OpenChatItem.Type.RECEIVE
            },
            text = message,
            isEdited = updatedAt > 0,
            createdAt = createdAt,
            senderName = sender?.nickname?.ifBlank { null } ?: sender?.userId.orEmpty(),
            status = when (sendingStatus) {
                SendingStatus.SUCCEEDED -> OpenChatItem.Status.SENT
                SendingStatus.PENDING -> OpenChatItem.Status.PENDING
                else -> OpenChatItem.Status.FAILED
            },
            isResendable = isResendable,
            imageUrl = file?.url.orEmpty(),
            imageCacheKey = file?.plainUrl.orEmpty(),
            uploadFile = if (isSent) null else file?.uploadFile,
        )
    }

    override fun onCleared() {
        if (channelUrl.isBlank()) return
        SendbirdChat.removeChannelHandler(handlerId)
        SendbirdChat.removeConnectionHandler(handlerId)
        // Failed open channel messages live only in this ViewModel, so nothing can resend them now.
        unsentMessages.filterIsInstance<FileMessage>()
            .filter { it.sendingStatus != SendingStatus.PENDING }
            .forEach { UploadCopies.delete(getApplication(), it.uploadFile) }
        if (releaseChannel(channelUrl) && !isBanned) channel?.exit(null)
    }

    private inner class ChannelHandler : OpenChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl) replaceOrAddSent(message)
        }

        override fun onMessageUpdated(channel: BaseChannel, message: BaseMessage) {
            if (channel.url == channelUrl) replaceSent(message)
        }

        override fun onMessageDeleted(channel: BaseChannel, msgId: Long) {
            if (channel.url == channelUrl) removeSent(msgId)
        }

        // The SDK sends these events of every channel, group channels included, to every channel handler.
        override fun onChannelDeleted(channelUrl: String, channelType: ChannelType) {
            if (channelUrl == this@OpenChatViewModel.channelUrl) close(getString(R.string.channel_deleted_event_msg))
        }

        override fun onChannelChanged(channel: BaseChannel) {
            if (channel.url == channelUrl && channel is OpenChannel) onChannelChanged(channel)
        }

        /** Also for the current user, who then no longer receives the messages of the channel. */
        override fun onUserBanned(channel: BaseChannel, restrictedUser: RestrictedUser) {
            if (channel.url != channelUrl || restrictedUser.userId != SendbirdChat.currentUser?.userId) return
            isBanned = true
            close(getString(CommonR.string.banned_from_channel_msg))
        }

        override fun onMetaDataCreated(channel: BaseChannel, metaDataMap: Map<String, String>) {
            if (channel.url == channelUrl && KEY_DARK_MODE in metaDataMap) onDarkModeChanged(metaDataMap[KEY_DARK_MODE])
        }

        override fun onMetaDataUpdated(channel: BaseChannel, metaDataMap: Map<String, String>) {
            if (channel.url == channelUrl && KEY_DARK_MODE in metaDataMap) onDarkModeChanged(metaDataMap[KEY_DARK_MODE])
        }

        override fun onMetaDataDeleted(channel: BaseChannel, keys: List<String>) {
            if (channel.url == channelUrl && KEY_DARK_MODE in keys) onDarkModeChanged(null)
        }
    }

    private inner class ConnectionLossHandler : ConnectionHandler {
        override fun onConnected(userId: String) = Unit
        override fun onDisconnected(userId: String) = onConnectionLost()

        // The SDK reports the start of every reconnection, also when the app returns from the
        // background, before it reports that the reconnection succeeded.
        override fun onReconnectStarted() = onConnectionLost()
        override fun onReconnectFailed() = Unit
        override fun onReconnectSucceeded() = Unit
    }

    private companion object {
        const val MESSAGE_LIST_LIMIT = 20
        const val CATCH_UP_LIMIT = 100
        const val RETRY_DELAY_MS = 3_000L
        const val RETRY_MAX_DELAY_MS = 30_000L
        const val KEY_DARK_MODE = "dark_mode"

        /**
         * How many chat screens of this app use each open channel. The SDK keeps one entered state
         * per channel URL without counting enter() calls, and exit() leaves the channel for all of
         * them. A screen closed after the same channel was opened again must not exit it.
         */
        val channelHolds = mutableMapOf<String, Int>()

        fun holdChannel(url: String) {
            channelHolds[url] = (channelHolds[url] ?: 0) + 1
        }

        /** Returns whether no screen holds the channel any more, so it can be exited. */
        fun releaseChannel(url: String): Boolean {
            val holds = (channelHolds[url] ?: 1) - 1
            if (holds > 0) channelHolds[url] = holds else channelHolds.remove(url)
            return holds <= 0
        }

        fun isChannelHeld(url: String): Boolean = url in channelHolds

        /**
         * The request ID for the current user's messages, which stays the same while a message is
         * pending, failed or sent. Other messages have their message ID.
         */
        val BaseMessage.key: String
            get() = if (requestId.isNotEmpty() && sender?.userId == SendbirdChat.currentUser?.userId) "req-$requestId" else "id-$messageId"

        val FileMessage.uploadFile: File?
            get() = messageCreateParams?.file
    }
}
