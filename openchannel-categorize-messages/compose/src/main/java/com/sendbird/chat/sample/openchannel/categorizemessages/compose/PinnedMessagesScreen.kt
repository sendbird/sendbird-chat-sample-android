package com.sendbird.chat.sample.openchannel.categorizemessages.compose

import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.message.query.awaitLoad
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.query.PreviousMessageListQuery
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.rememberListTimestampText
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class PinnedMessagesRoute(val channelUrl: String)

@Immutable
data class PinnedMessageItem(
    val messageId: Long,
    val senderName: String,
    val senderProfileUrl: String,
    /** The profile URL without the auth token, which keys the image in the caches. */
    val senderProfileCacheKey: String,
    /** The text of a text message, or the name of a file. */
    val text: String,
    val createdAt: Long,
)

private fun BaseMessage.toPinnedItem() = PinnedMessageItem(
    messageId = messageId,
    senderName = sender?.nickname.orEmpty().ifBlank { sender?.userId.orEmpty() },
    senderProfileUrl = sender?.profileUrl.orEmpty(),
    senderProfileCacheKey = sender?.plainProfileImageUrl.orEmpty(),
    text = (this as? FileMessage)?.name ?: message,
    createdAt = createdAt,
)

/** The pinned messages of a channel, newest first: those with the custom type [PINNED_MESSAGE_TYPE]. */
class PinnedMessagesViewModel(channelUrl: String) : ViewModel() {

    /** The messages behind the rows, to build the rows again after a reconnection with the current eKey. */
    private val loadedMessages = HashMap<Long, BaseMessage>()

    private val pager = QueryPager(viewModelScope) {
        var query: PreviousMessageListQuery? = null
        PageSource(hasNext = { query?.hasMore ?: true }) {
            val current = query ?: OpenChannel.awaitGetChannel(channelUrl)
                .createPreviousMessageListQuery(
                    PreviousMessageListQueryParams(customTypesFilter = listOf(PINNED_MESSAGE_TYPE), limit = PAGE_SIZE),
                )
                .also { query = it }
            // Each page comes oldest first and is older than the page before.
            current.awaitLoad().asReversed().map(::toItem)
        }
    }
    val state: StateFlow<PagedState<PinnedMessageItem>> = pager.state

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect {
                pager.updateItems { items -> items.map { loadedMessages[it.messageId]?.toPinnedItem() ?: it } }
            }
        }
    }

    fun loadMore() = pager.loadMore()

    private fun toItem(message: BaseMessage): PinnedMessageItem {
        loadedMessages[message.messageId] = message
        return message.toPinnedItem()
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun PinnedMessagesScreen(viewModel: PinnedMessagesViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { BackTopAppBar(title = stringResource(R.string.pinned_messages), onBack = onBack) },
    ) { padding ->
        PagedList(state, onLoadMore = viewModel::loadMore, key = { it.messageId }, contentPadding = padding) { message ->
            ListItem(
                leadingContent = { Avatar(message.senderProfileUrl, contentDescription = null, cacheKey = message.senderProfileCacheKey) },
                overlineContent = { Text(message.senderName) },
                supportingContent = { Text(rememberListTimestampText(message.createdAt)) },
            ) {
                Text(message.text)
            }
            HorizontalDivider()
        }
    }
}
