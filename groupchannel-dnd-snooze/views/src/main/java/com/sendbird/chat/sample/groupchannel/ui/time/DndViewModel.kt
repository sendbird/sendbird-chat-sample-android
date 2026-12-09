package com.sendbird.chat.sample.groupchannel.ui.time

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.exception.SendbirdException
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
import com.sendbird.chat.module.utils.DoNotDisturb
import com.sendbird.chat.module.utils.DoNotDisturbRange
import com.sendbird.chat.module.utils.getString
import com.sendbird.chat.sample.groupchannel.R
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DndUiState(
    /** Whether the server has a Do Not Disturb range. Null until it is loaded. */
    val isSet: Boolean? = null,
    /** Saving or deleting the range. */
    val isBusy: Boolean = false,
)

/**
 * The current user's daily Do Not Disturb range, which the server keeps for all the user's devices.
 * The [DoNotDisturb] helper explains which SDK calls it takes.
 */
class DndViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(DndUiState(isSet = savedStateHandle[KEY_IS_SET]))
    val state: StateFlow<DndUiState> = _state.asStateFlow()

    /** The loaded range, which the screen shows once. */
    private val _loadedRange = Channel<DoNotDisturbRange>(Channel.CONFLATED)
    val loadedRange: Flow<DoNotDisturbRange> = _loadedRange.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits the message to show once the range was saved or deleted, and the screen closes. */
    private val _done = Channel<String>(Channel.CONFLATED)
    val done: Flow<String> = _done.receiveAsFlow()

    private var isLoading = false

    // A reconnection came while a load was running, which may fail because of the disconnection.
    private var isLoadPending = false

    init {
        // After process death, the pickers restore what the user picked, which the server value
        // would overwrite.
        if (_state.value.isSet == null) {
            viewModelScope.launch {
                var isLoggedIn = false
                // A load that failed, for example while offline, is tried again once connected.
                ChatSession.connections().collect {
                    isLoggedIn = true
                    if (_state.value.isSet == null) load()
                }
                if (!isLoggedIn) _toasts.trySend(getString(CommonR.string.user_id_info_error))
            }
        }
    }

    private fun load() {
        if (isLoading) {
            isLoadPending = true
            return
        }
        isLoading = true
        DoNotDisturb.get { range, e ->
            if (e != null) {
                onLoadFailed(e)
                return@get
            }
            isLoading = false
            isLoadPending = false
            if (range != null) _loadedRange.trySend(range)
            setIsSet(range != null)
        }
    }

    private fun onLoadFailed(e: SendbirdException) {
        isLoading = false
        if (isLoadPending) {
            isLoadPending = false
            load()
            return
        }
        _toasts.trySend("${e.message}")
    }

    /** Turns Do Not Disturb on every day from [fromMinutes] to [toMinutes], which are minutes of the day. */
    fun save(fromMinutes: Int, toMinutes: Int) = change(R.string.dnd_set_msg) { onResult ->
        DoNotDisturb.set(DoNotDisturbRange(fromMinutes, toMinutes), onResult)
    }

    fun delete() = change(R.string.dnd_deleted_msg) { onResult ->
        DoNotDisturb.set(null, onResult)
    }

    private fun change(@StringRes successMessage: Int, action: (onResult: (SendbirdException?) -> Unit) -> Unit) {
        if (_state.value.isSet == null || _state.value.isBusy) return
        _state.update { it.copy(isBusy = true) }
        action { e ->
            _state.update { it.copy(isBusy = false) }
            if (e != null) {
                _toasts.trySend("${e.message}")
                return@action
            }
            _done.trySend(getString(successMessage))
        }
    }

    private fun setIsSet(isSet: Boolean) {
        savedStateHandle[KEY_IS_SET] = isSet
        _state.update { it.copy(isSet = isSet) }
    }

    private companion object {
        const val KEY_IS_SET = "is_set"
    }
}
