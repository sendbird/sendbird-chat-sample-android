package com.sendbird.chat.sample.groupchannel.dndsnooze.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitGetSnoozePeriod
import com.sendbird.android.ktx.extension.awaitSetSnoozePeriod
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.Calendar
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SnoozeUiState(
    val isLoading: Boolean = true,
    /** The end of the current snooze period, or null when the user is not snoozing. */
    val snoozedUntil: Long? = null,
    val error: String? = null,
)

/** The snooze period is kept on the server for the current user, so it applies to all their devices. */
class SnoozeViewModel : ViewModel() {

    private val _state = MutableStateFlow(SnoozeUiState())
    val state: StateFlow<SnoozeUiState> = _state.asStateFlow()

    fun load() = reload()

    /** Snoozes from now until the next time the clock shows [minutesOfDay], today or tomorrow. */
    fun snoozeUntil(minutesOfDay: Int) = reload {
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(Calendar.MINUTE, minutesOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        SendbirdChat.awaitSetSnoozePeriod(true, now, end)
    }

    /** The SDK takes a period also when snoozing is turned off. */
    fun stop() = reload {
        val now = System.currentTimeMillis()
        SendbirdChat.awaitSetSnoozePeriod(false, now, now + 1)
    }

    /** Runs [change], if any, then reads the snooze period from the server. */
    private fun reload(change: (suspend () -> Unit)? = null) {
        _state.update { it.copy(isLoading = true, error = null) }
        viewModelScope.launch {
            runCatchingCancellable {
                change?.invoke()
                SendbirdChat.awaitGetSnoozePeriod()
            }
                .onSuccess { result ->
                    val until = result.endTs.takeIf { result.isSnoozeOn && it > System.currentTimeMillis() }
                    _state.update { it.copy(isLoading = false, snoozedUntil = until) }
                }
                .onFailure { e -> _state.update { it.copy(isLoading = false, error = e.toUserMessage()) } }
        }
    }
}
