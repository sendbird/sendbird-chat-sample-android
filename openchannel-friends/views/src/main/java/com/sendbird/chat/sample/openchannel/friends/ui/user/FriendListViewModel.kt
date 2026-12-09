package com.sendbird.chat.sample.openchannel.friends.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.params.FriendListQueryParams
import com.sendbird.android.user.User
import com.sendbird.android.user.query.FriendListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive

data class MemberItem(
    val userId: String,
    val name: String,
    val profileUrl: String,
    /** The profile URL without the auth token, which stays the same while the URL changes. */
    val profileCacheKey: String,
    val isOnline: Boolean,
)

/**
 * Lists the friends of the current user and adds and deletes friends. Each user keeps their own
 * list of friends, apart from any channel.
 */
class FriendListViewModel(application: Application) : AndroidViewModel(application) {

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    /** Adding or deleting friends. */
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits the reason once the screen must close. */
    private val _closed = Channel<String>(Channel.CONFLATED)
    val closed: Flow<String> = _closed.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls back by default.
    private var query: FriendListQuery? = null

    /** The query whose pages [friends] holds. */
    private var shownQuery: FriendListQuery? = null
    private var friends: List<User> = emptyList()

    /**
     * Loads the first page now and after every reconnection, for as long as the caller collects. The
     * screen collects it while resumed, so that the list is current on every return. Closes the
     * screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            reload()
        }
        if (!loggedIn) _closed.trySend(getString(CommonR.string.user_id_info_error))
    }

    /** The friends shown so far stay until the first page of the new query replaces them. */
    private fun reload() {
        val newQuery = SendbirdChat.createFriendListQuery(FriendListQueryParams())
        query = newQuery
        loadPage(newQuery)
    }

    /** Loads the next page. */
    fun loadNext() {
        val query = query ?: return
        if (query.isLoading || !query.hasNext) return
        loadPage(query)
    }

    private fun loadPage(query: FriendListQuery) {
        query.next { users, e ->
            if (query !== this.query) return@next
            if (e != null || users == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            friends = if (query === shownQuery) friends + users else users
            shownQuery = query
            publish()
        }
    }

    /** The IDs that cannot be added: the friends loaded so far and the current user. */
    fun unselectableUserIds(): List<String> =
        (friends.map { it.userId } + listOfNotNull(SendbirdChat.currentUser?.userId)).distinct()

    /**
     * The picked users can come back right after the screen was restored after process death, so
     * this waits for the login.
     */
    fun addFriends(userIds: List<String>) {
        if (userIds.isEmpty()) return
        runChange { onResult -> SendbirdChat.addFriends(userIds) { _, e -> onResult(e) } }
    }

    fun deleteFriend(userId: String) {
        runChange { onResult -> SendbirdChat.deleteFriend(userId) { e -> onResult(e) } }
    }

    /** Runs one change at a time and loads the list again once it succeeds. */
    private fun runChange(change: ((SendbirdException?) -> Unit) -> Unit) {
        if (_isBusy.value) return
        _isBusy.value = true
        ChatSession.runWhenLoggedIn { loggedIn ->
            if (!viewModelScope.isActive) return@runWhenLoggedIn
            if (!loggedIn) {
                _isBusy.value = false
                _toasts.trySend(getString(CommonR.string.user_id_info_error))
                return@runWhenLoggedIn
            }
            change { e ->
                _isBusy.value = false
                if (e != null) {
                    _toasts.trySend("${e.message}")
                    return@change
                }
                reload()
            }
        }
    }

    private fun publish() {
        _items.value = friends.map { user ->
            MemberItem(
                userId = user.userId,
                name = user.nickname.ifBlank { user.userId },
                profileUrl = user.profileUrl,
                profileCacheKey = user.plainProfileImageUrl,
                isOnline = user.connectionStatus == User.ConnectionStatus.ONLINE,
            )
        }
    }
}
