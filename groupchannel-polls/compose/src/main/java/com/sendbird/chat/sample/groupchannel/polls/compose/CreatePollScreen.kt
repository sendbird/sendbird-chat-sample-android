package com.sendbird.chat.sample.groupchannel.polls.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.channel.MessageResult
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.sendUserMessageFlow
import com.sendbird.android.ktx.extension.poll.awaitCreate
import com.sendbird.android.params.PollCreateParams
import com.sendbird.android.params.UserMessageCreateParams
import com.sendbird.android.poll.Poll
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.CollectEvents
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date
import com.sendbird.chat.compose.R as CommonR

data class CreatePollUiState(
    val title: String = "",
    val options: List<String> = listOf("", ""),
    val allowMultipleVotes: Boolean = false,
    val allowUserSuggestion: Boolean = false,
    /** Local time in epoch milliseconds, or null for a poll without an end time. */
    val closeAt: Long? = null,
    val isCreating: Boolean = false,
) {
    val canCreate: Boolean get() = !isCreating && title.isNotBlank() && options.any { it.isNotBlank() }
}

sealed interface CreatePollEvent {
    data class ShowMessage(val text: String) : CreatePollEvent
    data object Created : CreatePollEvent
}

/** Creates the poll, then sends it in a text message with the poll's ID. */
class CreatePollViewModel(private val channelUrl: String) : ViewModel() {

    private val _state = MutableStateFlow(CreatePollUiState())
    val state: StateFlow<CreatePollUiState> = _state.asStateFlow()

    private val _events = Channel<CreatePollEvent>(Channel.BUFFERED)
    val events: Flow<CreatePollEvent> = _events.receiveAsFlow()

    fun setTitle(title: String) = _state.update { it.copy(title = title) }

    fun setOption(index: Int, text: String) = _state.update { state ->
        state.copy(options = state.options.mapIndexed { i, option -> if (i == index) text else option })
    }

    fun addOption() = _state.update { it.copy(options = it.options + "") }

    fun removeOption(index: Int) = _state.update { state ->
        state.copy(options = state.options.filterIndexed { i, _ -> i != index })
    }

    fun setAllowMultipleVotes(allow: Boolean) = _state.update { it.copy(allowMultipleVotes = allow) }

    fun setAllowUserSuggestion(allow: Boolean) = _state.update { it.copy(allowUserSuggestion = allow) }

    fun setCloseAt(closeAt: Long?) = _state.update { it.copy(closeAt = closeAt) }

    fun create(closeTimeInPast: String) {
        val state = _state.value
        if (!state.canCreate) return
        val closeAtMillis = state.closeAt
        if (closeAtMillis != null && closeAtMillis <= System.currentTimeMillis()) {
            _events.trySend(CreatePollEvent.ShowMessage(closeTimeInPast))
            return
        }
        _state.update { it.copy(isCreating = true) }
        viewModelScope.launch {
            runCatchingCancellable {
                val channel = GroupChannel.awaitGetChannel(channelUrl)
                val poll = Poll.awaitCreate(
                    PollCreateParams(state.title.trim(), state.options.map { it.trim() }.filter { it.isNotEmpty() }).apply {
                        allowMultipleVotes = state.allowMultipleVotes
                        allowUserSuggestion = state.allowUserSuggestion
                        // The server takes seconds.
                        if (closeAtMillis != null) closeAt = closeAtMillis / 1_000
                    },
                )
                val params = UserMessageCreateParams(poll.title).apply { pollId = poll.id }
                val result = channel.sendUserMessageFlow(params).first { it !is MessageResult.Pending }
                if (result is MessageResult.Failure) throw result.e
            }.onSuccess {
                _events.trySend(CreatePollEvent.Created)
            }.onFailure { e ->
                _state.update { it.copy(isCreating = false) }
                _events.trySend(CreatePollEvent.ShowMessage(e.toUserMessage()))
            }
        }
    }
}

@Composable
fun CreatePollScreen(viewModel: CreatePollViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var isPickingCloseTime by rememberSaveable { mutableStateOf(false) }
    CollectEvents(viewModel.events) { event ->
        when (event) {
            is CreatePollEvent.ShowMessage -> launch { snackbarHostState.showSnackbar(event.text) }
            CreatePollEvent.Created -> onBack()
        }
    }
    val closeTimeInPast = stringResource(R.string.close_time_in_past)
    Scaffold(
        topBar = {
            BackTopAppBar(stringResource(R.string.create_poll), onBack) {
                TextButton(onClick = { viewModel.create(closeTimeInPast) }, enabled = state.canCreate) {
                    Text(stringResource(R.string.create))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = viewModel::setTitle,
                label = { Text(stringResource(R.string.poll_title)) },
                modifier = Modifier.fillMaxWidth(),
            )
            state.options.forEachIndexed { index, option ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = option,
                        onValueChange = { viewModel.setOption(index, it) },
                        label = { Text(stringResource(R.string.option_number, index + 1)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    if (state.options.size > 1) {
                        IconButton(onClick = { viewModel.removeOption(index) }) {
                            Icon(painterResource(CommonR.drawable.ic_close), contentDescription = stringResource(R.string.remove_option))
                        }
                    }
                }
            }
            TextButton(onClick = viewModel::addOption) { Text(stringResource(R.string.add_option)) }
            CheckboxRow(stringResource(R.string.allow_multiple_votes), state.allowMultipleVotes, viewModel::setAllowMultipleVotes)
            CheckboxRow(stringResource(R.string.allow_user_suggestion), state.allowUserSuggestion, viewModel::setAllowUserSuggestion)
            CloseTimeRow(
                closeAt = state.closeAt,
                onPick = { isPickingCloseTime = true },
                onClear = { viewModel.setCloseAt(null) },
            )
        }
    }
    if (isPickingCloseTime) {
        DateTimePickerDialog(
            onDismiss = { isPickingCloseTime = false },
            onPicked = { time ->
                isPickingCloseTime = false
                viewModel.setCloseAt(time)
            },
        )
    }
}

@Composable
private fun CheckboxRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Checkbox)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun CloseTimeRow(closeAt: Long?, onPick: () -> Unit, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        val text = if (closeAt == null) {
            stringResource(R.string.no_close_time)
        } else {
            val time = remember(closeAt) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(closeAt)) }
            stringResource(R.string.poll_closes_at, time)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (closeAt == null) {
            TextButton(onClick = onPick) { Text(stringResource(R.string.set_close_time)) }
        } else {
            TextButton(onClick = onClear) { Text(stringResource(R.string.clear_close_time)) }
        }
    }
}
