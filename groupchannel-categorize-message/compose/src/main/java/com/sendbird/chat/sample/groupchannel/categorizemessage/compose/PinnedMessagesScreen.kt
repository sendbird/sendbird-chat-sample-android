package com.sendbird.chat.sample.groupchannel.categorizemessage.compose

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
import com.sendbird.android.channel.BaseChannel
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.ktx.extension.message.query.awaitLoad
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.params.PreviousMessageListQueryParams
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.rememberListTimestampText
import kotlinx.coroutines.flow.StateFlow

@Immutable
data class MessageRow(
    val messageId: Long,
    val senderName: String,
    val senderProfileUrl: String,
    /** The text of a text message, or the name of a file. */
    val text: String,
    val imageUrl: String?,
    val createdAt: Long,
)

fun BaseMessage.toMessageRow(): MessageRow {
    val file = this as? FileMessage
    return MessageRow(
        messageId = messageId,
        senderName = sender?.nickname.orEmpty().ifBlank { sender?.userId.orEmpty() },
        senderProfileUrl = sender?.profileUrl.orEmpty(),
        text = file?.name ?: message,
        imageUrl = file?.takeIf { it.type.startsWith("image") }?.let { it.thumbnails.firstOrNull()?.url ?: it.url },
        createdAt = createdAt,
    )
}

/** The messages of the channel with [customType], newest first. */
class PinnedMessagesViewModel(channelUrl: String, customType: String) : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val query = BaseChannel.createPreviousMessageListQuery(
            ChannelType.GROUP,
            channelUrl,
            PreviousMessageListQueryParams().apply {
                customTypesFilter = listOf(customType)
                reverse = true
                limit = PAGE_SIZE
            },
        )
        PageSource(hasNext = { query.hasMore }) { query.awaitLoad().map { it.toMessageRow() } }
    }
    val messages: StateFlow<PagedState<MessageRow>> = pager.state

    init {
        pager.loadMore()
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
        leadingContent = { Avatar(row.senderProfileUrl, contentDescription = null) },
        supportingContent = {
            Column {
                Text(row.text, maxLines = 3, overflow = TextOverflow.Ellipsis)
                if (row.imageUrl != null) {
                    AsyncImage(
                        model = row.imageUrl,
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
