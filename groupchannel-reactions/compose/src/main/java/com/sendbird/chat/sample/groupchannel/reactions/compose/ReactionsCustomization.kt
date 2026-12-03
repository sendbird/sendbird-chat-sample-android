package com.sendbird.chat.sample.groupchannel.reactions.compose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sendbird.android.ktx.extension.channel.awaitAddReaction
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.params.MessageListParams
import com.sendbird.android.params.common.MessagePayloadFilter
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch

/** The reactions of a message, copied from the SDK message when the list is built. */
@Immutable
data class ReactionCounts(val counts: List<Pair<String, Long>>)

class ReactionsCustomization : SampleCustomization() {

    override fun messageListParams(params: MessageListParams) {
        // Without this, the loaded messages have no reactions.
        params.messagePayloadFilter = MessagePayloadFilter(includeReactions = true)
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem = item.copy(
        extra = ReactionCounts(message.reactions.map { it.key to it.count }),
        hasExtraActions = item.isSent,
    )

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isSent) return emptyList()
        return EMOJIS.map { emoji -> CustomAction("React $emoji") { addReaction(item, emoji, chat) } }
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val reactions = (item.extra as? ReactionCounts)?.counts.orEmpty()
        if (reactions.isEmpty()) return
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
            reactions.forEach { (key, count) ->
                Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text("$key $count", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }

    private fun addReaction(item: MessageItem, emoji: String, chat: ChatHandle) {
        val message = chat.messageOf(item) ?: return
        val channel = chat.channel ?: return
        chat.scope.launch {
            runCatchingCancellable { channel.awaitAddReaction(message, emoji) }
                // The collection applies the reactions of other users by itself.
                .onSuccess { event ->
                    if (message.applyReactionEvent(event)) chat.refresh()
                }
                .onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private companion object {
        val EMOJIS = listOf("👍", "👋", "😂", "❤️", "😠")
    }
}
