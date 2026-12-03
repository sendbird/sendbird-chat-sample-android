package com.sendbird.chat.sample.openchannel.categorizechannels.ui.openchannel

import androidx.lifecycle.ViewModel
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.channel.query.OpenChannelListQuery
import com.sendbird.android.params.OpenChannelListQueryParams
import com.sendbird.chat.module.utils.ChatSession
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update

/** A snapshot of one row. The SDK updates an [OpenChannel] in place, so rows are rebuilt on every load. */
data class OpenChannelItem(
    val url: String,
    /** The name with the category. */
    val title: String,
    val participantCount: Int,
)

data class OpenChannelListUiState(
    val items: List<OpenChannelItem> = emptyList(),
    val isRefreshing: Boolean = false,
)

class OpenChannelListViewModel : ViewModel() {

    private val _state = MutableStateFlow(OpenChannelListUiState())
    val state: StateFlow<OpenChannelListUiState> = _state.asStateFlow()

    private val _toasts = Channel<String>(Channel.BUFFERED)
    val toasts: Flow<String> = _toasts.receiveAsFlow()

    // Touched only on the main thread, where the SDK calls back by default.
    private val channels = mutableListOf<OpenChannel>()
    private var query: OpenChannelListQuery? = null

    /**
     * Loads the list now and after every reconnection, for as long as the caller collects.
     * Participant counts change without channel events, so the screen collects it while resumed,
     * which also loads the list on every return to it.
     */
    suspend fun keepUpdated() {
        ChatSession.connections().collect { refresh() }
    }

    fun onPullToRefresh() {
        _state.update { it.copy(isRefreshing = true) }
        refresh()
    }

    /** Replaces the list with its first page. The result of a query that is replaced is dropped. */
    private fun refresh() {
        val newQuery = OpenChannel.createOpenChannelListQuery(OpenChannelListQueryParams())
        query = newQuery
        newQuery.next { list, e ->
            if (newQuery !== query) return@next
            _state.update { it.copy(isRefreshing = false) }
            if (e != null || list == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            channels.clear()
            channels += list
            publish()
        }
    }

    fun loadNext() {
        val current = query ?: return
        // Also true while the first page of a refresh loads.
        if (current.isLoading || !current.hasNext) return
        current.next { list, e ->
            if (current !== query) return@next
            if (e != null || list == null) {
                _toasts.trySend("${e?.message}")
                return@next
            }
            channels += list
            publish()
        }
    }

    private fun publish() {
        _state.update { state ->
            state.copy(items = channels.map { OpenChannelItem(it.url, it.displayTitle(), it.participantCount) })
        }
    }
}

/** The custom type that this sample gives to the channels it creates, to categorize them. */
const val MEME_CHANNEL_TYPE = "MEME"

/** The channel's name, followed by its category. */
fun OpenChannel.displayTitle(): String = if (customType == MEME_CHANNEL_TYPE) "$name (MEME)" else name
