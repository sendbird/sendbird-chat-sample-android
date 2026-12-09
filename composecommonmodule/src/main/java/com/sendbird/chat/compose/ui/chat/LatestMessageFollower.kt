package com.sendbird.chat.compose.ui.chat

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

/** A message that arrived, or that the user sent, while the chat is open. */
data class LatestMessage(val key: String, val isMine: Boolean)

/**
 * Keeps the newest message in view for the messages a view model reports as [LatestMessage]: when
 * one is shown, the list scrolls to the newest message if it was there before, or if the user sent
 * the message. Pages of loaded messages are not reported, so they never move the list.
 *
 * A reverse-layout list with item keys keeps showing its previous first row when rows are inserted
 * before it, so without this a new message, and its date separator, would stay out of sight.
 */
class LatestMessageFollower internal constructor(private val listState: LazyListState) {
    private val waiting = mutableListOf<LatestMessage>()
    private var composedItems: List<ChatItem>? = null
    private var shownKeys: Set<String> = emptySet()

    /** Called for each [LatestMessage] the view model reports, usually before the message is shown. */
    fun follow(message: LatestMessage) {
        if (message.key !in shownKeys) {
            waiting += message
        } else if (message.isMine) {
            listState.requestScrollToItem(0)
        }
    }

    internal fun onItemsComposed(items: List<ChatItem>) {
        if (items === composedItems) return
        composedItems = items
        shownKeys = items.mapTo(HashSet()) { it.key }
        val shown = waiting.filter { it.key in shownKeys }
        if (shown.isEmpty()) return
        waiting -= shown
        // Read before the new rows are measured, so this is the position the user saw.
        val wasAtNewest = listState.firstVisibleItemIndex == 0
        if (wasAtNewest || shown.any { it.isMine }) listState.requestScrollToItem(0)
    }
}

@Composable
fun rememberLatestMessageFollower(listState: LazyListState, items: List<ChatItem>): LatestMessageFollower {
    val follower = remember(listState) { LatestMessageFollower(listState) }
    // Runs after each composition and before the new rows are measured.
    SideEffect { follower.onItemsComposed(items) }
    return follower
}
