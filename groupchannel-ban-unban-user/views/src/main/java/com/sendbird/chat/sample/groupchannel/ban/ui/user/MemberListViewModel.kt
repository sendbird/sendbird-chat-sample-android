package com.sendbird.chat.sample.groupchannel.ban.ui.user

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.user.RestrictedUser
import com.sendbird.android.user.User
import com.sendbird.android.user.query.BannedUserListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.ban.R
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

enum class MemberListMode { MEMBERS, BANNED }

sealed interface MemberListEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : MemberListEvent
}

/**
 * Lists the members or the banned users of a group channel, and lets an operator ban members and
 * unban banned users. A banned user is removed from the channel, and needs an invitation to join
 * again once unbanned.
 */
class MemberListViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _mode = MutableStateFlow(savedStateHandle[KEY_MODE] ?: MemberListMode.MEMBERS)
    val mode: StateFlow<MemberListMode> = _mode.asStateFlow()

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    /** Banning or unbanning a user. */
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = Channel<MemberListEvent>(Channel.CONFLATED)
    val events: Flow<MemberListEvent> = _events.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls handlers and callbacks by default.
    private var channel: GroupChannel? = null
    private var bannedUserQuery: BannedUserListQuery? = null
    private var bannedUsers: List<User> = emptyList()

    /**
     * The choices of a dialog that came back before the channel was loaded, such as right after the
     * screen was restored after process death.
     */
    private val actionsWaitingForChannel = mutableListOf<(GroupChannel) -> Unit>()

    private val handlerId = "MEMBER_LIST_HANDLER_${UUID.randomUUID()}"

    init {
        SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
            override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

            /** The SDK has removed the banned user from the members by then. */
            override fun onUserBanned(channel: BaseChannel, restrictedUser: RestrictedUser) {
                if (channel.url == channelUrl && channel is GroupChannel) showList(channel)
            }

            override fun onUserUnbanned(channel: BaseChannel, user: User) {
                if (channel.url == channelUrl && channel is GroupChannel) showList(channel)
            }
        })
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
            val actions = actionsWaitingForChannel.toList()
            actionsWaitingForChannel.clear()
            actions.forEach { it(channel) }
        }
    }

    fun setMode(mode: MemberListMode) {
        if (mode == _mode.value) return
        savedStateHandle[KEY_MODE] = mode
        _mode.value = mode
        _items.value = emptyList()
        channel?.let(::showList)
    }

    /**
     * With local caching, getChannel() returns the cached channel when the server cannot be
     * reached, and refresh() then fails. The cached members stay on the screen in that case.
     */
    private fun showList(channel: GroupChannel) {
        when (_mode.value) {
            MemberListMode.MEMBERS -> {
                bannedUserQuery = null
                publish(channel.members)
                channel.refresh { e ->
                    if (e == null && _mode.value == MemberListMode.MEMBERS) publish(channel.members)
                }
            }
            MemberListMode.BANNED -> {
                bannedUserQuery = channel.createBannedUserListQuery()
                bannedUsers = emptyList()
                loadNext()
            }
        }
    }

    /** Loads the next page of banned users. The members are not paged. */
    fun loadNext() {
        val query = bannedUserQuery ?: return
        if (query.isLoading || !query.hasNext) return
        query.next { users, e ->
            if (query !== bannedUserQuery) return@next
            if (e != null || users == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            bannedUsers = bannedUsers + users
            publish(bannedUsers)
        }
    }

    /**
     * Only operators can ban and unban users. The server refuses the others with
     * SendbirdError.ERR_NON_AUTHORIZED, so the screen checks this before it offers the change.
     */
    fun canBan(): Boolean = channel?.myRole == Role.OPERATOR

    /** Bans the member until an operator unbans them. */
    fun ban(userId: String) = runModeration(R.string.user_banned_msg) { channel, onResult ->
        channel.banUser(userId, null, BAN_INDEFINITELY) { onResult(it) }
    }

    fun unban(userId: String) = runModeration(R.string.user_unbanned_msg) { channel, onResult ->
        channel.unbanUser(userId) { onResult(it) }
    }

    /** The list is loaded again on success, also before the ban event arrives. */
    private fun runModeration(@StringRes successMessage: Int, action: (GroupChannel, (SendbirdException?) -> Unit) -> Unit) =
        runWhenLoaded { channel ->
            if (_isBusy.value) return@runWhenLoaded
            _isBusy.value = true
            action(channel) { e ->
                _isBusy.value = false
                if (e != null) {
                    _toasts.trySend("${e.message}")
                    return@action
                }
                _toasts.trySend(getString(successMessage))
                showList(channel)
            }
        }

    private fun runWhenLoaded(action: (GroupChannel) -> Unit) {
        val channel = channel
        if (channel != null) action(channel) else actionsWaitingForChannel += action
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
        actionsWaitingForChannel.clear()
    }

    private companion object {
        const val KEY_MODE = "mode"

        /** The SDK bans for an undefined period with -1 seconds. */
        const val BAN_INDEFINITELY = -1
    }
}
