package com.sendbird.chat.sample.groupchannel.categorizemessage.compose

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class PinnedMessagesRoute(val channelUrl: String)

/** Set in [MessageItem.extra] for the messages in the pinned category. */
data object PinnedCategory

/**
 * Pins a message by putting it in a category: its custom type. Unlike pinMessage(), which keeps
 * the pins on the channel, any custom type can be used this way, and the messages of a category
 * are loaded with a filter on their custom type.
 */
class CategorizeMessageCustomization(private val context: Context) : SampleCustomization() {

    /** Users can update only their own messages, so only those can be pinned. */
    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem = item.copy(
        extra = if (message.customType == PINNED) PinnedCategory else null,
        hasExtraActions = item.isMine && item.isSent,
    )

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.hasExtraActions) return emptyList()
        val isPinned = item.extra == PinnedCategory
        val label = context.getString(if (isPinned) R.string.unpin else R.string.pin)
        return listOf(CustomAction(label) { setCategory(item, if (isPinned) "" else PINNED, chat) })
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        if (item.extra != PinnedCategory) return
        Text(
            stringResource(R.string.pinned),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
        )
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(PinnedMessagesRoute(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_push_pin), contentDescription = stringResource(R.string.pinned_messages))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<PinnedMessagesRoute> { entry ->
            val channelUrl = entry.toRoute<PinnedMessagesRoute>().channelUrl
            PinnedMessagesScreen(
                viewModel = viewModel { PinnedMessagesViewModel(channelUrl, PINNED) },
                onBack = navigator::back,
            )
        }
    }

    /** The collection shows the updated message. */
    private fun setCategory(item: MessageItem, customType: String, chat: ChatHandle) {
        val channel = chat.channel ?: return
        val message = chat.messageOf(item) ?: return
        chat.scope.launch {
            runCatchingCancellable {
                when (message) {
                    is UserMessage -> channel.awaitUpdateUserMessage(
                        message.messageId,
                        UserMessageUpdateParams().apply { this.customType = customType },
                    )
                    is FileMessage -> channel.awaitUpdateFileMessage(
                        message.messageId,
                        FileMessageUpdateParams().apply { this.customType = customType },
                    )
                    else -> Unit
                }
            }.onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private companion object {
        /** The same custom type as the views app of this sample, so both apps see the same pins. */
        const val PINNED = "pinned_message"
    }
}
