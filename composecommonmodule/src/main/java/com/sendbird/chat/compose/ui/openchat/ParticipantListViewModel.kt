package com.sendbird.chat.compose.ui.openchat

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.ParticipantListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.navigation.ParticipantListDestination
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class ParticipantListViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val channelUrl = savedStateHandle.toRoute<ParticipantListDestination>().channelUrl

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createParticipantListQuery(ParticipantListQueryParams(channelUrl, limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) { loadedUsers.toUserItems(query.awaitNext()) }
    }
    val participants: StateFlow<PagedState<UserItem>> = pager.state

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect { pager.updateItems(loadedUsers::rebuild) }
        }
    }

    fun loadMore() = pager.loadMore()

    private companion object {
        const val PAGE_SIZE = 30
    }
}
