package com.sendbird.chat.sample.groupchannel.polls.ui.groupchannel.polls

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.params.PollCreateParams
import com.sendbird.android.poll.Poll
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
import kotlinx.coroutines.isActive
import java.util.Calendar
import java.util.TimeZone

data class CreatePollUiState(
    /** In milliseconds, or null when the poll stays open until it is closed. */
    val closeAt: Long? = null,
    /** Stays true once the poll is created, because the screen then closes. */
    val isCreating: Boolean = false,
)

/** @property title The title of the poll, which the message that carries it shows too. */
data class CreatedPoll(val pollId: Long, val title: String)

/**
 * Creates a poll. The chat screen then sends it in a message, so that a failed message shows and
 * can be resent there like any other.
 *
 * The option texts and the closing time are kept across process death. The title and the check
 * boxes are kept by their views.
 */
class CreatePollViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(CreatePollUiState(closeAt = savedStateHandle[KEY_CLOSE_AT]))
    val state: StateFlow<CreatePollUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    private val _created = Channel<CreatedPoll>(Channel.CONFLATED)
    val created: Flow<CreatedPoll> = _created.receiveAsFlow()

    var optionTexts: List<String>
        get() = savedStateHandle.get<ArrayList<String>>(KEY_OPTIONS) ?: listOf("", "")
        private set(value) {
            savedStateHandle[KEY_OPTIONS] = ArrayList(value)
        }

    fun setOptionText(index: Int, text: String) {
        optionTexts = optionTexts.toMutableList().apply { if (index in indices) set(index, text) }
    }

    fun addOption() {
        optionTexts = optionTexts + ""
    }

    /** Kept until a time is picked for the date. */
    fun onDatePicked(utcMidnight: Long) {
        savedStateHandle[KEY_PICKED_DATE] = utcMidnight
    }

    fun onTimePicked(hour: Int, minute: Int) {
        val date: Long = savedStateHandle[KEY_PICKED_DATE] ?: return
        // The date picker reports the day as midnight in UTC.
        val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = date }
        val closeAt = Calendar.getInstance().apply {
            clear()
            set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), hour, minute)
        }.timeInMillis
        setCloseAt(closeAt)
    }

    fun clearCloseAt() = setCloseAt(null)

    private fun setCloseAt(closeAt: Long?) {
        savedStateHandle[KEY_CLOSE_AT] = closeAt
        _state.update { it.copy(closeAt = closeAt) }
    }

    fun create(title: String, allowUserSuggestion: Boolean, allowMultipleVotes: Boolean) {
        if (_state.value.isCreating) return
        val options = optionTexts.map { it.trim() }.filter { it.isNotEmpty() }
        val closeAt = _state.value.closeAt
        val error = when {
            title.isBlank() -> R.string.enter_poll_title_msg
            options.isEmpty() -> R.string.enter_poll_option_msg
            // The server refuses a closing time in the past.
            closeAt != null && closeAt <= System.currentTimeMillis() -> R.string.poll_close_time_passed_msg
            else -> null
        }
        if (error != null) {
            _toasts.trySend(getString(error))
            return
        }

        _state.update { it.copy(isCreating = true) }
        val params = PollCreateParams(
            title = title.trim(),
            optionTexts = options,
            allowUserSuggestion = allowUserSuggestion,
            allowMultipleVotes = allowMultipleVotes,
        ).apply {
            // In seconds.
            if (closeAt != null) this.closeAt = closeAt / 1_000
        }
        ChatSession.runWhenLoggedIn { loggedIn ->
            if (!viewModelScope.isActive) return@runWhenLoggedIn
            if (!loggedIn) {
                _state.update { it.copy(isCreating = false) }
                _toasts.trySend(getString(CommonR.string.user_id_info_error))
                return@runWhenLoggedIn
            }
            Poll.create(params) { poll, e ->
                if (e != null || poll == null) {
                    _state.update { it.copy(isCreating = false) }
                    _toasts.trySend("${e?.message}")
                    return@create
                }
                _created.trySend(CreatedPoll(poll.id, poll.title))
            }
        }
    }

    private companion object {
        const val KEY_OPTIONS = "options"
        const val KEY_CLOSE_AT = "close_at"
        const val KEY_PICKED_DATE = "picked_date"
    }
}
