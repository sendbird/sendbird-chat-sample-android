package com.sendbird.chat.sample.groupchannel.pushtranslations.ui.main

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.sample.groupchannel.pushtranslations.ui.PushTranslationsApplication
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive

data class PushUiState(
    /** Null until the option has been read from the server. */
    val isPushOn: Boolean? = null,
    val isSaving: Boolean = false,
)

/**
 * Registers this device for pushes once the user has logged in, sets the languages the server
 * translates the pushes into, and turns the pushes of the user on and off.
 *
 * The switch is the push trigger option of the user, which the server applies to all of the user's
 * devices. So the device token stays registered while the pushes are off, and only logout removes it.
 */
class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PushUiState())
    val state: StateFlow<PushUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    init {
        // The app registers at start only when a user was logged in before, so this covers a new
        // login. The channel list reports a failed login.
        ChatSession.runWhenLoggedIn { loggedIn ->
            if (viewModelScope.isActive && loggedIn) getApplication<PushTranslationsApplication>().registerPushHandler()
        }
    }

    // Touched only on the main thread, where the SDK calls back by default.
    private var isUpdatingLanguages = false

    /**
     * Reads the option now and after every reconnection, for as long as the caller collects. The
     * screen collects it while resumed, so that a change made on another device shows on return.
     * Sets the preferred languages too until that has succeeded.
     */
    suspend fun keepUpdated() {
        ChatSession.connections().collect {
            loadPushOption()
            updatePreferredLanguages()
        }
    }

    /**
     * The server translates each message into the preferred languages of the receiver and adds the
     * translations to the push. The user from the login already has the saved languages, so the
     * call is skipped once they are set.
     */
    private fun updatePreferredLanguages() {
        val user = SendbirdChat.currentUser ?: return
        if (isUpdatingLanguages || user.preferredLanguages == PREFERRED_LANGUAGES) return
        isUpdatingLanguages = true
        SendbirdChat.updateCurrentUserInfo(PREFERRED_LANGUAGES) { e ->
            isUpdatingLanguages = false
            if (e != null) _toasts.trySend("${e.message}")
        }
    }

    private fun loadPushOption() {
        SendbirdChat.getPushTriggerOption { option, e ->
            if (e != null || option == null) {
                _toasts.trySend("${e?.message}")
                return@getPushTriggerOption
            }
            // A save that is running decides the option.
            if (_state.value.isSaving) return@getPushTriggerOption
            // MENTION_ONLY counts as on.
            _state.update { it.copy(isPushOn = option != SendbirdChat.PushTriggerOption.OFF) }
        }
    }

    /** Ignored until the option is loaded and while it is saved. */
    fun setPushOn(on: Boolean) {
        val current = _state.value
        if (current.isPushOn == null || current.isSaving || current.isPushOn == on) return
        _state.update { it.copy(isSaving = true) }
        val option = if (on) SendbirdChat.PushTriggerOption.ALL else SendbirdChat.PushTriggerOption.OFF
        SendbirdChat.setPushTriggerOption(option) { e ->
            if (e != null) {
                _state.update { it.copy(isSaving = false) }
                _toasts.trySend("${e.message}")
                return@setPushTriggerOption
            }
            _state.update { PushUiState(isPushOn = on) }
        }
    }

    private companion object {
        /** ISO 639-1 codes. */
        val PREFERRED_LANGUAGES = listOf("en", "de", "es", "fr")
    }
}
