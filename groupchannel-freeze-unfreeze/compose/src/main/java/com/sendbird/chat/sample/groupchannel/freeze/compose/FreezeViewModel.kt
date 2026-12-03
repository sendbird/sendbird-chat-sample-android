package com.sendbird.chat.sample.groupchannel.freeze.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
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
                frozenChanges(channelUrl).collect { frozen -> _state.update { it.copy(isFrozen = frozen) } }
            }
            // The freeze events of the time offline are not sent again.
            launch {
                reconnections().collect {
                    val groupChannel = channel ?: return@collect
                    runCatchingCancellable { groupChannel.awaitRefresh() }
                    _state.update { it.copy(isFrozen = groupChannel.isFrozen) }
                }
            }
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl) }.onSuccess { groupChannel ->
                channel = groupChannel
                _state.update { it.copy(isLoaded = true, isFrozen = groupChannel.isFrozen) }
            }
        }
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
            _state.update { it.copy(isFrozen = groupChannel.isFrozen, isUpdating = false) }
        }
    }
}

/** Emits whether the channel is frozen each time an operator freezes or unfreezes it. */
private fun frozenChanges(channelUrl: String): Flow<Boolean> = callbackFlow {
    val handlerId = "freeze-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onChannelFrozen(channel: BaseChannel) {
            if (channel.url == channelUrl) trySend(true)
        }

        override fun onChannelUnfrozen(channel: BaseChannel) {
            if (channel.url == channelUrl) trySend(false)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
