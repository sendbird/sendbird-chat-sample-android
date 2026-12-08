package com.sendbird.chat.sample.groupchannel.friends.compose

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitDeleteFriend
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.FriendListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.PagedUserList
import com.sendbird.chat.compose.ui.components.SnackbarMessages
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import com.sendbird.chat.compose.R as CommonR
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object FriendsDestination

class FriendsViewModel : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        val query = SendbirdChat.createFriendListQuery(FriendListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) { loadedUsers.toUserItems(query.awaitNext()) }
    }
    val friends: StateFlow<PagedState<UserItem>> = pager.state

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    /** True after the add friends screen was opened, which may have added friends. */
    private var isStale = false

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect { pager.updateItems(loadedUsers::rebuild) }
        }
    }

    fun loadMore() = pager.loadMore()

    fun onAddFriends() {
        isStale = true
    }

    fun onResume() {
        if (isStale) {
            isStale = false
            pager.refresh()
        }
    }

    fun remove(userId: String) {
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitDeleteFriend(userId) }
                .onSuccess { pager.updateItems { friends -> friends.filterNot { it.userId == userId } } }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun FriendsRoute(viewModel: FriendsViewModel, onBack: () -> Unit, onAddFriends: () -> Unit) {
    val friends by viewModel.friends.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    FriendsScreen(
        friends = friends,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onAddFriends = {
            viewModel.onAddFriends()
            onAddFriends()
        },
        onRemove = viewModel::remove,
    )
}

/** The friends of the current user. A tap on a friend offers to remove them. */
@Composable
fun FriendsScreen(
    friends: PagedState<UserItem>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onAddFriends: () -> Unit,
    onRemove: (userId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var removingUserId by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        modifier = modifier,
        topBar = { BackTopAppBar(stringResource(R.string.friends), onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddFriends) {
                Icon(painterResource(CommonR.drawable.ic_add), contentDescription = stringResource(R.string.add_friends))
            }
        },
    ) { padding ->
        PagedUserList(
            state = friends,
            onLoadMore = onLoadMore,
            contentPadding = padding,
            onUserClick = { removingUserId = it.userId },
        )
    }
    val removing = removingUserId?.let { id -> friends.items.firstOrNull { it.userId == id } }
    if (removing != null) {
        AlertDialog(
            onDismissRequest = { removingUserId = null },
            text = { Text(stringResource(R.string.remove_friend_confirm, removing.nickname.ifBlank { removing.userId })) },
            confirmButton = {
                TextButton(onClick = {
                    removingUserId = null
                    onRemove(removing.userId)
                }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removingUserId = null }) { Text(stringResource(CommonR.string.cancel)) } },
        )
    }
}
