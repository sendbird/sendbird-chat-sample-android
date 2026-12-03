package com.sendbird.chat.sample.openchannel.categorizemessages.compose

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.ktx.extension.channel.awaitUpdateFileMessage
import com.sendbird.android.ktx.extension.channel.awaitUpdateUserMessage
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.FileMessageUpdateParams
import com.sendbird.android.params.UserMessageUpdateParams
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/** The custom type that puts a message in the "pinned" category. */
const val PINNED_MESSAGE_TYPE = "pinned_message"

/** Whether a message is in the pinned category, copied from the SDK message when the list is built. */
private data class PinState(val isPinned: Boolean)

/**
 * Categorizes messages by their custom type: the sender can pin and unpin their own messages, pinned
 * messages are marked in the chat, and the top bar opens the list of the pinned messages.
 */
class CategorizeMessagesCustomization(context: Context) : SampleCustomization() {

    private val appContext = context.applicationContext

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(extra = PinState(message.customType == PINNED_MESSAGE_TYPE), hasExtraActions = item.canPin)

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        if ((item.extra as? PinState)?.isPinned != true) return
        Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiaryContainer,
            modifier = Modifier.padding(top = 2.dp),
        ) {
            Text(
                stringResource(R.string.pinned),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.canPin) return emptyList()
        val isPinned = (item.extra as? PinState)?.isPinned == true
        val label = appContext.getString(if (isPinned) R.string.unpin_message else R.string.pin_message)
        return listOf(CustomAction(label) { setPinned(item, !isPinned, chat) })
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        TextButton(onClick = { chat.navigator.navigate(PinnedMessagesRoute(chat.channelUrl)) }) {
            Text(stringResource(R.string.pinned_messages))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<PinnedMessagesRoute> { entry ->
            val channelUrl = entry.toRoute<PinnedMessagesRoute>().channelUrl
            PinnedMessagesScreen(
                viewModel = viewModel { PinnedMessagesViewModel(channelUrl) },
                onBack = navigator::back,
            )
        }
    }

    /** Only the sender can update a message, so only their own messages can be pinned. */
    private val MessageItem.canPin: Boolean
        get() = isMine && isSent

    private fun setPinned(item: MessageItem, pinned: Boolean, chat: ChatHandle) {
        val channel = chat.channel ?: return
        val message = chat.messageOf(item) ?: return
        val customType = if (pinned) PINNED_MESSAGE_TYPE else ""
        chat.scope.launch {
            runCatchingCancellable {
                when (message) {
                    is FileMessage -> channel.awaitUpdateFileMessage(
                        message.messageId,
                        FileMessageUpdateParams().apply { this.customType = customType },
                    )
                    is UserMessage -> channel.awaitUpdateUserMessage(
                        message.messageId,
                        UserMessageUpdateParams().apply { this.customType = customType },
                    )
                    else -> return@launch
                }
            }.onSuccess { updated ->
                // The sender gets no update event for their own update.
                chat.replaceMessage(updated)
            }.onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }
}
