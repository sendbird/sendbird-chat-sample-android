package com.sendbird.chat.module.ui.base

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.module.R
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.SharedPreferenceUtils
import com.sendbird.chat.module.utils.getString
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

sealed interface SignUpEvent {
    data class ShowError(val text: String) : SignUpEvent
    data class SignedIn(val isNicknameRequired: Boolean) : SignUpEvent
}

class SignUpViewModel(application: Application) : AndroidViewModel(application) {

    private val _isConnecting = MutableStateFlow(false)

    /** Stays true once signed in, because the screen then closes. */
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _events = Channel<SignUpEvent>(Channel.BUFFERED)
    val events: Flow<SignUpEvent> = _events.receiveAsFlow()

    /** With local caching, a user who has connected on this device before also signs in offline. */
    fun signIn(userId: String) {
        if (_isConnecting.value) return
        if (userId.isBlank()) {
            _events.trySend(SignUpEvent.ShowError(getString(R.string.user_id_empty_msg)))
            return
        }

        _isConnecting.value = true
        ChatSession.whenInitialized { initError ->
            if (initError != null) {
                _isConnecting.value = false
                _events.trySend(SignUpEvent.ShowError("${initError.message}"))
                return@whenInitialized
            }
            SendbirdChat.connect(userId) { user, e ->
                if (user == null) {
                    _isConnecting.value = false
                    _events.trySend(SignUpEvent.ShowError("${e?.message}"))
                    return@connect
                }
                SharedPreferenceUtils.userId = user.userId
                _events.trySend(SignUpEvent.SignedIn(isNicknameRequired = user.nickname.isBlank()))
            }
        }
    }
}
