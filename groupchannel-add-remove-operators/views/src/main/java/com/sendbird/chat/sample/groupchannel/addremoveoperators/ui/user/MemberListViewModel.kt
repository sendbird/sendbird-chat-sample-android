package com.sendbird.chat.sample.groupchannel.addremoveoperators.ui.user

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.exception.SendbirdException
import com.sendbird.android.handler.CompletionHandler
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.user.User
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.Constants
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.addremoveoperators.R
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

/** Lists the members of a group channel, and lets an operator register or unregister operators. */
class MemberListViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val channelUrl: String = savedStateHandle[Constants.INTENT_KEY_CHANNEL_URL] ?: ""

    private val _items = MutableStateFlow<List<MemberItem>>(emptyList())
    val items: StateFlow<List<MemberItem>> = _items.asStateFlow()

    /** Registering or unregistering an operator. */
    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _events = Channel<MemberListEvent>(Channel.CONFLATED)
    val events: Flow<MemberListEvent> = _events.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls handlers and callbacks by default.
    private var channel: GroupChannel? = null

    /**
     * The choices of a dialog that came back before the channel was loaded, such as right after the
     * screen was restored after process death.
     */
    private val actionsWaitingForChannel = mutableListOf<(GroupChannel) -> Unit>()

    private val handlerId = "MEMBER_LIST_HANDLER_${UUID.randomUUID()}"

    init {
        SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
            override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

            /**
             * Another operator changed the operators, or this user did. The SDK has updated the
             * roles of the members and myRole of the channel by then.
             */
            override fun onOperatorUpdated(channel: BaseChannel) {
                if (channel.url == channelUrl && channel is GroupChannel) publish(channel)
            }
        })
    }

    /**
     * Loads the members now and after every reconnection, for as long as the caller collects. The
     * screen collects it while resumed, so that the online states are current on every return.
     * Closes the screen when the login fails.
     */
    suspend fun keepUpdated() {
        var loggedIn = false
        ChatSession.connections().collect {
            loggedIn = true
            load()
        }
        if (!loggedIn) _events.trySend(MemberListEvent.Close(getString(CommonR.string.user_id_info_error)))
    }

    /**
     * With local caching, getChannel() returns the cached channel when the server cannot be
     * reached, and refresh() then fails. The cached members stay on the screen in that case.
     */
    private fun load() {
        GroupChannel.getChannel(channelUrl) { channel, e ->
            if (e != null || channel == null) {
                _events.trySend(MemberListEvent.Close("${e?.message}"))
                return@getChannel
            }
            publish(channel)
            channel.refresh { refreshError ->
                if (refreshError == null) publish(channel)
            }
        }
    }

    /**
     * Only operators can change the operators. The server refuses the others with
     * SendbirdError.ERR_NON_AUTHORIZED, so the screen checks this before it offers the change.
     */
    fun canChangeOperators(): Boolean = channel?.myRole == Role.OPERATOR

    /** The screen shows the new role once the channel is refreshed, or once the operator event arrives. */
    fun setOperator(userId: String, isOperator: Boolean) = runWhenLoaded { channel ->
        if (_isBusy.value) return@runWhenLoaded
        _isBusy.value = true
        val onResult = CompletionHandler { e: SendbirdException? ->
            _isBusy.value = false
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@CompletionHandler
            }
            _toasts.trySend(getString(if (isOperator) R.string.operator_registered_msg else R.string.operator_unregistered_msg))
            channel.refresh { refreshError ->
                if (refreshError == null) publish(channel)
            }
        }
        if (isOperator) channel.addOperators(listOf(userId), onResult) else channel.removeOperators(listOf(userId), onResult)
    }

    private fun runWhenLoaded(action: (GroupChannel) -> Unit) {
        val channel = channel
        if (channel != null) action(channel) else actionsWaitingForChannel += action
    }

    private fun publish(channel: GroupChannel) {
        this.channel = channel
        _items.value = channel.members.map { member ->
            MemberItem(
                userId = member.userId,
                name = member.nickname.ifBlank { member.userId },
                profileUrl = member.profileUrl,
                profileCacheKey = member.plainProfileImageUrl,
                isOnline = member.connectionStatus == User.ConnectionStatus.ONLINE,
                isOperator = member.role == Role.OPERATOR,
            )
        }
        val actions = actionsWaitingForChannel.toList()
        actionsWaitingForChannel.clear()
        actions.forEach { it(channel) }
    }

    override fun onCleared() {
        SendbirdChat.removeChannelHandler(handlerId)
        actionsWaitingForChannel.clear()
    }
}
