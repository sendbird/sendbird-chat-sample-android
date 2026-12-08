package com.sendbird.chat.sample.openchannel.friends.compose

import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
data object AddFriendsRoute

data class AddFriendsUiState(
    val selectedIds: Set<String> = emptySet(),
    val isAdding: Boolean = false,
)

sealed interface AddFriendsEvent {
    data object Added : AddFriendsEvent
    data class Failed(val message: String) : AddFriendsEvent
}

/** The users of the application who are not friends yet, to add as friends. */
class AddFriendsViewModel : ViewModel() {

    private val _state = MutableStateFlow(AddFriendsUiState())
    val state: StateFlow<AddFriendsUiState> = _state.asStateFlow()

    private val _events = Channel<AddFriendsEvent>(Channel.BUFFERED)
    val events: Flow<AddFriendsEvent> = _events.receiveAsFlow()

    /** The current user and their friends, who are left out of the list. Loaded with the first page. */
    private var excludedIds: Set<String>? = null

    private suspend fun excludedIds(): Set<String> = excludedIds ?: run {
        val query = SendbirdChat.createFriendListQuery(FriendListQueryParams(limit = PAGE_SIZE))
        val ids = mutableSetOf<String>()
        SendbirdChat.currentUser?.userId?.let(ids::add)
        while (query.hasNext) ids += query.awaitNext().map { it.userId }
        ids.also { excludedIds = it }
    }

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        // Listing all users needs "Allow retrieving user list" in the Sendbird Dashboard
        // (Settings > Application > Security). Most apps should turn it off before launch.
        val query = SendbirdChat.createApplicationUserListQuery(ApplicationUserListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) {
            val excluded = excludedIds()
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
        val selected = state.selectedIds
        state.copy(selectedIds = if (userId in selected) selected - userId else selected + userId)
    }

    fun add() {
        val selected = _state.value.selectedIds
        if (selected.isEmpty() || _state.value.isAdding) return
        _state.update { it.copy(isAdding = true) }
        viewModelScope.launch {
            runCatchingCancellable { SendbirdChat.awaitAddFriends(selected.toList()) }
                .onSuccess { _events.send(AddFriendsEvent.Added) }
                .onFailure { e ->
                    _state.update { it.copy(isAdding = false) }
                    _events.send(AddFriendsEvent.Failed(e.toUserMessage()))
                }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun AddFriendsScreen(viewModel: AddFriendsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val users by viewModel.users.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    CollectEvents(viewModel.events) { event ->
        when (event) {
            AddFriendsEvent.Added -> onBack()
            is AddFriendsEvent.Failed -> launch { snackbarHostState.showSnackbar(event.message) }
        }
    }
    Scaffold(
        topBar = {
            BackTopAppBar(title = stringResource(R.string.add_friends), onBack = onBack) {
                TextButton(onClick = viewModel::add, enabled = state.selectedIds.isNotEmpty() && !state.isAdding) {
                    Text(stringResource(R.string.add))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        SelectableUserList(
            state = users,
            selectedIds = state.selectedIds,
            onToggle = viewModel::toggle,
            onLoadMore = viewModel::loadMore,
            contentPadding = padding,
        )
    }
}
