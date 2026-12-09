package com.sendbird.chat.sample.groupchannel.updateoperator.compose

import android.content.Context
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.handler.GroupChannelHandler
import com.sendbird.android.ktx.extension.channel.awaitDeleteMessage
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitRefresh
import com.sendbird.android.ktx.extension.channel.awaitUpdateUserMessage
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.R as CommonR
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/** A text message of another user that the operator chose to edit. */
data class EditRequest(val channelUrl: String, val messageId: Long, val text: String)

/**
 * Operators can edit and delete the messages of every member, not only their own. The shared app
 * already edits and deletes the user's own messages. This sample adds the same actions for the
 * messages of others while the user is an operator of the channel.
 *
 * @param context the application context, for the labels of the message actions.
 */
class UpdateMessageOperatorCustomization(private val context: Context) : SampleCustomization() {

    /** Read while the message list is built off the main thread. */
    private val operatorChannelUrls: MutableSet<String> = ConcurrentHashMap.newKeySet()

    override fun onSignedOut() {
        operatorChannelUrls.clear()
    }

    /** From a message action to the edit dialog of the chat on the screen. */
    private val editRequests = MutableSharedFlow<EditRequest>(extraBufferCapacity = 1)

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // The creator becomes the first operator, so that someone in the new channel can edit any message.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        if (hasOperatorActions(item, message.channelUrl)) item.copy(hasExtraActions = true) else item

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!hasOperatorActions(item, chat.channelUrl)) return emptyList()
        return buildList {
            if (item.kind == MessageItem.Kind.Text) {
                add(CustomAction(context.getString(R.string.edit_as_operator)) {
                    editRequests.tryEmit(EditRequest(chat.channelUrl, item.messageId, item.text))
                })
            }
            add(CustomAction(context.getString(R.string.delete_as_operator)) { deleteMessage(item, chat) })
        }
    }

    /**
     * Follows the role of the current user in the chat. The operator events of the time offline
     * are not sent again, so the role is read again after a reconnection.
     */
    override suspend fun onChatOpened(chat: ChatHandle) {
        merge(operatorUpdates(chat.channelUrl), reconnections()).onStart { emit(Unit) }.collect {
            val channel = runCatchingCancellable {
                GroupChannel.awaitGetChannel(chat.channelUrl).also { it.awaitRefresh() }
            }.getOrNull() ?: return@collect
            val changed = if (channel.myRole == Role.OPERATOR) {
                operatorChannelUrls.add(chat.channelUrl)
            } else {
                operatorChannelUrls.remove(chat.channelUrl)
            }
            if (changed) chat.refresh()
        }
    }

    /** Shows the edit dialog of the operator actions. */
    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        var editing by rememberSaveable(stateSaver = EditRequestSaver) { mutableStateOf<EditRequest?>(null) }
        LaunchedEffect(chat.channelUrl) {
            editRequests.collect { if (it.channelUrl == chat.channelUrl) editing = it }
        }
        editing?.let { request ->
            EditMessageDialog(
                request = request,
                onSave = { text ->
                    editing = null
                    updateMessage(request, text, chat)
                },
                onDismiss = { editing = null },
            )
        }
    }

    private fun hasOperatorActions(item: MessageItem, channelUrl: String) =
        !item.isMine && item.isSent && item.kind != MessageItem.Kind.Admin && channelUrl in operatorChannelUrls

    // The message collection of the chat applies the change once the server confirms it.

    private fun updateMessage(request: EditRequest, text: String, chat: ChatHandle) {
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitUpdateUserMessage(request.messageId, UserMessageUpdateParams(text)) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private fun deleteMessage(item: MessageItem, chat: ChatHandle) {
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitDeleteMessage(item.messageId) }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }
}

@Composable
private fun EditMessageDialog(request: EditRequest, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val text = rememberSaveable(request, saver = TextFieldState.Saver) { TextFieldState(request.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_message)) },
        text = { OutlinedTextField(state = text, lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 5)) },
        confirmButton = {
            TextButton(onClick = { onSave(text.text.toString().trim()) }, enabled = text.text.isNotBlank()) {
                Text(stringResource(CommonR.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CommonR.string.cancel)) } },
    )
}

private val EditRequestSaver = listSaver<EditRequest?, Any>(
    save = { request -> request?.let { listOf(it.channelUrl, it.messageId, it.text) }.orEmpty() },
    restore = { values ->
        if (values.isEmpty()) null else EditRequest(values[0] as String, values[1] as Long, values[2] as String)
    },
)

/** Emits when the operators of the channel change, for example when the current user became one. */
private fun operatorUpdates(channelUrl: String): Flow<Unit> = callbackFlow {
    val handlerId = "operators-${UUID.randomUUID()}"
    SendbirdChat.addChannelHandler(handlerId, object : GroupChannelHandler() {
        override fun onMessageReceived(channel: BaseChannel, message: BaseMessage) = Unit

        override fun onOperatorUpdated(channel: BaseChannel) {
            if (channel.url == channelUrl) trySend(Unit)
        }
    })
    awaitClose { SendbirdChat.removeChannelHandler(handlerId) }
}
