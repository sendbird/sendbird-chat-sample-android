package com.sendbird.chat.sample.openchannel.extradata.compose

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.channel.awaitAddMessageMetaArrayValues
import com.sendbird.android.ktx.extension.channel.awaitCreateMessageMetaArrayKeys
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.MessageMetaArray
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/** The names of the users who copied a message, copied from its meta array when the list is built. */
@Immutable
private data class Copiers(val names: List<String>)

/**
 * Keeps extra data on a message in a message meta array: copying a text message adds the current
 * user's name to the "people" array of the message, and the names show under the message.
 */
class ExtraDataCustomization(context: Context) : SampleCustomization() {

    private val appContext = context.applicationContext

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem {
        return item.copy(extra = Copiers(message.copierNames()), hasExtraActions = item.canRecordCopy)
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val names = (item.extra as? Copiers)?.names.orEmpty()
        if (names.isEmpty()) return
        Text(
            stringResource(R.string.copied_by, names.joinToString()),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp),
        )
    }

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.canRecordCopy) return emptyList()
        return listOf(CustomAction(appContext.getString(R.string.copy_and_add_name)) { copy(item, chat) })
    }

    private val MessageItem.canRecordCopy: Boolean
        get() = isSent && kind == MessageItem.Kind.Text

    private fun copy(item: MessageItem, chat: ChatHandle) {
        appContext.getSystemService(ClipboardManager::class.java)
            ?.setPrimaryClip(ClipData.newPlainText("message", item.text))
        val channel = chat.channel ?: return
        val message = chat.messageOf(item) ?: return
        val user = SendbirdChat.currentUser ?: return
        val name = user.nickname.ifBlank { user.userId }
        if (name in message.copierNames()) return
        // The SDK writes the result into the message it is given, on one of its own threads. A copy
        // keeps the chat's message, which the main thread reads to build the list, unchanged.
        val copy = BaseMessage.clone(message) ?: return
        chat.scope.launch {
            runCatchingCancellable {
                if (copy.allMetaArrays.none { it.key == PEOPLE_KEY }) {
                    channel.awaitCreateMessageMetaArrayKeys(copy, listOf(PEOPLE_KEY))
                }
                channel.awaitAddMessageMetaArrayValues(copy, listOf(MessageMetaArray(PEOPLE_KEY, listOf(name))))
            }.onSuccess { updated ->
                // The sender gets no update event for their own change.
                chat.replaceMessage(updated)
            }.onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private fun BaseMessage.copierNames(): List<String> =
        allMetaArrays.firstOrNull { it.key == PEOPLE_KEY }?.value.orEmpty()

    private companion object {
        const val PEOPLE_KEY = "people"
    }
}
