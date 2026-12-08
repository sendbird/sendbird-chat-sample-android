package com.sendbird.chat.compose.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitUnblockUser
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.BlockedUserListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

class BlockedUsersViewModel : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createBlockedUserListQuery(BlockedUserListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) { loadedUsers.toUserItems(query.awaitNext()) }
    }
    val users: StateFlow<PagedState<UserItem>> = pager.state

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect { pager.updateItems(loadedUsers::rebuild) }
        }
    }

    fun loadMore() = pager.loadMore()

    fun unblock(userId: String) {
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitUnblockUser(userId) }
                .onSuccess { pager.updateItems { users -> users.filterNot { it.userId == userId } } }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
