package com.sendbird.chat.sample.groupchannel.polls.compose

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sendbird.chat.compose.ui.components.ActionListDialog
import com.sendbird.chat.compose.ui.components.DialogAction
import java.text.DateFormat
import java.util.Date
import com.sendbird.chat.compose.R as CommonR

/**
 * Members vote with a tap on an option. The creator of an open poll can close it, and delete an
 * option with a long press.
 */
@Composable
fun PollCard(
    poll: PollSnapshot,
    onVote: (optionId: Long) -> Unit,
    onAddOption: (text: String) -> Unit,
    onDeleteOption: (optionId: Long) -> Unit,
    onClose: () -> Unit,
) {
    var isAddingOption by rememberSaveable { mutableStateOf(false) }
    var deleteTargetId by rememberSaveable { mutableStateOf<Long?>(null) }
    OutlinedCard(Modifier.padding(top = 4.dp).width(260.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(poll.title, style = MaterialTheme.typography.titleSmall)
            PollStatusText(poll)
            poll.options.forEach { option ->
                PollOptionRow(
                    option = option,
                    enabled = poll.isOpen,
                    onClick = { onVote(option.id) },
                    onLongClick = if (poll.isOpen && poll.isMine) ({ deleteTargetId = option.id }) else null,
                )
            }
            if (poll.isOpen) {
                Row {
                    if (poll.allowUserSuggestion) {
                        TextButton(onClick = { isAddingOption = true }) { Text(stringResource(R.string.add_option)) }
                    }
                    if (poll.isMine) {
                        TextButton(onClick = onClose) { Text(stringResource(R.string.close_poll)) }
                    }
                }
            }
        }
    }

    if (isAddingOption) {
        AddOptionDialog(
            onDismiss = { isAddingOption = false },
            onAdd = { text ->
                isAddingOption = false
                onAddOption(text)
            },
        )
    }
    poll.options.firstOrNull { it.id == deleteTargetId }?.let { option ->
        ActionListDialog(
            title = option.text,
            actions = listOf(DialogAction(stringResource(R.string.delete_option)) { onDeleteOption(option.id) }),
            onDismiss = { deleteTargetId = null },
        )
    }
}

@Composable
private fun PollStatusText(poll: PollSnapshot) {
    val text = when {
        !poll.isOpen -> stringResource(R.string.poll_closed)
        poll.closeAt > 0 -> {
            val closeAt = remember(poll.closeAt) {
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(poll.closeAt * 1_000))
            }
            stringResource(R.string.poll_closes_at, closeAt)
        }
        poll.allowMultipleVotes -> stringResource(R.string.poll_multiple_votes)
        else -> null
    } ?: return
    Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun PollOptionRow(option: PollOptionSnapshot, enabled: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.small,
        color = if (option.isVoted) colors.primaryContainer else colors.surfaceContainerHigh,
        contentColor = if (option.isVoted) colors.onPrimaryContainer else colors.onSurface,
        modifier = Modifier
            .fillMaxWidth()
            .semantics { selected = option.isVoted }
            .combinedClickable(
                enabled = enabled,
                onClick = onClick,
                onLongClick = onLongClick,
                onLongClickLabel = onLongClick?.let { stringResource(R.string.delete_option) },
            ),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                option.text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (option.isVoted) FontWeight.Bold else null,
                modifier = Modifier.weight(1f),
            )
            Text(
                pluralStringResource(R.plurals.votes, option.voteCount.toInt(), option.voteCount),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun AddOptionDialog(onDismiss: () -> Unit, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_option)) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = true) },
        confirmButton = {
            TextButton(onClick = { onAdd(text.trim()) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.cancel)) } },
    )
}
