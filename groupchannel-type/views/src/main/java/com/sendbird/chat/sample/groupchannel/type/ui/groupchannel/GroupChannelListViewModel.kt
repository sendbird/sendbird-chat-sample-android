package com.sendbird.chat.sample.groupchannel.type.ui.groupchannel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.query.GroupChannelListQueryOrder
import com.sendbird.android.channel.query.MyMemberStateFilter
import com.sendbird.android.channel.query.PublicChannelFilter
import com.sendbird.android.collection.GroupChannelCollection
import com.sendbird.android.collection.GroupChannelContext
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
)

/**
 * Shows the group channels of the current user with a GroupChannelCollection.
 *
 * The collection loads the channels from the local cache first, keeps them up to date with
 * real-time events, and catches up with the changes missed while disconnected by itself. So this
 * screen needs neither a channel handler nor a reload after a reconnection.
 */
class GroupChannelListViewModel(application: Application) : AndroidViewModel(application) {

    private val _items = MutableStateFlow<List<GroupChannelItem>>(emptyList())
    val items: StateFlow<List<GroupChannelItem>> = _items.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // These are touched only on the main thread, where the SDK calls handlers, callbacks and
    // collection handlers by default.
    private var collection: GroupChannelCollection? = null
    private var isLoading = false
    private var isWaitingForLogin = false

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

    private fun createCollection() {
        // Includes the channels without messages, such as a channel the user was just invited to.
        val query = GroupChannel.createMyGroupChannelListQuery(
            GroupChannelListQueryParams(
                order = GroupChannelListQueryOrder.LATEST_LAST_MESSAGE,
                myMemberStateFilter = MyMemberStateFilter.ALL,
                includeEmpty = true,
                publicChannelFilter = PublicChannelFilter.ALL,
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
                title = channel.displayTitle() + channel.typeLabel(),
                lastMessageText = lastMessage?.message ?: TextUtils.NEW_CHANNEL_DEFAULT_TEXT,
                time = lastMessage?.createdAt ?: channel.createdAt,
            )
        }
    }

    override fun onCleared() {
        collection?.dispose()
        collection = null
    }
}

/** The types of the channel after its title, or nothing for a private channel. A broadcast channel is a super group channel too. */
private fun GroupChannel.typeLabel(): String {
    val types = listOfNotNull(
        when {
            isBroadcast -> "Broadcast"
            isSuper -> "Super"
            else -> null
        },
        "Public".takeIf { isPublic },
        "Distinct".takeIf { isDistinct },
    )
    return if (types.isEmpty()) "" else types.joinToString(prefix = " (", postfix = ")")
}

/** The channel's name, or its members when it has the default name. */
fun GroupChannel.displayTitle(): String =
    if (name.isBlank() || name == TextUtils.CHANNEL_DEFAULT_NAME) TextUtils.getGroupChannelTitle(this) else name
