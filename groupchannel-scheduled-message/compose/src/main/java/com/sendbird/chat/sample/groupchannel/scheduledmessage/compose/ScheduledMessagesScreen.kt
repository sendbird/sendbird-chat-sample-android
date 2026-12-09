package com.sendbird.chat.sample.groupchannel.scheduledmessage.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.sendbird.chat.compose.ui.chat.rememberAttachmentPickers
import com.sendbird.chat.compose.ui.components.ActionListDialog
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.DialogAction
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import com.sendbird.chat.compose.R as CommonR
import com.sendbird.chat.compose.ui.components.rememberImageModel

@Composable
fun ScheduledMessagesScreen(viewModel: ScheduledMessagesViewModel, onBack: () -> Unit) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messagesToShow, snackbarHostState)
    var actionTargetId by rememberSaveable { mutableStateOf<Long?>(null) }
    var isPickingCustomTime by rememberSaveable { mutableStateOf(false) }
    val pickers = rememberAttachmentPickers(viewModel::onFilePicked)
    val hasText by remember { derivedStateOf { viewModel.input.text.isNotBlank() } }

    Scaffold(
        topBar = { BackTopAppBar(stringResource(R.string.scheduled_messages), onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.union(WindowInsets.ime),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
            if (state.isWorking) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.weight(1f)) {
                PagedList(state = messages, onLoadMore = viewModel::loadMore, key = { it.scheduledMessageId }) { row ->
                    ScheduledRowItem(row, onClick = { actionTargetId = row.scheduledMessageId })
                }
            }
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = pickers.pickFile) {
                        Icon(painterResource(CommonR.drawable.ic_add_circle_outline), contentDescription = stringResource(R.string.schedule_file))
                    }
                    TextField(
                        state = viewModel.input,
                        placeholder = { Text(stringResource(R.string.scheduled_message_placeholder)) },
                        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = viewModel::onScheduleText, enabled = hasText) {
                        Icon(painterResource(R.drawable.ic_schedule), contentDescription = stringResource(R.string.schedule_message))
                    }
                }
            }
        }
    }

    messages.items.firstOrNull { it.scheduledMessageId == actionTargetId }?.let { row ->
        ActionListDialog(
            title = row.text,
            actions = listOf(
                DialogAction(stringResource(R.string.send_now)) { viewModel.onSendNow(row) },
                DialogAction(stringResource(R.string.reschedule)) { viewModel.onReschedule(row) },
                DialogAction(stringResource(R.string.cancel_scheduled_message)) { viewModel.onCancelMessage(row) },
            ),
            onDismiss = { actionTargetId = null },
        )
    }

    if (state.timeRequest != null) {
        val tooSoon = stringResource(R.string.scheduled_time_too_soon)
        if (isPickingCustomTime) {
            DateTimePickerDialog(
                onDismiss = { isPickingCustomTime = false },
                onPicked = { time ->
                    isPickingCustomTime = false
                    viewModel.onTimeChosen(time, tooSoon)
                },
            )
        } else {
            TimeChoiceDialog(
                onChoose = { time -> viewModel.onTimeChosen(time, tooSoon) },
                onPickCustom = { isPickingCustomTime = true },
                onDismiss = viewModel::onCancelTimeRequest,
            )
        }
    }
}

@Composable
private fun ScheduledRowItem(row: ScheduledRow, onClick: () -> Unit) {
    val time = remember(row.scheduledAt) { formatDateTime(row.scheduledAt) }
    ListItem(
        onClick = onClick,
        supportingContent = { Text(stringResource(R.string.sends_at, time)) },
        trailingContent = row.imageUrl?.let { url ->
            {
                AsyncImage(
                    model = rememberImageModel(url, row.imageCacheKey),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                )
            }
        },
    ) {
        Text(row.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** The same quick choices as the views app: tomorrow or next Monday at 9:00, or any date and time. */
@Composable
private fun TimeChoiceDialog(onChoose: (Long) -> Unit, onPickCustom: () -> Unit, onDismiss: () -> Unit) {
    val choices = remember { listOf(tomorrowAtNine(), nextMondayAtNine()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.send_at)) },
        text = {
            Column {
                choices.forEach { time ->
                    TextButton(onClick = { onChoose(time) }, modifier = Modifier.fillMaxWidth()) {
                        Text(remember(time) { formatDateTime(time) }, modifier = Modifier.fillMaxWidth())
                    }
                }
                TextButton(onClick = onPickCustom, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.pick_date_and_time), modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.cancel)) } },
    )
}

private fun formatDateTime(epochMillis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.FULL, DateFormat.SHORT).format(Date(epochMillis))

private fun tomorrowAtNine(): Long = atNine { add(Calendar.DATE, 1) }

private fun nextMondayAtNine(): Long = atNine {
    add(Calendar.DATE, 1)
    while (get(Calendar.DAY_OF_WEEK) != Calendar.MONDAY) add(Calendar.DATE, 1)
}

private fun atNine(moveDay: Calendar.() -> Unit): Long = Calendar.getInstance().apply {
    moveDay()
    set(Calendar.HOUR_OF_DAY, 9)
    set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0)
    set(Calendar.MILLISECOND, 0)
}.timeInMillis
