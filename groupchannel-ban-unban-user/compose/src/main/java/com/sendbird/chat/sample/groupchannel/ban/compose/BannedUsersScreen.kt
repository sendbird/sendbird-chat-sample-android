package com.sendbird.chat.sample.groupchannel.ban.compose

import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitUnbanUser
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.user.query.BannedUserListQuery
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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class BannedUsersDestination(val channelUrl: String)

class BannedUsersViewModel(private val channelUrl: String) : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        var query: BannedUserListQuery? = null
        PageSource(hasNext = { query?.hasNext ?: true }) {
            val bannedQuery = query ?: GroupChannel.awaitGetChannel(channelUrl)
                .createBannedUserListQuery(PAGE_SIZE)
                .also { query = it }
            loadedUsers.toUserItems(bannedQuery.awaitNext())
        }
    }

    /** Only operators can list the banned users. The server refuses the query for other members. */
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

    fun unban(userId: String) {
        viewModelScope.launch {
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl).awaitUnbanUser(userId) }
                .onSuccess { pager.updateItems { users -> users.filterNot { it.userId == userId } } }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun BannedUsersRoute(viewModel: BannedUsersViewModel, onBack: () -> Unit) {
    val users by viewModel.users.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    SnackbarMessages(viewModel.messages, snackbarHostState)
    BannedUsersScreen(
        users = users,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onUnban = viewModel::unban,
    )
}

@Composable
fun BannedUsersScreen(
    users: PagedState<UserItem>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onUnban: (userId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { BackTopAppBar(stringResource(R.string.banned_users), onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PagedUserList(
            state = users,
            onLoadMore = onLoadMore,
            contentPadding = padding,
            trailing = { user ->
                OutlinedButton(onClick = { onUnban(user.userId) }) { Text(stringResource(R.string.unban)) }
            },
        )
    }
}
