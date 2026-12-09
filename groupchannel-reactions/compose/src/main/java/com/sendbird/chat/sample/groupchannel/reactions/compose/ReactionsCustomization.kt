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
import com.sendbird.android.ktx.extension.channel.awaitDeleteReaction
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
data class ReactionCounts(val counts: List<Pair<String, Long>>, val mine: Set<String>)

class ReactionsCustomization : SampleCustomization() {

    override fun messageListParams(params: MessageListParams) {
        // Without this, the loaded messages have no reactions.
        params.messagePayloadFilter = MessagePayloadFilter(includeReactions = true)
    }

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem = item.copy(
        extra = ReactionCounts(
            counts = message.reactions.map { it.key to it.count },
            mine = message.reactions.filter { it.hasCurrentUserReacted }.map { it.key }.toSet(),
        ),
        hasExtraActions = item.isSent,
    )

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.isSent) return emptyList()
        val mine = (item.extra as? ReactionCounts)?.mine.orEmpty()
        return EMOJIS.map { emoji ->
            CustomAction(if (emoji in mine) "Remove $emoji" else "React $emoji") { toggleReaction(item, emoji, chat) }
        }
    }

    @Composable
    override fun MessageAccessory(item: MessageItem, chat: ChatHandle) {
        val reactions = item.extra as? ReactionCounts ?: return
        if (reactions.counts.isEmpty()) return
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 2.dp)) {
            reactions.counts.forEach { (key, count) ->
                val color = if (key in reactions.mine) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                }
                Surface(shape = MaterialTheme.shapes.small, color = color) {
                    Text("$key $count", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
    }

    /** Adds the reaction, or removes it when the user has added it. */
    private fun toggleReaction(item: MessageItem, emoji: String, chat: ChatHandle) {
        val message = chat.messageOf(item) ?: return
        val channel = chat.channel ?: return
        val isMine = message.reactions.any { it.key == emoji && it.hasCurrentUserReacted }
        chat.scope.launch {
            runCatchingCancellable {
                if (isMine) channel.awaitDeleteReaction(message, emoji) else channel.awaitAddReaction(message, emoji)
            }.onSuccess { event ->
                // The collection applies the reactions of other users by itself.
                if (message.applyReactionEvent(event)) chat.refresh()
            }.onFailure { chat.showMessage(it.toUserMessage()) }
        }
    }

    private companion object {
        val EMOJIS = listOf("👍", "👋", "😂", "❤️", "😠")
    }
}
