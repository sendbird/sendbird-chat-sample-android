package com.sendbird.chat.sample.groupchannel.hide_archive.compose

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.HiddenState
import com.sendbird.android.channel.query.GroupChannelListQueryOrder
import com.sendbird.android.channel.query.HiddenChannelFilter
import com.sendbird.android.collection.GroupChannelCollection
import com.sendbird.android.ktx.extension.channel.awaitUnhide
import com.sendbird.android.ktx.extension.collection.awaitLoadMore
import com.sendbird.android.params.GroupChannelCollectionCreateParams
import com.sendbird.android.params.GroupChannelListQueryParams
import com.sendbird.chat.compose.data.changes
import com.sendbird.chat.compose.ui.chat.displayTitle
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HiddenChannelItem(
    val url: String,
    val title: String,
    val coverUrl: String,
    val lastMessageText: String,
    /** False when the channel comes back to the list with its next message. */
    val isArchived: Boolean,
)

data class HiddenChannelsUiState(
    val isLoading: Boolean = true,
    val channels: List<HiddenChannelItem> = emptyList(),
)

/** The user's hidden and archived channels, from a collection that keeps them up to date. */
class HiddenChannelsViewModel : ViewModel() {

    private val _state = MutableStateFlow(HiddenChannelsUiState())
    val state: StateFlow<HiddenChannelsUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private val collection: GroupChannelCollection = SendbirdChat.createGroupChannelCollection(
        GroupChannelCollectionCreateParams(
            GroupChannel.createMyGroupChannelListQuery(
                GroupChannelListQueryParams(
                    order = GroupChannelListQueryOrder.LATEST_LAST_MESSAGE,
                    includeEmpty = true,
                    hiddenChannelFilter = HiddenChannelFilter.HIDDEN,
                    limit = PAGE_SIZE,
                ),
            ),
        ),
    )
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            collection.changes().collect { publish() }
        }
        loadMore()
    }

    fun loadMore() {
        if (loadJob?.isActive == true || !collection.hasMore) return
        loadJob = viewModelScope.launch {
            runCatchingCancellable { collection.awaitLoadMore() }
                .onFailure { _messages.trySend(it.toUserMessage()) }
            _state.update { it.copy(isLoading = false) }
            publish()
        }
    }

    fun unhide(url: String) {
        val channel = collection.channelList.firstOrNull { it.url == url } ?: return
        viewModelScope.launch {
            runCatchingCancellable { channel.awaitUnhide() }
                .onFailure { _messages.trySend(it.toUserMessage()) }
        }
    }

    private fun publish() {
        val myUserId = SendbirdChat.currentUser?.userId
        val items = collection.channelList.map { channel ->
            HiddenChannelItem(
                url = channel.url,
                title = channel.displayTitle(myUserId),
                coverUrl = channel.coverUrl,
                lastMessageText = channel.lastMessage?.message.orEmpty(),
                isArchived = channel.hiddenState == HiddenState.HIDDEN_PREVENT_AUTO_UNHIDE,
            )
        }
        _state.update { it.copy(channels = items) }
    }

    override fun onCleared() {
        collection.dispose()
    }

    private companion object {
        const val PAGE_SIZE = 20
    }
}
