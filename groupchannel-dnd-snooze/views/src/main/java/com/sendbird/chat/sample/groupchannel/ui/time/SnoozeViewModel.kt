package com.sendbird.chat.sample.groupchannel.ui.time

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.exception.SendbirdException
import com.sendbird.chat.module.R as CommonR
import com.sendbird.chat.module.utils.ChatSession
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
import java.util.Calendar

data class SnoozeUiState(
    /** Whether the user is snoozing now. Null until it is loaded. */
    val isSet: Boolean? = null,
    /** Starting or stopping the snooze. */
    val isBusy: Boolean = false,
)

/**
 * The current user's snooze period, a one-time period without push notifications, which the server
 * keeps for all the user's devices.
 */
class SnoozeViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(SnoozeUiState(isSet = savedStateHandle[KEY_IS_SET]))
    val state: StateFlow<SnoozeUiState> = _state.asStateFlow()

    /** The end of the loaded snooze period, which the screen shows once. */
    private val _loadedEnd = Channel<Long>(Channel.CONFLATED)
    val loadedEnd: Flow<Long> = _loadedEnd.receiveAsFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    /** Emits the message to show once the snooze was started or stopped, and the screen closes. */
    private val _done = Channel<String>(Channel.CONFLATED)
    val done: Flow<String> = _done.receiveAsFlow()

    private var isLoading = false

    // A reconnection came while a load was running, which may fail because of the disconnection.
    private var isLoadPending = false

    init {
        // After process death, the picker restores what the user picked, which the server value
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
        SendbirdChat.getSnoozePeriod { isSnoozeOn, _, endTs, e ->
            if (e != null) {
                onLoadFailed(e)
                return@getSnoozePeriod
            }
            isLoading = false
            isLoadPending = false
            // The server keeps a period that has ended turned on.
            val isSnoozing = isSnoozeOn && endTs > System.currentTimeMillis()
            if (isSnoozing) _loadedEnd.trySend(endTs)
            savedStateHandle[KEY_IS_SET] = isSnoozing
            _state.update { it.copy(isSet = isSnoozing) }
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

    /** Snoozes from now until the next time the clock shows [hour]:[minute], today or tomorrow. */
    fun snoozeUntil(hour: Int, minute: Int) = change(R.string.snooze_set_msg) { onResult ->
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            // The SDK refuses an end before the start.
            if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        SendbirdChat.setSnoozePeriod(true, now, end) { onResult(it) }
    }

    /** The SDK takes a period also when snoozing is turned off. */
    fun stop() = change(R.string.snooze_stopped_msg) { onResult ->
        val now = System.currentTimeMillis()
        SendbirdChat.setSnoozePeriod(false, now, now + 1) { onResult(it) }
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

    private companion object {
        const val KEY_IS_SET = "is_set"
    }
}
