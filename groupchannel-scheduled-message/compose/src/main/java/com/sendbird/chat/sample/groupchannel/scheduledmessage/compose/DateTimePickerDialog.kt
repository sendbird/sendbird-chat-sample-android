package com.sendbird.chat.sample.groupchannel.scheduledmessage.compose

import android.text.format.DateFormat
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import java.util.Calendar
import java.util.TimeZone
import com.sendbird.chat.compose.R as CommonR

/** Asks for a date from today on, then for a time. [onPicked] gets the local date and time in epoch milliseconds. */
@Composable
fun DateTimePickerDialog(onDismiss: () -> Unit, onPicked: (Long) -> Unit) {
    var pickedDate by rememberSaveable { mutableStateOf<Long?>(null) }
    val date = pickedDate
    if (date == null) {
        val today = remember { todayAsUtcMidnight() }
        val dateState = rememberDatePickerState(
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= today
            },
        )
        DatePickerDialog(
            onDismissRequest = onDismiss,
            confirmButton = {
                TextButton(onClick = { pickedDate = dateState.selectedDateMillis }, enabled = dateState.selectedDateMillis != null) {
                    Text(stringResource(CommonR.string.ok))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.cancel)) } },
        ) {
            DatePicker(state = dateState)
        }
    } else {
        val timeState = rememberTimePickerState(is24Hour = DateFormat.is24HourFormat(LocalContext.current))
        TimePickerDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(CommonR.string.select_time)) },
            confirmButton = {
                TextButton(onClick = { onPicked(localDateTime(date, timeState.hour, timeState.minute)) }) {
                    Text(stringResource(CommonR.string.ok))
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.cancel)) } },
        ) {
            TimePicker(state = timeState)
        }
    }
}

/** DatePicker works with dates at midnight UTC, whatever the time zone of the device. */
private fun todayAsUtcMidnight(): Long {
    val now = Calendar.getInstance()
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}

private fun localDateTime(utcMidnight: Long, hour: Int, minute: Int): Long {
    val date = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMidnight }
    return Calendar.getInstance().apply {
        clear()
        set(date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH), hour, minute)
    }.timeInMillis
}
