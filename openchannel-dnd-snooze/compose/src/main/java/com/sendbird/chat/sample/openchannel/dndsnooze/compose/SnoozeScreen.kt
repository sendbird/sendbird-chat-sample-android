package com.sendbird.chat.sample.openchannel.dndsnooze.compose

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitGetSnoozePeriod
import com.sendbird.android.ktx.extension.awaitSetSnoozePeriod
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.LoadError
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.Calendar
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object SnoozeRoute

data class SnoozeUiState(
    val isLoading: Boolean = true,
    val loadError: String? = null,
    val isUpdating: Boolean = false,
    /** The end of the current snooze period, or null when push notifications are not snoozed. */
    val snoozedUntil: Long? = null,
)

class SnoozeViewModel : ViewModel() {

    private val _state = MutableStateFlow(SnoozeUiState())
    val state: StateFlow<SnoozeUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** The period last read from or written to the server. */
    private var period: Pair<Long, Long>? = null

    init {
        load()
    }

    fun load() {
        _state.update { it.copy(isLoading = true, loadError = null) }
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitGetSnoozePeriod() }
                .onSuccess { result ->
                    period = result.startTs to result.endTs
                    val until = result.endTs.takeIf { result.isSnoozeOn && it > System.currentTimeMillis() }
                    _state.update { it.copy(isLoading = false, snoozedUntil = until) }
                }
                .onFailure { e -> _state.update { it.copy(isLoading = false, loadError = e.toUserMessage()) } }
        }
    }

    /** Snoozes from now until the next time the clock shows [hour]:[minute], today or tomorrow. */
    fun snoozeUntil(hour: Int, minute: Int) {
        val now = System.currentTimeMillis()
        val end = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now) add(Calendar.DAY_OF_MONTH, 1)
        }.timeInMillis
        update(snoozeOn = true, start = now, end = end)
    }

    fun stopSnoozing() {
        val now = System.currentTimeMillis()
        // Turning snooze off still sends a period, so the last one is sent back unchanged.
        val (start, end) = period ?: (now to now)
        update(snoozeOn = false, start = start, end = end)
    }

    private fun update(snoozeOn: Boolean, start: Long, end: Long) {
        if (_state.value.isUpdating) return
        _state.update { it.copy(isUpdating = true) }
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitSetSnoozePeriod(snoozeOn, start, end) }
                .onSuccess {
                    period = start to end
                    _state.update { it.copy(isUpdating = false, snoozedUntil = end.takeIf { snoozeOn }) }
                }
                .onFailure { e ->
                    _state.update { it.copy(isUpdating = false) }
                    _messages.send(e.toUserMessage())
                }
        }
    }
}

@Composable
fun SnoozeScreen(viewModel: SnoozeViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    var isPickingTime by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = { BackTopAppBar(title = stringResource(R.string.snooze), onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        val modifier = Modifier
            .fillMaxSize()
            .padding(padding)
        when {
            state.isLoading -> FullScreenLoading(modifier)
            state.loadError != null -> LoadError(state.loadError.orEmpty(), onRetry = viewModel::load, modifier = modifier)
            else -> Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.snooze_description), style = MaterialTheme.typography.bodyMedium)
                val until = state.snoozedUntil
                Text(
                    if (until == null) stringResource(R.string.snooze_off) else stringResource(R.string.snoozed_until, rememberDateTimeText(until)),
                    style = MaterialTheme.typography.titleMedium,
                )
                Button(
                    onClick = { isPickingTime = true },
                    enabled = !state.isUpdating,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.snooze_until))
                }
                if (until != null) {
                    OutlinedButton(
                        onClick = viewModel::stopSnoozing,
                        enabled = !state.isUpdating,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.stop_snoozing))
                    }
                }
            }
        }
    }

    if (isPickingTime) {
        SnoozeTimePickerDialog(
            onDismiss = { isPickingTime = false },
            onConfirm = { hour, minute ->
                isPickingTime = false
                viewModel.snoozeUntil(hour, minute)
            },
        )
    }
}

@Composable
private fun rememberDateTimeText(epochMillis: Long): String {
    val context = LocalContext.current
    return remember(context, epochMillis) {
        DateUtils.formatDateTime(context, epochMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
    }
}

@Composable
private fun SnoozeTimePickerDialog(onDismiss: () -> Unit, onConfirm: (hour: Int, minute: Int) -> Unit) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(is24Hour = DateFormat.is24HourFormat(context))
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snooze_until)) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text(stringResource(android.R.string.ok))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
        },
    ) {
        TimePicker(state = pickerState)
    }
}
