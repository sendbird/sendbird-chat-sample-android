package com.sendbird.chat.sample.groupchannel.scheduled.message.ui.groupchannel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.collection.BaseCollectionLifecycle
import com.sendbird.android.collection.GroupChannelContext
import com.sendbird.android.collection.MessageCollection
import com.sendbird.android.collection.MessageCollectionInitPolicy
import com.sendbird.android.collection.MessageContext
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.FileMessageHandler
import com.sendbird.android.handler.MessageCollectionHandler
import com.sendbird.android.handler.MessageCollectionInitHandler
import com.sendbird.android.message.AdminMessage
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.SendingStatus
import com.sendbird.android.message.ThumbnailSize
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.FileMessageCreateParams
import com.sendbird.android.params.GroupChannelUpdateParams
import com.sendbird.android.params.MessageCollectionCreateParams
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.ScheduledFileMessageCreateParams
import com.sendbird.android.params.ScheduledUserMessageCreateParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.PickedFile
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.TextUtils
import com.sendbird.chat.module.utils.UploadCopies
import com.sendbird.chat.module.utils.equalDate
import com.sendbird.chat.module.utils.equalTime
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.module.utils.toDate
import com.sendbird.chat.module.utils.toTime
import com.sendbird.chat.sample.groupchannel.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** A snapshot of one message row. The SDK changes messages in place, so rows are rebuilt on every change. */
data class GroupChatItem(
    val key: String,
    val type: Type,
    val text: String,
    val isEdited: Boolean,
    val createdAt: Long,
    val senderName: String,
    /** Shown above the first message of a sender. */
    val showName: Boolean,
    /** Shown above the first message of a day. */
    val showDate: Boolean,
    /** Shown next to the last message of a sender in a minute. */
    val showTime: Boolean,
    val status: Status,
    /** Only failures such as network errors can be resent. The SDK refuses the others. */
    val isResendable: Boolean,
    val imageUrl: String,
    /** The image URL without the auth token, which stays the same while the URL changes. */
    val imageCacheKey: String,
    /** The copy of the picked file, shown until the message is sent. */
    val uploadFile: File?,
) {
    enum class Type { SEND, RECEIVE, SEND_IMAGE, RECEIVE_IMAGE, ADMIN }
    enum class Status { SENT, PENDING, FAILED }
}

/**
 * Where the list scrolls once the items it was requested with are shown: to the row with [key] in
 * the middle of the screen, or to the newest message when [key] is null or not in the list.
 */
data class ScrollRequest(val key: String?, val id: Long)

data class GroupChatUiState(
    /** Null until the channel is loaded. */
    val title: String? = null,
    val channelName: String = "",
    val memberIds: List<String> = emptyList(),
    /** Newest first, which matches the reversed list. */
    val items: List<GroupChatItem> = emptyList(),
    /** Deleting or leaving the channel. */
    val isBusy: Boolean = false,
    /** Kept until the screen reports with onScrollRequestHandled() that it has scrolled. */
    val scrollRequest: ScrollRequest? = null,
    /** The time the next message is scheduled for, or null to send it right away. */
    val scheduledAt: Long? = null,
    /** Scheduled messages are being created. */
    val isScheduling: Boolean = false,
)

/** @property reason Shown when the screen closes, if any. */
data class GroupChatClose(val reason: String?)

/**
 * Shows the messages of a group channel with a MessageCollection.
 *
 * The collection shows the messages from the local cache first, then replaces them with the
 * messages from the server. Afterwards it reports every change, including the messages this user
 * sends, the pending and failed ones, edits, deletions, and the messages missed while
 * disconnected. So this screen sends and edits messages through the channel but changes the list
 * only from collection events.
 */
class GroupChatViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _state = MutableStateFlow(
        GroupChatUiState(
            title = placeholderTitle(savedStateHandle[Constants.INTENT_KEY_CHANNEL_TITLE]),
            scheduledAt = savedStateHandle[KEY_SCHEDULED_AT],
        )
    )
    val state: StateFlow<GroupChatUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits once a scheduled text message has been created, so that the screen clears the input. */
    private val _inputCleared = Channel<Unit>(Channel.CONFLATED)
    val inputCleared: Flow<Unit> = _inputCleared.receiveAsFlow()

    /** Emits once the screen must close. */
    private val _closed = Channel<GroupChatClose>(Channel.CONFLATED)
    val closed: Flow<GroupChatClose> = _closed.receiveAsFlow()
    private var isClosed = false

    // The state below is touched only on the main thread, where the SDK calls handlers, callbacks
    // and collection handlers by default.

    private var channel: GroupChannel? = null
    private var collection: MessageCollection? = null

    private val messageListParams = MessageListParams().apply {
        reverse = true
        previousResultSize = MESSAGE_LIST_LIMIT
        nextResultSize = MESSAGE_LIST_LIMIT
    }
    private var isLoadingPrevious = false
    private var isLoadingNext = false

    /**
     * Messages that have not been sent yet (pending, failed or canceled) are listed below the sent
     * ones. A sent message is found by its message ID, and an unsent one by its request ID, because
     * unsent messages have no message ID yet.
     */
    private val unsentMessages = mutableListOf<BaseMessage>()
    private val sentMessages = mutableListOf<BaseMessage>()

    /**
     * The user's actions that came before the messages were loaded, such as the result of a picker
     * or a dialog that arrives right after the screen was restored after process death. They run
     * once the cached messages are shown, so that the messages they refer to are found.
     */
    private val actionsWaitingForLoad = mutableListOf<() -> Unit>()
    private var isLoaded = false

    private var isResumed = false

    private var schedulingCount = 0
    private var isSchedulingText = false

    /** As reported by the screen. 0 or less means that the newest message is visible. */
    private var firstVisiblePosition = -1
    private var isLastItemVisible = false
    private var nextScrollRequestId = 0L

    init {
        if (channelUrl.isBlank()) {
            close(getString(R.string.channel_url_error))
        } else {
            ChatSession.runWhenLoggedIn { loggedIn ->
                if (!viewModelScope.isActive) return@runWhenLoggedIn
                if (loggedIn) loadChannel() else close(getString(CommonR.string.user_id_info_error))
            }
            viewModelScope.launch {
                // The SDK replaces eKey at every connection, and it is empty after a login with the
                // cached user while offline. FileMessage.url reads the current one, so rebuilding
                // the rows gives the images a URL that the server accepts.
                ChatSession.connections().filter { reconnected -> reconnected }.collect { publish() }
            }
        }
    }

    /**
     * Gets the channel, from the local cache when offline, and opens the collection where the user
     * left it.
     */
    private fun loadChannel() {
        GroupChannel.getChannel(channelUrl) { groupChannel, e ->
            if (!viewModelScope.isActive) return@getChannel
            if (e != null || groupChannel == null) {
                close("${e?.message}")
                return@getChannel
            }
            onChannelChanged(groupChannel)
            createMessageCollection(SharedPreferenceUtils.channelTSMap[channelUrl] ?: Long.MAX_VALUE)
        }
    }

    /**
     * Creates a collection around the given time, replacing the current one.
     *
     * @param startingPoint Long.MAX_VALUE for the latest messages. Otherwise the collection has
     *                      newer messages to load with loadNext() (hasNext).
     */
    private fun createMessageCollection(startingPoint: Long) {
        val channel = channel ?: return
        collection?.dispose()

        val newCollection = SendbirdChat.createMessageCollection(
            MessageCollectionCreateParams(channel, messageListParams).apply { this.startingPoint = startingPoint }
        )
        newCollection.messageCollectionHandler = CollectionHandler(newCollection)
        collection = newCollection
        isLoadingPrevious = false
        isLoadingNext = false

        newCollection.initialize(MessageCollectionInitPolicy.CACHE_AND_REPLACE_BY_API, object : MessageCollectionInitHandler {
            override fun onCacheResult(cachedList: List<BaseMessage>?, e: SendbirdException?) {
                if (newCollection !== collection) return
                if (e != null) Log.w(TAG, "Loading cached messages failed.", e)
                showInitialMessages(newCollection, cachedList.orEmpty())
                onLoaded()
            }

            override fun onApiResult(apiResultList: List<BaseMessage>?, e: SendbirdException?) {
                if (newCollection !== collection) return
                if (e != null || apiResultList == null) {
                    // For example while offline. The cached messages stay on the screen, and the
                    // collection adds the missing ones once connected.
                    Log.w(TAG, "Loading messages from the server failed.", e)
                } else {
                    // With CACHE_AND_REPLACE_BY_API, the server's result replaces the cached one.
                    showInitialMessages(newCollection, apiResultList)
                    if (isResumed) newCollection.channel.markAsRead(null)
                }
                onLoaded()
                loadMoreIfNeeded()
            }
        })
    }

    /**
     * The initial results hold sent messages only. Pending and failed messages come separately
     * from the collection. Messages still pending when the app was stopped come back as failed.
     */
    private fun showInitialMessages(collection: MessageCollection, messages: List<BaseMessage>) {
        sentMessages.clear()
        sentMessages += messages.sortedWith(NEWEST_FIRST)
        unsentMessages.clear()
        unsentMessages += (collection.pendingMessages + collection.failedMessages).sortedWith(NEWEST_FIRST)
        publish()

        // The oldest sent message at or after the starting point.
        val startingPoint = collection.startingPoint
        val target = if (startingPoint == Long.MAX_VALUE) null else sentMessages.lastOrNull { it.createdAt >= startingPoint }
        requestScroll(target?.key)
    }

    private fun onLoaded() {
        if (isLoaded) return
        isLoaded = true
        val actions = actionsWaitingForLoad.toList()
        actionsWaitingForLoad.clear()
        actions.forEach { it() }
    }

    private fun runWhenLoaded(action: () -> Unit) {
        if (isLoaded) action() else actionsWaitingForLoad += action
    }

    /** Messages are added from collection events, so each handler ignores the events of a collection that has been replaced. */
    private inner class CollectionHandler(private val handlerCollection: MessageCollection) : MessageCollectionHandler {

        private val isStale: Boolean get() = handlerCollection !== collection

        override fun onMessagesAdded(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return

            val isAtBottom = firstVisiblePosition <= 0
            upsertMessages(messages)

            // The current user's own new message, or new messages while the latest are visible.
            if (context.messagesSendingStatus == SendingStatus.PENDING || isAtBottom) requestScroll(null)

            // Received in real time, or filled in after a reconnection. The collection keeps
            // adding messages while another screen covers this one, so only a visible chat marks
            // them as read, and onScreenResumed() marks the rest.
            if (context.messagesSendingStatus == SendingStatus.SUCCEEDED && isResumed) channel.markAsRead(null)
        }

        override fun onMessagesUpdated(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return

            // Sent messages replace their pending versions here, also after an automatic resend,
            // which the handler of the first send does not hear about.
            upsertMessages(messages)
                .filterIsInstance<FileMessage>()
                .forEach { UploadCopies.delete(getApplication(), it.uploadFile) }
        }

        override fun onMessagesDeleted(context: MessageContext, channel: GroupChannel, messages: List<BaseMessage>) {
            if (isStale) return

            // Also called with a pending message that was sent while newer messages are not
            // loaded (hasNext). The sent message is then not added.
            removeMessages(messages)
        }

        override fun onChannelUpdated(context: GroupChannelContext, channel: GroupChannel) {
            if (isStale) return
            onChannelChanged(channel)
        }

        /** Also called when the current user left the channel or was banned from it. */
        override fun onChannelDeleted(context: GroupChannelContext, channelUrl: String) {
            if (isStale) return
            close(getString(R.string.channel_deleted_event_msg))
        }

        /**
         * Too many messages were missed to fill in, for example after a long time offline. A new
         * collection starts from the newest message on the screen.
         */
        override fun onHugeGapDetected() {
            if (isStale) return

            val newestVisible = _state.value.items.getOrNull(firstVisiblePosition)?.takeIf { it.status == GroupChatItem.Status.SENT }
            createMessageCollection(newestVisible?.createdAt ?: handlerCollection.startingPoint)
        }
    }

    private fun onChannelChanged(channel: GroupChannel) {
        this.channel = channel
        _state.update {
            it.copy(title = channel.displayTitle(), channelName = channel.name, memberIds = channel.members.map { member -> member.userId })
        }
    }

    fun onScreenResumed() {
        isResumed = true
        val channel = channel ?: return
        if (channel.unreadMessageCount > 0) channel.markAsRead(null)
    }

    /** Remembers where the user left the chat, or forgets it when the latest messages are visible. */
    fun onScreenPaused() {
        isResumed = false
        val collection = collection ?: return
        if (collection.collectionLifecycle != BaseCollectionLifecycle.INITIALIZED) return
        val newestVisible = _state.value.items.drop(maxOf(firstVisiblePosition, 0)).firstOrNull { it.status == GroupChatItem.Status.SENT }
        val positions = SharedPreferenceUtils.channelTSMap
        if ((firstVisiblePosition <= 0 && !collection.hasNext) || newestVisible == null) {
            if (positions.remove(channelUrl) == null) return
        } else {
            positions[channelUrl] = newestVisible.createdAt
        }
        SharedPreferenceUtils.channelTSMap = positions
    }

    /** Reported by the screen after every scroll, and after a layout that changes the visible rows. */
    fun onListScrolled(firstVisiblePosition: Int, isLastItemVisible: Boolean) {
        this.firstVisiblePosition = firstVisiblePosition
        this.isLastItemVisible = isLastItemVisible
        loadMoreIfNeeded()
    }

    /**
     * Loads more messages while the screen shows the end of the loaded ones. The collection loads
     * more only once it is initialized, when its server result or error comes, so this also runs
     * then, as the list may not scroll by itself.
     */
    private fun loadMoreIfNeeded() {
        if (isLastItemVisible) loadPreviousMessages()
        if (firstVisiblePosition <= 0) loadNextMessages()
    }

    fun onScrollRequestHandled(request: ScrollRequest) {
        _state.update { if (it.scrollRequest == request) it.copy(scrollRequest = null) else it }
    }

    private fun requestScroll(key: String?) {
        val request = ScrollRequest(key, nextScrollRequestId++)
        _state.update { it.copy(scrollRequest = request) }
    }

    /** The collection runs one load at a time, so a load that is running makes this a no-op. */
    private fun loadPreviousMessages() {
        val collection = collection ?: return
        if (isLoadingPrevious || collection.collectionLifecycle != BaseCollectionLifecycle.INITIALIZED || !collection.hasPrevious) return

        isLoadingPrevious = true
        collection.loadPrevious { messages, e ->
            if (collection !== this.collection) return@loadPrevious
            isLoadingPrevious = false
            if (e != null || messages == null) {
                _toasts.trySend("${e?.message}")
                return@loadPrevious
            }
            upsertMessages(messages)
        }
    }

    private fun loadNextMessages() {
        val collection = collection ?: return
        if (isLoadingNext || collection.collectionLifecycle != BaseCollectionLifecycle.INITIALIZED || !collection.hasNext) return

        isLoadingNext = true
        collection.loadNext { messages, e ->
            if (collection !== this.collection) return@loadNext
            isLoadingNext = false
            if (e != null || messages == null) {
                _toasts.trySend("${e?.message}")
                return@loadNext
            }
            upsertMessages(messages)
            if (isResumed) collection.channel.markAsRead(null)
        }
    }

    /**
     * Shows the latest messages, creating a new collection when they are not loaded. While newer
     * messages are not loaded, the collection removes a sent message instead of adding it, so this
     * is called before sending. hasNext reads false until the collection has loaded its cached
     * messages, so a collection that does not start at the latest message is replaced also while it
     * is initializing.
     */
    private fun jumpToLatestMessages() {
        val collection = collection
        val isMissingLatest = collection != null &&
            collection.startingPoint != Long.MAX_VALUE &&
            (collection.collectionLifecycle != BaseCollectionLifecycle.INITIALIZED || collection.hasNext)
        if (isMissingLatest) createMessageCollection(Long.MAX_VALUE) else requestScroll(null)
    }

    /**
     * The collection shows the message as pending, then as sent or failed. While offline, the
     * message stays pending and the SDK sends it once connected. If the app is restarted first, the
     * message becomes failed.
     *
     * @return False when the message cannot be sent yet, so the screen keeps the text.
     */
    fun sendUserMessage(text: String): Boolean {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return false
        }
        val channel = channel
        if (channel == null) {
            _toasts.trySend(getString(R.string.message_collection_init_msg))
            return false
        }
        val scheduledAt = _state.value.scheduledAt
        if (scheduledAt != null) {
            scheduleUserMessage(channel, text.trim(), scheduledAt)
            return false
        }
        jumpToLatestMessages()
        channel.sendUserMessage(UserMessageCreateParams(text.trim()), null)
        return true
    }

    /**
     * The server keeps scheduled messages apart from the chat until their time, and the SDK does not
     * resend them, so the text stays in the input until the server has accepted the message.
     */
    private fun scheduleUserMessage(channel: GroupChannel, text: String, scheduledAt: Long) {
        if (isSchedulingText) return
        isSchedulingText = true
        onSchedulingChanged(+1)
        val params = ScheduledUserMessageCreateParams(scheduledAt).apply { message = text }
        channel.createScheduledUserMessage(params) { _, e ->
            isSchedulingText = false
            onSchedulingChanged(-1)
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@createScheduledUserMessage
            }
            _inputCleared.trySend(Unit)
            onScheduled(scheduledAt)
        }
    }

    private fun onSchedulingChanged(delta: Int) {
        schedulingCount += delta
        _state.update { it.copy(isScheduling = schedulingCount > 0) }
    }

    private fun onScheduled(scheduledAt: Long) {
        setScheduledAt(null)
        _toasts.trySend(getString(R.string.message_scheduled_msg, "${scheduledAt.toDate()} ${scheduledAt.toTime()}"))
    }

    fun scheduleTomorrow() {
        setScheduledAt(LocalDate.now().plusDays(1).atScheduledHourMillis())
    }

    fun scheduleNextMonday() {
        setScheduledAt(LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY)).atScheduledHourMillis())
    }

    /**
     * Kept across process death until a message is scheduled. The server takes times from 5 minutes
     * to 30 days ahead and refuses the others when the message is created.
     */
    fun setScheduledAt(scheduledAt: Long?) {
        if (scheduledAt != null && scheduledAt < System.currentTimeMillis() + MIN_SCHEDULE_DELAY_MILLIS) {
            _toasts.trySend(getString(R.string.schedule_too_soon_msg))
            return
        }
        savedStateHandle[KEY_SCHEDULED_AT] = scheduledAt
        _state.update { it.copy(scheduledAt = scheduledAt) }
    }

    fun sendFile(uri: Uri) = runWhenLoaded {
        val channel = channel ?: return@runWhenLoaded
        viewModelScope.launch {
            val picked = UploadCopies.create(getApplication(), uri)
            if (picked == null) {
                _toasts.trySend(getString(R.string.file_transfer_error))
                return@launch
            }

            val scheduledAt = _state.value.scheduledAt
            if (scheduledAt != null) {
                scheduleFileMessage(channel, picked, scheduledAt)
                return@launch
            }
            val params = FileMessageCreateParams(picked.file).apply {
                fileName = picked.name
                fileSize = picked.size
                mimeType = picked.mimeType
                thumbnailSizes = THUMBNAIL_SIZES
            }
            jumpToLatestMessages()
            if (channel.sendFileMessage(params, fileMessageHandler(picked.file)) == null) {
                UploadCopies.delete(getApplication(), picked.file)
                _toasts.trySend(getString(R.string.file_transfer_error))
            }
        }
    }

    /** The SDK does not resend a scheduled message, so the copy of the file is deleted whatever the result. */
    private fun scheduleFileMessage(channel: GroupChannel, picked: PickedFile, scheduledAt: Long) {
        val appContext = getApplication<Application>()
        val params = ScheduledFileMessageCreateParams(scheduledAt).apply {
            file = picked.file
            fileName = picked.name
            fileSize = picked.size
            mimeType = picked.mimeType
            thumbnailSizes = THUMBNAIL_SIZES
        }
        onSchedulingChanged(+1)
        channel.createScheduledFileMessage(params) { _, e ->
            UploadCopies.delete(appContext, picked.file)
            onSchedulingChanged(-1)
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@createScheduledFileMessage
            }
            onScheduled(scheduledAt)
        }
    }

    /**
     * Resends the failed message itself instead of sending a new one. The SDK keeps the request ID
     * and the picked file, and the collection moves the message back to pending.
     */
    fun resendMessage(key: String) = runWhenLoaded {
        val channel = channel ?: return@runWhenLoaded
        val message = find(key)?.takeIf { it.isResendable } ?: return@runWhenLoaded
        jumpToLatestMessages()
        when (message) {
            is UserMessage -> channel.resendMessage(message, null)
            is FileMessage -> channel.resendMessage(message, fileMessageHandler(message.uploadFile))
        }
    }

    /**
     * Failed messages stay in the local cache until they are resent or removed. Removing them does
     * not raise a collection event, so the row is removed here.
     */
    fun removeFailedMessage(key: String) = runWhenLoaded {
        val collection = collection ?: return@runWhenLoaded
        val message = find(key) ?: return@runWhenLoaded
        collection.removeFailedMessages(listOf(message)) { _, e ->
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@removeFailedMessages
            }
            if (message is FileMessage) UploadCopies.delete(getApplication(), message.uploadFile)
            if (collection === this.collection) removeMessages(listOf(message))
        }
    }

    /** The collection shows the edited message (onMessagesUpdated). */
    fun updateMessage(key: String, text: String) = runWhenLoaded {
        if (text.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return@runWhenLoaded
        }
        val channel = channel ?: return@runWhenLoaded
        val message = find(key) as? UserMessage ?: return@runWhenLoaded
        channel.updateUserMessage(message.messageId, UserMessageUpdateParams(text.trim())) { _, e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    /** The collection removes the deleted message (onMessagesDeleted). */
    fun deleteMessage(key: String) = runWhenLoaded {
        val channel = channel ?: return@runWhenLoaded
        val message = find(key) ?: return@runWhenLoaded
        channel.deleteMessage(message) { e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    /** The collection shows the new name (onChannelUpdated). */
    fun updateChannelName(name: String) = runWhenLoaded {
        val channel = channel ?: return@runWhenLoaded
        if (name.isBlank()) {
            _toasts.trySend(getString(R.string.enter_message_msg))
            return@runWhenLoaded
        }
        if (name == channel.name) return@runWhenLoaded
        channel.updateChannel(GroupChannelUpdateParams().apply { this.name = name }) { _, e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    /** The collection shows the new members (onChannelUpdated). */
    fun invite(userIds: List<String>) = runWhenLoaded {
        val channel = channel ?: return@runWhenLoaded
        if (userIds.isEmpty()) return@runWhenLoaded
        channel.invite(userIds) { e ->
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    fun deleteChannel() = runWhenLoaded {
        runChannelAction { channel, onResult -> channel.delete { onResult(it) } }
    }

    /** A user who leaves needs an invitation to join again. */
    fun leaveChannel() = runWhenLoaded {
        runChannelAction { channel, onResult -> channel.leave { onResult(it) } }
    }

    /** Closes the screen once [action] succeeds. The screen stays open when it fails. */
    private fun runChannelAction(action: (GroupChannel, (SendbirdException?) -> Unit) -> Unit) {
        val channel = channel ?: return
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true) }
        action(channel) { e ->
            _state.update { it.copy(isBusy = false) }
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@action
            }
            close(null)
        }
    }

    /**
     * @param upload The copy being uploaded. It is deleted once the message is sent, also when this
     *               screen is gone by then. A failed or pending message keeps it for a resend.
     */
    private fun fileMessageHandler(upload: File?): FileMessageHandler {
        val appContext = getApplication<Application>()
        return FileMessageHandler { _, e ->
            if (e == null) UploadCopies.delete(appContext, upload)
        }
    }

    private fun close(reason: String?) {
        if (isClosed) return
        isClosed = true
        _closed.trySend(GroupChatClose(reason))
    }

    private fun find(key: String): BaseMessage? =
        unsentMessages.firstOrNull { it.key == key } ?: sentMessages.firstOrNull { it.key == key }

    /**
     * Adds the messages, or replaces the ones already shown.
     *
     * @return The unsent messages that the given sent messages replace.
     */
    private fun upsertMessages(messages: List<BaseMessage>): List<BaseMessage> {
        val replacedUnsentMessages = mutableListOf<BaseMessage>()
        for (message in messages) {
            if (message.sendingStatus == SendingStatus.SUCCEEDED) {
                removeUnsent(message.requestId)?.let(replacedUnsentMessages::add)
                val index = sentMessages.indexOfFirst { it.messageId == message.messageId }
                if (index >= 0) sentMessages[index] = message else sentMessages.insertSorted(message)
            } else {
                removeUnsent(message.requestId)
                unsentMessages.insertSorted(message)
            }
        }
        publish()
        return replacedUnsentMessages
    }

    private fun removeMessages(messages: List<BaseMessage>) {
        for (message in messages) {
            if (message.sendingStatus == SendingStatus.SUCCEEDED) {
                sentMessages.removeAll { it.messageId == message.messageId }
            } else {
                removeUnsent(message.requestId)
            }
        }
        publish()
    }

    private fun removeUnsent(requestId: String): BaseMessage? {
        if (requestId.isEmpty()) return null
        val index = unsentMessages.indexOfFirst { it.requestId == requestId }
        return if (index >= 0) unsentMessages.removeAt(index) else null
    }

    private fun publish() {
        val currentUserId = SendbirdChat.currentUser?.userId
        val messages = unsentMessages + sentMessages
        val items = messages.mapIndexed { index, message ->
            message.toItem(
                isMine = currentUserId != null && message.sender?.userId == currentUserId,
                newer = messages.getOrNull(index - 1),
                older = messages.getOrNull(index + 1),
            )
        }
        _state.update { it.copy(items = items) }
    }

    private fun BaseMessage.toItem(isMine: Boolean, newer: BaseMessage?, older: BaseMessage?): GroupChatItem {
        val file = this as? FileMessage
        val isSent = sendingStatus == SendingStatus.SUCCEEDED
        val senderId = sender?.userId
        return GroupChatItem(
            key = key,
            type = when {
                this is AdminMessage -> GroupChatItem.Type.ADMIN
                file != null -> if (isMine) GroupChatItem.Type.SEND_IMAGE else GroupChatItem.Type.RECEIVE_IMAGE
                else -> if (isMine) GroupChatItem.Type.SEND else GroupChatItem.Type.RECEIVE
            },
            text = message,
            isEdited = updatedAt > 0,
            createdAt = createdAt,
            senderName = sender?.nickname?.ifBlank { null } ?: senderId.orEmpty(),
            showName = isSent && (senderId == null || older?.sender?.userId != senderId),
            showDate = isSent && (older == null || !createdAt.equalDate(older.createdAt)),
            showTime = isSent && (newer == null || !createdAt.equalTime(newer.createdAt) || newer.sender?.userId != senderId),
            status = when (sendingStatus) {
                SendingStatus.SUCCEEDED -> GroupChatItem.Status.SENT
                SendingStatus.PENDING -> GroupChatItem.Status.PENDING
                else -> GroupChatItem.Status.FAILED
            },
            isResendable = isResendable,
            imageUrl = file?.url.orEmpty(),
            imageCacheKey = file?.plainUrl.orEmpty(),
            uploadFile = if (isSent) null else file?.uploadFile,
        )
    }

    override fun onCleared() {
        collection?.dispose()
        collection = null
        actionsWaitingForLoad.clear()
    }

    private companion object {
        const val TAG = "GroupChatViewModel"
        const val MESSAGE_LIST_LIMIT = 20
        const val KEY_SCHEDULED_AT = "scheduled_at"
        const val SCHEDULED_HOUR = 9
        const val MIN_SCHEDULE_DELAY_MILLIS = 5 * 60 * 1000L

        val THUMBNAIL_SIZES = listOf(ThumbnailSize(100, 100), ThumbnailSize(200, 200))

        fun LocalDate.atScheduledHourMillis(): Long =
            atTime(LocalTime.of(SCHEDULED_HOUR, 0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val NEWEST_FIRST: Comparator<BaseMessage> =
            compareByDescending<BaseMessage> { it.createdAt }.thenByDescending { it.messageId }

        fun MutableList<BaseMessage>.insertSorted(message: BaseMessage) {
            val index = indexOfFirst { NEWEST_FIRST.compare(it, message) >= 0 }
            add(if (index >= 0) index else size, message)
        }

        /** The given title, unless it is the default one, which the members replace. */
        fun placeholderTitle(title: String?): String? =
            title?.takeUnless { it.isBlank() || it == TextUtils.CHANNEL_DEFAULT_NAME }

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
