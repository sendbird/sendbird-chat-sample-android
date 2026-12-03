package com.sendbird.chat.sample.groupchannel.bannedandmutedusers.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.MemberListQueryParams
import com.sendbird.android.user.RestrictedUser
import com.sendbird.android.user.User
import com.sendbird.android.user.query.BannedUserListQuery
import com.sendbird.android.user.query.MemberListQuery
import com.sendbird.android.user.query.MutedMemberFilter
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import java.util.UUID

data class MemberItem(
    val userId: String,
    val name: String,
    val profileUrl: String,
    /** The profile URL without the auth token, which stays the same while the URL changes. */
    val profileCacheKey: String,
    val isOnline: Boolean,
)

enum class MemberListMode(val isForOperators: Boolean) {
    MEMBERS(isForOperators = false),
    BANNED(isForOperators = true),
    MUTED(isForOperators = true),
}

sealed interface MemberListEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : MemberListEvent
}

/** Lists the members of a group channel, or for an operator its banned users or its muted members. */
class MemberListViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _mode = MutableStateFlow(savedStateHandle[KEY_MODE] ?: MemberListMode.MEMBERS)
    val mode: StateFlow<MemberListMode> = _mode.asStateFlow()

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    private val _events = Channel<MemberListEvent>(Channel.CONFLATED)
    val events: Flow<MemberListEvent> = _events.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls handlers and callbacks by default.
    private var channel: GroupChannel? = null

    /** The query of the banned users or of the muted members. A page of a replaced query is ignored. */
    private var query: Any? = null
    private var pagedUsers: List<User> = emptyList()

    private val handlerId = "MEMBER_LIST_HANDLER_${UUID.randomUUID()}"

    init {
        SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
            override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

            override fun onUserBanned(channel: BaseChannel, restrictedUser: RestrictedUser) = onRestrictionChanged(channel)
            override fun onUserUnbanned(channel: BaseChannel, user: User) = onRestrictionChanged(channel)
            override fun onUserMuted(channel: BaseChannel, restrictedUser: RestrictedUser) = onRestrictionChanged(channel)
            override fun onUserUnmuted(channel: BaseChannel, user: User) = onRestrictionChanged(channel)
        })
    }

    /** An operator banned, unbanned, muted or unmuted someone. */
    private fun onRestrictionChanged(channel: BaseChannel) {
        if (channel.url == channelUrl && channel is GroupChannel) showList(channel)
    }

    /**
     * Loads the list now and after every reconnection, for as long as the caller collects. The
     * screen collects it while resumed, so that the list is current on every return. Closes the
     * screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            load()
        }
        if (!loggedIn) _events.trySend(MemberListEvent.Close(getString(CommonR.string.user_id_info_error)))
    }

    private fun load() {
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _events.trySend(MemberListEvent.Close("${e?.message}"))
                return@getChannel
            }
            this.channel = channel
            showList(channel)
        }
    }

    /**
     * Only operators can list the banned users and the muted members, so the others stay on the
     * member list.
     */
    fun setMode(mode: MemberListMode) {
        if (mode == _mode.value) return
        val channel = channel ?: return
        if (mode.isForOperators && channel.myRole != Role.OPERATOR) {
            _toasts.trySend(getString(R.string.operator_only_msg))
            return
        }
        savedStateHandle[KEY_MODE] = mode
        _mode.value = mode
        _items.value = emptyList()
        showList(channel)
    }

    /**
     * With local caching, getChannel() returns the cached channel when the server cannot be
     * reached, and refresh() then fails. The cached members stay on the screen in that case.
     */
    private fun showList(channel: GroupChannel) {
        pagedUsers = emptyList()
        when (_mode.value) {
            MemberListMode.MEMBERS -> {
                query = null
                publish(channel.members)
                channel.refresh { e ->
                    if (e == null && _mode.value == MemberListMode.MEMBERS) publish(channel.members)
                }
            }
            MemberListMode.BANNED -> {
                query = channel.createBannedUserListQuery()
                loadNext()
            }
            MemberListMode.MUTED -> {
                query = channel.createMemberListQuery(MemberListQueryParams(mutedMemberFilter = MutedMemberFilter.MUTED))
                loadNext()
            }
        }
    }

    /** Loads the next page of banned users or muted members. The members are not paged. */
    fun loadNext() {
        when (val query = query) {
            is BannedUserListQuery -> if (!query.isLoading && query.hasNext) query.next { users, e -> onPage(query, users, e) }
            is MemberListQuery -> if (!query.isLoading && query.hasNext) query.next { members, e -> onPage(query, members, e) }
        }
    }

    private fun onPage(query: Any, users: List<User>?, e: SendbirdException?) {
        if (query !== this.query) return
        if (e != null || users == null) {
            _toasts.trySend("${e?.message}")
            return
        }
        pagedUsers = pagedUsers + users
        publish(pagedUsers)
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

    override fun onCleared() {
        SendbirdChat.removeChannelHandler(handlerId)
    }

    private companion object {
        const val KEY_MODE = "mode"
    }
}
