package com.sendbird.chat.compose.ui.openlist

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.query.awaitNext
import com.sendbird.android.params.OpenChannelListQueryParams
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.data.OpenChannelEvent
import com.sendbird.chat.compose.data.openChannelEvents
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** An immutable snapshot of one row. The SDK mutates [OpenChannel] in place, so it is not kept in state. */
@Immutable
data class OpenChannelItem(
    val url: String,
    val name: String,
    val coverUrl: String,
    val participantCount: Int,
    /** What a sample shows of the channel in addition, set in SampleCustomization.decorateOpenChannel(). Must not change after it is set. */
    val extra: Any? = null,
)

class OpenChannelListViewModel(private val customization: SampleCustomization) : ViewModel() {

    private val pager = QueryPager(viewModelScope) {
        val query = OpenChannel.createOpenChannelListQuery(
            OpenChannelListQueryParams(limit = PAGE_SIZE).also { customization.openChannelListQueryParams(it) },
        )
        PageSource(hasNext = { query.hasNext }) { query.awaitNext().map { it.toItem() } }
    }
    val state: StateFlow<PagedState<OpenChannelItem>> = pager.state

    init {
        pager.loadMore()
        viewModelScope.launch {
            openChannelEvents().collect { event ->
                when (event) {
                    is OpenChannelEvent.ChannelChanged -> pager.updateItems { items ->
                        items.map { if (it.url == event.channel.url) event.channel.toItem() else it }
                    }
                    is OpenChannelEvent.ChannelDeleted -> pager.updateItems { items ->
                        items.filterNot { it.url == event.channelUrl }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun loadMore() = pager.loadMore()

    fun refresh() = pager.refresh()

    /** Reloads when the list is shown again, e.g. after creating a channel, so new channels show up. */
    fun onListVisible() {
        if (!pager.state.value.isInitialLoad) pager.refresh()
    }

    private fun OpenChannel.toItem() =
        customization.decorateOpenChannel(this, OpenChannelItem(url, name, coverUrl, participantCount))

    private companion object {
        const val PAGE_SIZE = 20
    }
}
