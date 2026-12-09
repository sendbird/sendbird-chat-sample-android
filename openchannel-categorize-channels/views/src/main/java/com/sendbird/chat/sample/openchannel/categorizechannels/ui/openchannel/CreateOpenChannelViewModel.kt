package com.sendbird.chat.sample.openchannel.categorizechannels.ui.openchannel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.params.OpenChannelCreateParams
import com.sendbird.android.user.User
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.openchannel.categorizechannels.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive

sealed interface CreateOpenChannelEvent {
    data class ShowError(val text: String) : CreateOpenChannelEvent
    data class Created(val channelUrl: String, val channelTitle: String) : CreateOpenChannelEvent
}

class CreateOpenChannelViewModel(application: Application) : AndroidViewModel(application) {

    private val _isCreating = MutableStateFlow(false)

    /** Stays true once the channel is created, because the screen then closes. */
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _events = Channel<CreateOpenChannelEvent>(Channel.BUFFERED)
    val events: Flow<CreateOpenChannelEvent> = _events.receiveAsFlow()

    /**
     * The current user becomes an operator, who can rename and delete the channel. The channel gets
     * the MEME custom type, its category.
     */
    fun createOpenChannel(name: String) {
        if (_isCreating.value) return
        if (name.isBlank()) {
            _events.trySend(CreateOpenChannelEvent.ShowError(getString(R.string.channel_name_enter_msg)))
            return
        }

        _isCreating.value = true
        // The current user, the operator, is missing after the system restored this screen.
        ChatSession.runWhenLoggedIn { loggedIn ->
            if (!viewModelScope.isActive) return@runWhenLoggedIn
            val user = SendbirdChat.currentUser
            if (!loggedIn || user == null) {
                _isCreating.value = false
                _events.trySend(CreateOpenChannelEvent.ShowError(getString(CommonR.string.user_id_info_error)))
                return@runWhenLoggedIn
            }
            createChannel(name, user)
        }
    }

    private fun createChannel(name: String, operator: User) {
        val params = OpenChannelCreateParams().apply {
            this.name = name
            operators = listOf(operator)
            customType = MEME_CHANNEL_TYPE
        }
        OpenChannel.createChannel(params) { channel, e ->
            if (e != null || channel == null) {
                _isCreating.value = false
                _events.trySend(CreateOpenChannelEvent.ShowError("${e?.message}"))
                return@createChannel
            }
            _events.trySend(CreateOpenChannelEvent.Created(channel.url, channel.displayTitle()))
        }
    }
}
