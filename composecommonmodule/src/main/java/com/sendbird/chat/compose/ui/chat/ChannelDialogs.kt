package com.sendbird.chat.compose.ui.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import com.sendbird.chat.compose.R

/** A dialog that the menu of a chat opens to change its channel. */
internal enum class ChannelDialog { Rename, Delete }

/** The menu items that open the [ChannelDialog]s the current user may use. */
@Composable
internal fun ChannelMenuItems(canRename: Boolean, canDelete: Boolean, onOpen: (ChannelDialog) -> Unit) {
    if (canRename) {
        DropdownMenuItem(text = { Text(stringResource(R.string.rename_channel)) }, onClick = { onOpen(ChannelDialog.Rename) })
    }
    if (canDelete) {
        DropdownMenuItem(text = { Text(stringResource(R.string.delete_channel)) }, onClick = { onOpen(ChannelDialog.Delete) })
    }
}

/**
 * Shows [dialog]: a text field for the new name of the channel, or a confirmation to delete it.
 * [channelName] is the name the channel has, and [title] the one the chat shows for it.
 */
@Composable
internal fun ChannelDialogs(
    dialog: ChannelDialog?,
    channelName: String,
    title: String,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        ChannelDialog.Rename -> RenameChannelDialog(
            currentName = channelName,
            onRename = { name ->
                onDismiss()
                onRename(name)
            },
            onDismiss = onDismiss,
        )
        ChannelDialog.Delete -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.delete_channel)) },
            text = { Text(stringResource(R.string.delete_channel_confirm, title)) },
            confirmButton = {
                TextButton(onClick = {
                    onDismiss()
                    onDelete()
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
        null -> Unit
    }
}

@Composable
private fun RenameChannelDialog(currentName: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    val name = rememberTextFieldState(currentName)
    val newName = name.text.toString().trim()
    val canSave = newName.isNotEmpty() && newName != currentName
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_channel)) },
        text = {
            OutlinedTextField(
                state = name,
                label = { Text(stringResource(R.string.channel_name_label)) },
                lineLimits = TextFieldLineLimits.SingleLine,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                onKeyboardAction = { if (canSave) onRename(newName) },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(newName) }, enabled = canSave) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
