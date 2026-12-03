package com.sendbird.chat.sample.groupchannel.onlinemembers.ui.user

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.params.ApplicationUserListQueryParams
import com.sendbird.android.user.User
import com.sendbird.android.user.query.ApplicationUserListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow

data class MemberItem(
    val userId: String,
    val name: String,
    val profileUrl: String,
    /** The profile URL without the auth token, which stays the same while the URL changes. */
    val profileCacheKey: String,
    val isOnline: Boolean,
)

sealed interface MemberListEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : MemberListEvent
}

/**
 * Lists the members of a group channel with their current connection status. The members of a
 * channel carry the status they had when the channel was loaded, and no event reports a change of
 * it, so the members are looked up in the application user list again every minute.
 */
class MemberListViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    private val _events = Channel<MemberListEvent>(Channel.CONFLATED)
    val events: Flow<MemberListEvent> = _events.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls callbacks by default.

    /** A page of a replaced query is ignored. */
    private var query: ApplicationUserListQuery? = null

    /** A failure is shown once, not on every check while it keeps failing, such as while offline. */
    private var isFailing = false

    /**
     * Loads the members now, every minute, and after every reconnection, for as long as the caller
     * collects. The screen collects it while resumed. Closes the screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collectLatest {
            loggedIn = true
            while (true) {
                load()
                delay(CHECK_INTERVAL_MILLIS)
            }
        }
        if (!loggedIn) _events.trySend(MemberListEvent.Close(getString(CommonR.string.user_id_info_error)))
    }

    /** The members of the channel are shown until the first check finishes. */
    private fun load() {
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _events.trySend(MemberListEvent.Close("${e?.message}"))
                return@getChannel
            }
            if (_items.value.isEmpty()) publish(channel.members)

            val memberIds = channel.members.map { it.userId }
            // An empty ID filter is not sent at all, and the query would return every user of the application.
            if (memberIds.isEmpty()) return@getChannel
            val query = SendbirdChat.createApplicationUserListQuery(
                ApplicationUserListQueryParams(userIdsFilter = memberIds, limit = PAGE_SIZE)
            )
            this.query = query
            loadAll(query, emptyList())
        }
    }

    /** Loads every page. On a failure, the list shown before stays instead of a partial one. */
    private fun loadAll(query: ApplicationUserListQuery, loaded: List<User>) {
        query.next { users, e ->
            if (query !== this.query) return@next
            if (e != null || users == null) {
                Log.w(TAG, "Checking the connection status failed.", e)
                if (!isFailing) _toasts.trySend("${e?.message}")
                isFailing = true
                return@next
            }
            val all = loaded + users
            if (query.hasNext && users.isNotEmpty()) {
                loadAll(query, all)
                return@next
            }
            isFailing = false
            publish(all.sortedBy { it.nickname.ifBlank { it.userId }.lowercase() })
        }
    }

    private fun publish(users: List<User>) {
        _items.value = users.map { user ->
            MemberItem(
                userId = user.userId,
                name = user.nickname.ifBlank { user.userId },
                profileUrl = user.profileUrl,
                profileCacheKey = user.plainProfileImageUrl,
                isOnline = user.connectionStatus == User.ConnectionStatus.ONLINE,
            )
        }
    }

    private companion object {
        const val TAG = "MemberListViewModel"
        const val CHECK_INTERVAL_MILLIS = 60_000L
        const val PAGE_SIZE = 100
    }
}
