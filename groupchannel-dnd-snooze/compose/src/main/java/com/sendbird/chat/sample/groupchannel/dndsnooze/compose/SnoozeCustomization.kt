package com.sendbird.chat.sample.groupchannel.dndsnooze.compose

import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator

/** Adds a snooze button to the top bar of the main screen. */
class SnoozeCustomization : SampleCustomization() {

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        var showDialog by rememberSaveable { mutableStateOf(false) }
        TextButton(onClick = { showDialog = true }) { Text(stringResource(R.string.snooze)) }
        if (showDialog) SnoozeDialog(onDismiss = { showDialog = false })
    }
}

@Composable
private fun SnoozeDialog(onDismiss: () -> Unit) {
    // Scoped to the main screen, so the state survives a configuration change.
    val viewModel = viewModel { SnoozeViewModel() }
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Read each time the dialog opens, because another device of the user can change it.
    LaunchedEffect(viewModel) { viewModel.load() }
    var pickingTime by rememberSaveable { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snooze)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val snoozedUntil = state.snoozedUntil
                when {
                    state.isLoading -> CircularProgressIndicator()
                    snoozedUntil != null -> Text(stringResource(R.string.snoozed_until, snoozeEndText(snoozedUntil)))
                    else -> Text(stringResource(R.string.not_snoozed))
                }
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = { pickingTime = true }, enabled = !state.isLoading) {
                Text(stringResource(R.string.snooze_until))
            }
        },
        dismissButton = {
            if (state.snoozedUntil != null) {
                TextButton(onClick = viewModel::stop, enabled = !state.isLoading) { Text(stringResource(R.string.stop_snoozing)) }
            }
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )

    if (pickingTime) {
        SnoozeTimePickerDialog(
            onDismiss = { pickingTime = false },
            onConfirm = { minutes ->
                pickingTime = false
                viewModel.snoozeUntil(minutes)
            },
        )
    }
}

@Composable
private fun SnoozeTimePickerDialog(onDismiss: () -> Unit, onConfirm: (minutesOfDay: Int) -> Unit) {
    val context = LocalContext.current
    val pickerState = rememberTimePickerState(is24Hour = DateFormat.is24HourFormat(context))
    TimePickerDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.snooze_until)) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour * 60 + pickerState.minute) }) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        TimePicker(state = pickerState)
    }
}

@Composable
private fun snoozeEndText(epochMillis: Long): String {
    val context = LocalContext.current
    return remember(context, epochMillis) {
        DateUtils.formatDateTime(context, epochMillis, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME)
    }
}
