package com.sendbird.chat.sample.openchannel.copymessage.compose

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.ChannelType
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.channel.MessageResult
import com.sendbird.android.ktx.extension.channel.awaitEnter
import com.sendbird.android.ktx.extension.channel.awaitExit
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.copyFileMessageFlow
import com.sendbird.android.ktx.extension.channel.copyUserMessageFlow
import com.sendbird.android.ktx.extension.channel.query.awaitNext
import com.sendbird.android.ktx.extension.message.awaitGetMessage
import com.sendbird.android.message.BaseMessage
import com.sendbird.android.message.FileMessage
import com.sendbird.android.message.UserMessage
import com.sendbird.android.params.MessageRetrievalParams
import com.sendbird.android.params.OpenChannelListQueryParams
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.Avatar
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.CollectEvents
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

@Serializable
data class CopyMessageRoute(val channelUrl: String, val messageId: Long)

@Immutable
data class TargetChannelItem(val url: String, val name: String, val coverUrl: String)

sealed interface CopyMessageEvent {
    data class Copied(val channelName: String) : CopyMessageEvent
    data class Failed(val message: String) : CopyMessageEvent
}

/**
 * Lists the open channels to copy a message to and copies it. The channel of the message is left
 * out: its chat adds only messages it sends or receives itself, so a copy would not show there.
 */
class CopyMessageViewModel(private val sourceUrl: String, private val messageId: Long) : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val query = OpenChannel.createOpenChannelListQuery(OpenChannelListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) {
            query.awaitNext().filter { it.url != sourceUrl }.map { TargetChannelItem(it.url, it.name, it.coverUrl) }
        }
    }
    val channels: StateFlow<PagedState<TargetChannelItem>> = pager.state

    private val _isCopying = MutableStateFlow(false)
    val isCopying: StateFlow<Boolean> = _isCopying.asStateFlow()

    private val _events = Channel<CopyMessageEvent>(Channel.BUFFERED)
    val events: Flow<CopyMessageEvent> = _events.receiveAsFlow()

    init {
        pager.loadMore()
    }

    fun loadMore() = pager.loadMore()

    fun copyTo(target: TargetChannelItem) {
        if (_isCopying.value) return
        _isCopying.value = true
        viewModelScope.launch {
            runCatchingCancellable { copy(target.url) }
                .onSuccess { _events.send(CopyMessageEvent.Copied(target.name)) }
                .onFailure { _events.send(CopyMessageEvent.Failed(it.toUserMessage())) }
            _isCopying.value = false
        }
    }

    private suspend fun copy(targetUrl: String) {
        val source = OpenChannel.awaitGetChannel(sourceUrl)
        val message = BaseMessage.awaitGetMessage(MessageRetrievalParams(sourceUrl, ChannelType.OPEN, messageId))
        val target = OpenChannel.awaitGetChannel(targetUrl)
        // Only participants can send to an open channel, and a copy is sent by the current user.
        target.awaitEnter()
        try {
            val results: Flow<MessageResult<out BaseMessage>> = when (message) {
                is UserMessage -> source.copyUserMessageFlow(target, message)
                is FileMessage -> source.copyFileMessageFlow(target, message)
                else -> return
            }
            val result = results.first { it !is MessageResult.Pending }
            if (result is MessageResult.Failure) throw result.e
        } finally {
            withContext(NonCancellable) { runCatchingCancellable { target.awaitExit() } }
        }
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}

@Composable
fun CopyMessageScreen(viewModel: CopyMessageViewModel, onBack: () -> Unit) {
    val channels by viewModel.channels.collectAsStateWithLifecycle()
    val isCopying by viewModel.isCopying.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val resources = LocalResources.current
    CollectEvents(viewModel.events) { event ->
        when (event) {
            is CopyMessageEvent.Copied -> {
                // A toast, because it stays on screen after going back to the chat.
                Toast.makeText(context, resources.getString(R.string.copied_to, event.channelName), Toast.LENGTH_SHORT).show()
                onBack()
            }
            is CopyMessageEvent.Failed -> launch { snackbarHostState.showSnackbar(event.message) }
        }
    }
    Scaffold(
        topBar = { BackTopAppBar(title = stringResource(R.string.copy_to_channel), onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(Modifier.padding(padding)) {
            if (isCopying) LinearProgressIndicator(Modifier.fillMaxWidth())
            PagedList(channels, onLoadMore = viewModel::loadMore, key = { it.url }) { channel ->
                ListItem(
                    onClick = { viewModel.copyTo(channel) },
                    enabled = !isCopying,
                    leadingContent = { Avatar(channel.coverUrl, contentDescription = null) },
                ) {
                    Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                HorizontalDivider()
            }
        }
    }
}
