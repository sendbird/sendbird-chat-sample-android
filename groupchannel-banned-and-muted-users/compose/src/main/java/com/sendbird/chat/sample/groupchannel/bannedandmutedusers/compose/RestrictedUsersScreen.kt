package com.sendbird.chat.sample.groupchannel.bannedandmutedusers.compose

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.MemberListQueryParams
import com.sendbird.android.user.query.BannedUserListQuery
import com.sendbird.android.user.query.MemberListQuery
import com.sendbird.android.user.query.MutedMemberFilter
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.PagedUserList
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class RestrictedUsersDestination(val channelUrl: String)

@Immutable
data class RestrictedUsersUiState(
    /** Null until the channel is loaded. */
    val isOperator: Boolean? = null,
    val error: String? = null,
)

class RestrictedUsersViewModel(private val channelUrl: String) : ViewModel() {

    private val _state = MutableStateFlow(RestrictedUsersUiState())
    val state: StateFlow<RestrictedUsersUiState> = _state.asStateFlow()

    private val loadedUsers = LoadedUsers()

    private val bannedPager = QueryPager(viewModelScope) {
        var query: BannedUserListQuery? = null
        PageSource(hasNext = { query?.hasNext ?: true }) {
            val bannedQuery = query ?: channel().createBannedUserListQuery(PAGE_SIZE).also { query = it }
            loadedUsers.toUserItems(bannedQuery.awaitNext())
        }
    }
    val bannedUsers: StateFlow<PagedState<UserItem>> = bannedPager.state

    private val mutedPager = QueryPager(viewModelScope) {
        var query: MemberListQuery? = null
        PageSource(hasNext = { query?.hasNext ?: true }) {
            val mutedQuery = query ?: channel()
                .createMemberListQuery(MemberListQueryParams(mutedMemberFilter = MutedMemberFilter.MUTED, limit = PAGE_SIZE))
                .also { query = it }
            loadedUsers.toUserItems(mutedQuery.awaitNext())
        }
    }
    val mutedMembers: StateFlow<PagedState<UserItem>> = mutedPager.state

    init {
        viewModelScope.launch {
            runCatchingCancellable { channel() }
                .onSuccess { channel ->
                    val isOperator = channel.myRole == Role.OPERATOR
                    _state.value = RestrictedUsersUiState(isOperator = isOperator)
                    // The server refuses both lists to members who are not operators.
                    if (isOperator) {
                        bannedPager.loadMore()
                        mutedPager.loadMore()
                    }
                }
                .onFailure { _state.value = RestrictedUsersUiState(error = it.toUserMessage()) }
        }
        viewModelScope.launch {
            reconnections().collect {
                bannedPager.updateItems(loadedUsers::rebuild)
                mutedPager.updateItems(loadedUsers::rebuild)
            }
        }
    }

    fun loadMoreBanned() = bannedPager.loadMore()

    fun loadMoreMuted() = mutedPager.loadMore()

    private suspend fun channel(): GroupChannel = GroupChannel.awaitGetChannel(channelUrl)

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun RestrictedUsersRoute(viewModel: RestrictedUsersViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val bannedUsers by viewModel.bannedUsers.collectAsStateWithLifecycle()
    val mutedMembers by viewModel.mutedMembers.collectAsStateWithLifecycle()
    RestrictedUsersScreen(
        state = state,
        bannedUsers = bannedUsers,
        mutedMembers = mutedMembers,
        onBack = onBack,
        onLoadMoreBanned = viewModel::loadMoreBanned,
        onLoadMoreMuted = viewModel::loadMoreMuted,
    )
}

@Composable
fun RestrictedUsersScreen(
    state: RestrictedUsersUiState,
    bannedUsers: PagedState<UserItem>,
    mutedMembers: PagedState<UserItem>,
    onBack: () -> Unit,
    onLoadMoreBanned: () -> Unit,
    onLoadMoreMuted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier, topBar = { BackTopAppBar(stringResource(R.string.banned_and_muted_users), onBack) }) { padding ->
        val message = state.error ?: if (state.isOperator == false) stringResource(R.string.not_an_operator) else null
        when {
            message != null -> Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = if (state.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(padding).padding(16.dp),
            )
            state.isOperator == null -> FullScreenLoading(Modifier.padding(padding))
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text(stringResource(R.string.banned_users)) },
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text(stringResource(R.string.muted_members)) },
                    )
                }
                if (selectedTab == 0) {
                    PagedUserList(state = bannedUsers, onLoadMore = onLoadMoreBanned)
                } else {
                    PagedUserList(state = mutedMembers, onLoadMore = onLoadMoreMuted)
                }
            }
        }
    }
}
