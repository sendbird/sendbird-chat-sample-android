package com.sendbird.chat.sample.groupchannel.hide_archive.ui.groupchannel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.HiddenState
import com.sendbird.android.channel.query.GroupChannelListQueryOrder
import com.sendbird.android.channel.query.HiddenChannelFilter
import com.sendbird.android.channel.query.MyMemberStateFilter
import com.sendbird.android.collection.GroupChannelCollection
import com.sendbird.android.collection.GroupChannelContext
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.CompletionHandler
import com.sendbird.android.handler.GroupChannelCollectionHandler
import com.sendbird.android.params.GroupChannelCollectionCreateParams
import com.sendbird.android.params.GroupChannelListQueryParams
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.TextUtils
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive

/** A snapshot of one row. The SDK updates a [GroupChannel] in place, so rows are rebuilt on every change. */
data class GroupChannelItem(
    val url: String,
    /** The name given to the channel, which the chat screen shows until it has loaded the channel. */
    val name: String,
    val title: String,
    val lastMessageText: String,
    /** The time of the last message, or of the creation for a channel without messages. */
    val time: Long,
    val isArchived: Boolean,
)

/**
 * Shows the group channels of the current user with a GroupChannelCollection, either the channels
 * that are not hidden or the archived ones, and hides, archives and unarchives channels.
 *
 * The collection loads the channels from the local cache first, keeps them up to date with
 * real-time events, and catches up with the changes missed while disconnected by itself. So this
 * screen needs neither a channel handler nor a reload after a reconnection.
 *
 * A hidden channel comes back to the list with the next message, while an archived one stays out
 * of it until it is unarchived. The SDK applies the hidden filter of the query to the hidden and
 * unhidden events, so the collection moves a channel between the two lists by itself.
 */
class GroupChannelListViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _showsArchived = MutableStateFlow(savedStateHandle[KEY_SHOWS_ARCHIVED] ?: false)
    val showsArchived: StateFlow<Boolean> = _showsArchived.asStateFlow()

    private val _items = MutableStateFlow<List<GroupChannelItem>>(emptyList())
    val items: StateFlow<List<GroupChannelItem>> = _items.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // These are touched only on the main thread, where the SDK calls handlers, callbacks and
    // collection handlers by default.
    private var collection: GroupChannelCollection? = null
    private var isLoading = false
    private var isWaitingForLogin = false

    /** The URLs of the channels being hidden, archived or unarchived, to ignore a second request. */
    private val changingUrls = mutableSetOf<String>()

    private val collectionHandler = object : GroupChannelCollectionHandler {
        override fun onChannelsAdded(context: GroupChannelContext, channels: List<GroupChannel>) {
            publish()
        }

        // Also called for unread count and last message changes.
        override fun onChannelsUpdated(context: GroupChannelContext, channels: List<GroupChannel>) {
            publish()
        }

        // Also called when the current user leaves the channel, declines an invitation or is banned.
        override fun onChannelsDeleted(context: GroupChannelContext, deletedChannelUrls: List<String>) {
            publish()
        }
    }

    init {
        waitForLogin()
    }

    /**
     * Tries again what failed: the login, which is missing after a failure, or the first page,
     * which the user cannot scroll to request.
     */
    fun onScreenResumed() {
        if (collection == null) waitForLogin() else if (_items.value.isEmpty()) loadNext()
    }

    /** Waits for the login at most once at a time, so that a failed login is reported once. */
    private fun waitForLogin() {
        if (isWaitingForLogin) return
        isWaitingForLogin = true
        ChatSession.runWhenLoggedIn { loggedIn ->
            isWaitingForLogin = false
            if (!viewModelScope.isActive) return@runWhenLoggedIn
            if (!loggedIn) {
                _toasts.trySend(getString(CommonR.string.user_id_info_error))
                return@runWhenLoggedIn
            }
            if (collection == null) createCollection()
        }
    }

    fun setShowsArchived(showsArchived: Boolean) {
        if (showsArchived == _showsArchived.value) return
        savedStateHandle[KEY_SHOWS_ARCHIVED] = showsArchived
        _showsArchived.value = showsArchived
        _items.value = emptyList()
        if (collection != null) {
            collection?.dispose()
            isLoading = false
            createCollection()
        }
    }

    private fun createCollection() {
        // Includes the channels without messages, such as a channel the user was just invited to.
        val query = GroupChannel.createMyGroupChannelListQuery(
            GroupChannelListQueryParams(
                order = GroupChannelListQueryOrder.LATEST_LAST_MESSAGE,
                myMemberStateFilter = MyMemberStateFilter.ALL,
                includeEmpty = true,
                hiddenChannelFilter = if (_showsArchived.value) {
                    HiddenChannelFilter.HIDDEN_PREVENT_AUTO_UNHIDE
                } else {
                    HiddenChannelFilter.UNHIDDEN
                },
            )
        )
        val params = GroupChannelCollectionCreateParams(query).apply {
            groupChannelCollectionHandler = collectionHandler
        }
        collection = SendbirdChat.createGroupChannelCollection(params)
        loadNext()
    }

    /** Loads the next page. The collection has nothing loaded until the first call. */
    fun loadNext() {
        val current = collection ?: return
        if (isLoading || !current.hasMore) return

        isLoading = true
        current.loadMore { _, e ->
            if (current !== collection) return@loadMore
            isLoading = false
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@loadMore
            }
            publish()
        }
    }

    /** The collection keeps its channels in the order of the query, with the changes applied. */
    private fun publish() {
        val channels = collection?.channelList ?: return
        _items.value = channels.map { channel ->
            val lastMessage = channel.lastMessage
            GroupChannelItem(
                url = channel.url,
                name = channel.name,
                title = channel.displayTitle(),
                lastMessageText = lastMessage?.message ?: TextUtils.NEW_CHANNEL_DEFAULT_TEXT,
                time = lastMessage?.createdAt ?: channel.createdAt,
                isArchived = channel.hiddenState == HiddenState.HIDDEN_PREVENT_AUTO_UNHIDE,
            )
        }
    }

    /** Hides the channel until a new message arrives. */
    fun hide(url: String) = changeHiddenState(url) { channel, handler ->
        channel.hide(hidePreviousMessages = false, allowAutoUnhide = true, handler)
    }

    /** Hides the channel until it is unarchived, also when new messages arrive. */
    fun archive(url: String) = changeHiddenState(url) { channel, handler ->
        channel.hide(hidePreviousMessages = false, allowAutoUnhide = false, handler)
    }

    fun unarchive(url: String) = changeHiddenState(url) { channel, handler -> channel.unhide(handler) }

    /**
     * Gets the channel by its URL, because the choice can come back right after the screen was
     * restored after process death, before the collection has loaded the channel. The collection
     * shows the result.
     */
    private fun changeHiddenState(url: String, change: (GroupChannel, CompletionHandler) -> Unit) {
        if (!changingUrls.add(url)) return
        val onFailure = { e: SendbirdException? ->
            changingUrls.remove(url)
            _toasts.trySend(e?.message ?: getString(CommonR.string.user_id_info_error))
        }
        ChatSession.runWhenLoggedIn { loggedIn ->
            if (!loggedIn) {
                onFailure(null)
                return@runWhenLoggedIn
            }
            GroupChannel.getChannel(url) { channel, e ->
                if (e != null || channel == null) {
                    onFailure(e)
                    return@getChannel
                }
                change(channel) { changeError ->
                    if (changeError != null) onFailure(changeError) else changingUrls.remove(url)
                }
            }
        }
    }

    override fun onCleared() {
        collection?.dispose()
        collection = null
    }

    private companion object {
        const val KEY_SHOWS_ARCHIVED = "shows_archived"
    }
}

/** The channel's name, or its members when it has the default name. */
fun GroupChannel.displayTitle(): String =
    if (name.isBlank() || name == TextUtils.CHANNEL_DEFAULT_NAME) TextUtils.getGroupChannelTitle(this) else name
