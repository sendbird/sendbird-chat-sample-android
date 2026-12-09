package com.sendbird.chat.sample.groupchannel.membersandoperators.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.MemberListQueryParams
import com.sendbird.android.user.Member
import com.sendbird.android.user.User
import com.sendbird.android.user.query.MemberListQuery
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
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
    val isOperator: Boolean,
)

sealed interface MemberListEvent {
    /** The channel could not be loaded, for example because it was deleted. */
    data class Close(val error: String) : MemberListEvent
}

/** Lists the operators of a group channel first, then the other members, each by nickname, page by page. */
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

    // Touched only on the main thread, where the SDK calls handlers and callbacks by default.

    /** A page of a replaced query is ignored. */
    private var query: MemberListQuery? = null
    private var members: List<Member> = emptyList()

    private val handlerId = "MEMBER_LIST_HANDLER_${UUID.randomUUID()}"

    init {
        SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
            override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

            /** An operator was registered or unregistered, which changes the order of the list. */
            override fun onOperatorUpdated(channel: BaseChannel) {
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
            showList(channel)
        }
    }

    /**
     * The members of the channel object are not sorted by role, so the server sorts them with a
     * member list query. The list shown before stays until the first page arrives.
     */
    private fun showList(channel: GroupChannel) {
        query = channel.createMemberListQuery(
            MemberListQueryParams(order = MemberListQuery.Order.OPERATOR_THEN_MEMBER_ALPHABETICAL, limit = PAGE_SIZE)
        )
        members = emptyList()
        loadNext()
    }

    /**
     * The query runs one page at a time. A page that failed, for example while offline, is tried
     * again on the next scroll, and the whole list is loaded again after a reconnection and on every
     * return to the screen.
     */
    fun loadNext() {
        val query = query ?: return
        if (query.isLoading || !query.hasNext) return
        query.next { page, e ->
            if (query !== this.query) return@next
            if (e != null || page == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            members = members + page
            publish(members)
        }
    }

    private fun publish(members: List<Member>) {
        _items.value = members.map { member ->
            MemberItem(
                userId = member.userId,
                name = member.nickname.ifBlank { member.userId },
                profileUrl = member.profileUrl,
                profileCacheKey = member.plainProfileImageUrl,
                isOnline = member.connectionStatus == User.ConnectionStatus.ONLINE,
                isOperator = member.role == Role.OPERATOR,
            )
        }
    }

    override fun onCleared() {
        SendbirdChat.removeChannelHandler(handlerId)
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
