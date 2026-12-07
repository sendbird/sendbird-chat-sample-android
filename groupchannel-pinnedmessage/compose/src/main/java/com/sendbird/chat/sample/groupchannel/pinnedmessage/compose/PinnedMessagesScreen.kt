package com.sendbird.chat.sample.groupchannel.pinnedmessage.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.ktx.extension.message.query.awaitNext
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.params.PinnedMessageListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.rememberImageModel
import com.sendbird.chat.compose.ui.components.rememberListTimestampText
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

@Immutable
data class MessageRow(
    val messageId: Long,
    val senderName: String,
    val senderProfileUrl: String,
    /** The profile URL without the auth token, which keys the image in the caches. */
    val senderProfileCacheKey: String,
    /** The text of a text message, or the name of a file. */
    val text: String,
    val imageUrl: String?,
    /** [imageUrl] without the auth token. */
    val imageCacheKey: String?,
    val createdAt: Long,
)

fun BaseMessage.toMessageRow(): MessageRow {
    val image = (this as? FileMessage)?.takeIf { it.type.startsWith("image") }
    val thumbnail = image?.thumbnails?.firstOrNull()
    return MessageRow(
        messageId = messageId,
        senderName = sender?.nickname.orEmpty().ifBlank { sender?.userId.orEmpty() },
        senderProfileUrl = sender?.profileUrl.orEmpty(),
        senderProfileCacheKey = sender?.plainProfileImageUrl.orEmpty(),
        text = (this as? FileMessage)?.name ?: message,
        imageUrl = thumbnail?.url ?: image?.url,
        imageCacheKey = thumbnail?.plainUrl ?: image?.plainUrl,
        createdAt = createdAt,
    )
}

/** The pinned messages of a channel, from the server. Loaded again when the pins change. */
class PinnedMessagesViewModel(channelUrl: String) : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createPinnedMessageListQuery(
            PinnedMessageListQueryParams(ChannelType.GROUP, channelUrl).apply { limit = PAGE_SIZE },
        )
        PageSource(hasNext = { query.hasNext }) { query.awaitNext().map { it.message.toMessageRow() } }
    }
    val messages: StateFlow<PagedState<MessageRow>> = pager.state

    init {
        pager.loadMore()
        viewModelScope.launch {
            // The pin events of the time offline are not sent again.
            merge(pinUpdates(channelUrl).map { }, reconnections()).collect { pager.refresh() }
        }
    }

    fun loadMore() = pager.loadMore()

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun PinnedMessagesScreen(viewModel: PinnedMessagesViewModel, onBack: () -> Unit) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopAppBar(stringResource(R.string.pinned_messages), onBack) }) { padding ->
        PagedList(
            state = messages,
            onLoadMore = viewModel::loadMore,
            key = { it.messageId },
            contentPadding = padding,
        ) { row -> MessageRowItem(row) }
    }
}

@Composable
private fun MessageRowItem(row: MessageRow) {
    ListItem(
        leadingContent = { Avatar(row.senderProfileUrl, contentDescription = null, cacheKey = row.senderProfileCacheKey) },
        supportingContent = {
            Column {
                Text(row.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (row.imageUrl != null) {
                    AsyncImage(
                        model = rememberImageModel(row.imageUrl, row.imageCacheKey),
                        contentDescription = row.text,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.padding(top = 4.dp).size(160.dp).clip(RoundedCornerShape(8.dp)),
                    )
                }
            }
        },
        trailingContent = {
            Text(rememberListTimestampText(row.createdAt), style = MaterialTheme.typography.labelSmall)
        },
    ) {
        Text(row.senderName, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
