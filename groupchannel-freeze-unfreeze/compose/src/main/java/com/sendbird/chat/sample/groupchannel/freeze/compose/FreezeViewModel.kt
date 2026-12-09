package com.sendbird.chat.sample.groupchannel.freeze.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.ktx.extension.channel.awaitFreeze
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitRefresh
import com.sendbird.android.ktx.extension.channel.awaitUnfreeze
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class FreezeUiState(
    val isLoaded: Boolean = false,
    val isFrozen: Boolean = false,
    val isOperator: Boolean = false,
    val isUpdating: Boolean = false,
)

class FreezeViewModel(private val channelUrl: String) : ViewModel() {

    private val _state = MutableStateFlow(FreezeUiState())
    val state: StateFlow<FreezeUiState> = _state.asStateFlow()

    private var channel: GroupChannel? = null

    init {
        viewModelScope.launch {
            // Subscribed first, so that a change while the channel loads is not missed.
            launch {
                channelChanges(channelUrl).collect(::onChannelChanged)
            }
            // The freeze and operator events of the time offline are not sent again.
            launch {
                reconnections().collect {
                    val groupChannel = channel ?: return@collect
                    runCatchingCancellable { groupChannel.awaitRefresh() }
                    onChannelChanged(groupChannel)
                }
            }
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl) }.onSuccess { groupChannel ->
                channel = groupChannel
                _state.update { it.copy(isLoaded = true) }
                onChannelChanged(groupChannel)
            }
        }
    }

    private fun onChannelChanged(groupChannel: GroupChannel) {
        _state.update { it.copy(isFrozen = groupChannel.isFrozen, isOperator = groupChannel.myRole == Role.OPERATOR) }
    }

    /** Only operators can freeze a channel. For the other members the SDK reports an error. */
    fun toggle(onError: (String) -> Unit) {
        val groupChannel = channel ?: return
        if (_state.value.isUpdating) return
        _state.update { it.copy(isUpdating = true) }
        viewModelScope.launch {
            runCatchingCancellable {
                if (groupChannel.isFrozen) groupChannel.awaitUnfreeze() else groupChannel.awaitFreeze()
            }.onFailure { onError(it.toUserMessage()) }
            onChannelChanged(groupChannel)
            _state.update { it.copy(isUpdating = false) }
        }
    }
}

/** Emits the channel each time it is frozen or unfrozen, or its operators change. */
private fun channelChanges(channelUrl: String): Flow<GroupChannel> = callbackFlow {
    val handlerId = "freeze-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onChannelFrozen(channel: BaseChannel) = onChanged(channel)

        override fun onChannelUnfrozen(channel: BaseChannel) = onChanged(channel)

        override fun onOperatorUpdated(channel: BaseChannel) = onChanged(channel)

        private fun onChanged(channel: BaseChannel) {
            if (channel is GroupChannel && channel.url == channelUrl) trySend(channel)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
