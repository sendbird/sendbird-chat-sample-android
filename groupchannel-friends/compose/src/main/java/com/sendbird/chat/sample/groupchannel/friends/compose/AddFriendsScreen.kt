package com.sendbird.chat.sample.groupchannel.friends.compose

import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.ktx.extension.awaitAddFriends
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.ApplicationUserListQueryParams
import com.sendbird.android.params.FriendListQueryParams
import com.sendbird.android.user.User
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.CollectEvents
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.SelectableUserList
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object AddFriendsDestination

@Immutable
data class AddFriendsUiState(
    val selectedIds: Set<String> = emptySet(),
    val isAdding: Boolean = false,
)

sealed interface AddFriendsEvent {
    data object Added : AddFriendsEvent
    data class Failed(val message: String) : AddFriendsEvent
}

class AddFriendsViewModel : ViewModel() {

    private val _state = MutableStateFlow(AddFriendsUiState())
    val state: StateFlow<AddFriendsUiState> = _state.asStateFlow()

    private val _events = Channel<AddFriendsEvent>(Channel.BUFFERED)
    val events: Flow<AddFriendsEvent> = _events.receiveAsFlow()

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        // "Allow retrieving user list" in the Sendbird Dashboard lets any user list all users. Review
        // it before launching an app: most apps should turn it off.
        val query = SendbirdChat.createApplicationUserListQuery(ApplicationUserListQueryParams(limit = PAGE_SIZE))
        var excludedIds: Set<String>? = null
        PageSource(hasNext = { query.hasNext }) {
            val excluded = excludedIds ?: (allFriendIds() + listOfNotNull(SendbirdChat.currentUser?.userId)).also { excludedIds = it }
            // A page of only friends would be empty, and an empty first page shows as an empty list.
            var page: List<User>
            do {
                page = query.awaitNext().filter { it.userId !in excluded }
            } while (page.isEmpty() && query.hasNext)
            loadedUsers.toUserItems(page)
        }
    }
    val users: StateFlow<PagedState<UserItem>> = pager.state

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect { pager.updateItems(loadedUsers::rebuild) }
        }
    }

    fun loadMore() = pager.loadMore()

    fun toggle(userId: String) = _state.update { state ->
        state.copy(selectedIds = if (userId in state.selectedIds) state.selectedIds - userId else state.selectedIds + userId)
    }

    fun add() {
        val state = _state.value
        if (state.selectedIds.isEmpty() || state.isAdding) return
        _state.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitAddFriends(state.selectedIds.toList()) }
                .onSuccess { _events.send(AddFriendsEvent.Added) }
                .onFailure { e ->
                    _state.update { it.copy(isAdding = false) }
                    _events.send(AddFriendsEvent.Failed(e.toUserMessage()))
                }
        }
    }

    private suspend fun allFriendIds(): Set<String> {
        val query = SendbirdChat.createFriendListQuery(FriendListQueryParams(limit = PAGE_SIZE))
        return buildSet { while (query.hasNext) query.awaitNext().forEach { add(it.userId) } }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun AddFriendsRoute(viewModel: AddFriendsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectEvents(viewModel.events) { event ->
        when (event) {
            AddFriendsEvent.Added -> onBack()
            is AddFriendsEvent.Failed -> launch { snackbarHostState.showSnackbar(event.message) }
        }
    }
    AddFriendsScreen(
        state = state,
        users = users,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onAdd = viewModel::add,
        onToggle = viewModel::toggle,
        onLoadMore = viewModel::loadMore,
    )
}

/** Users of the application who are not friends of the current user yet. */
@Composable
fun AddFriendsScreen(
    state: AddFriendsUiState,
    users: PagedState<UserItem>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onToggle: (userId: String) -> Unit,
    onLoadMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            BackTopAppBar(title = stringResource(R.string.add_friends), onBack = onBack) {
                TextButton(onClick = onAdd, enabled = state.selectedIds.isNotEmpty() && !state.isAdding) {
                    Text(stringResource(R.string.add))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        SelectableUserList(
            state = users,
            selectedIds = state.selectedIds,
            onToggle = onToggle,
            onLoadMore = onLoadMore,
            contentPadding = padding,
        )
    }
}
