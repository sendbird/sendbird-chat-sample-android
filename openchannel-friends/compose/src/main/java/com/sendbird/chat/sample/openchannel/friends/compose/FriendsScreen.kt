package com.sendbird.chat.sample.openchannel.friends.compose

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitDeleteFriend
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.FriendListQueryParams
import com.sendbird.android.user.User
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.components.UserRow
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object FriendsRoute

@Immutable
data class FriendItem(val user: UserItem, val isOnline: Boolean)

/** The current user's friends, from a FriendListQuery. */
class FriendsViewModel : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createFriendListQuery(FriendListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) {
            query.awaitNext().map { FriendItem(loadedUsers.toUserItem(it), it.connectionStatus == User.ConnectionStatus.ONLINE) }
        }
    }
    val friends: StateFlow<PagedState<FriendItem>> = pager.state

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect {
                pager.updateItems { items -> items.map { it.copy(user = loadedUsers.rebuild(it.user)) } }
            }
        }
    }

    fun loadMore() = pager.loadMore()

    /** Reloads when the list is shown again, so friends added on the next screen show up. */
    fun onListVisible() {
        if (!pager.state.value.isInitialLoad) pager.refresh()
    }

    fun deleteFriend(userId: String) {
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitDeleteFriend(userId) }
                .onSuccess { pager.updateItems { friends -> friends.filterNot { it.user.userId == userId } } }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun FriendsScreen(viewModel: FriendsViewModel, onBack: () -> Unit, onAddFriends: () -> Unit) {
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    LifecycleStartEffect(viewModel) {
        viewModel.onListVisible()
        onStopOrDispose { }
    }
    Scaffold(
        topBar = {
            BackTopAppBar(title = stringResource(R.string.friends), onBack = onBack) {
                TextButton(onClick = onAddFriends) { Text(stringResource(R.string.add_friends)) }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PagedList(friends, onLoadMore = viewModel::loadMore, key = { it.user.userId }, contentPadding = padding) { friend ->
            UserRow(
                user = friend.user,
                supportingText = if (friend.isOnline) stringResource(R.string.online) else friend.user.userId,
                trailing = {
                    OutlinedButton(onClick = { viewModel.deleteFriend(friend.user.userId) }) {
                        Text(stringResource(R.string.delete_friend))
                    }
                },
            )
        }
    }
}
