package com.sendbird.chat.sample.groupchannel.onlinemembers.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.ApplicationUserListQueryParams
import com.sendbird.android.user.User
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.EmptyListText
import com.sendbird.chat.compose.ui.components.FullScreenLoading
import com.sendbird.chat.compose.ui.components.LoadError
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.components.UserRow
import com.sendbird.chat.compose.ui.components.rememberListTimestampText
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class OnlineMembersDestination(val channelUrl: String)

@Immutable
data class OnlineMemberItem(val user: UserItem, val isOnline: Boolean, val lastSeenAt: Long)

@Immutable
data class OnlineMembersUiState(
    /** Null until the first load finished. */
    val members: List<OnlineMemberItem>? = null,
    val error: String? = null,
)

class OnlineMembersViewModel(private val channelUrl: String) : ViewModel() {

    private val _state = MutableStateFlow(OnlineMembersUiState())
    val state: StateFlow<OnlineMembersUiState> = _state.asStateFlow()

    private var job: Job? = null

    private val loadedUsers = LoadedUsers()

    init {
        viewModelScope.launch {
            reconnections().collect {
                _state.update { state ->
                    state.copy(members = state.members?.map { it.copy(user = loadedUsers.rebuild(it.user)) })
                }
            }
        }
    }

    /**
     * The members of a channel carry the connection status they had when the channel was loaded.
     * The application user list returns the current status, so the members are looked up there.
     * An empty ID filter is not sent at all, and the query would return every user of the
     * application, so a channel without members in its member list is shown as empty.
     */
    fun refresh() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            runCatchingCancellable {
                val memberIds = GroupChannel.awaitGetChannel(channelUrl).members.map { it.userId }
                if (memberIds.isEmpty()) return@runCatchingCancellable emptyList()
                val query = SendbirdChat.createApplicationUserListQuery(
                    ApplicationUserListQueryParams().apply {
                        userIdsFilter = memberIds
                        limit = PAGE_SIZE
                    },
                )
                buildList<User> { while (query.hasNext) addAll(query.awaitNext()) }
                    .map { OnlineMemberItem(loadedUsers.toUserItem(it), it.connectionStatus == User.ConnectionStatus.ONLINE, it.lastSeenAt) }
                    .sortedBy { it.user.nickname.ifBlank { it.user.userId }.lowercase() }
            }
                .onSuccess { members -> _state.value = OnlineMembersUiState(members = members) }
                .onFailure { e -> _state.update { it.copy(error = e.toUserMessage()) } }
        }
    }

    private companion object {
        const val PAGE_SIZE = 100
    }
}

@Composable
fun OnlineMembersRoute(viewModel: OnlineMembersViewModel, onBack: () -> Unit, onOpenMember: (userId: String) -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                viewModel.refresh()
                delay(REFRESH_INTERVAL_MILLIS)
            }
        }
    }
    OnlineMembersScreen(state = state, onBack = onBack, onRetry = viewModel::refresh, onOpenMember = onOpenMember)
}

/** Every member with their connection status, which is checked again every minute while the screen is shown. */
@Composable
fun OnlineMembersScreen(
    state: OnlineMembersUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onOpenMember: (userId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier, topBar = { BackTopAppBar(stringResource(R.string.online_members), onBack) }) { padding ->
        val members = state.members
        val contentModifier = Modifier.fillMaxSize().padding(padding)
        when {
            members == null && state.error != null -> LoadError(state.error, onRetry = onRetry, modifier = contentModifier)
            members == null -> FullScreenLoading(contentModifier)
            members.isEmpty() -> EmptyListText(contentModifier)
            else -> LazyColumn(contentPadding = padding, modifier = Modifier.fillMaxSize()) {
                items(members, key = { it.user.userId }) { member ->
                    UserRow(
                        user = member.user,
                        supportingText = if (!member.isOnline && member.lastSeenAt > 0) {
                            stringResource(R.string.last_seen, rememberListTimestampText(member.lastSeenAt))
                        } else {
                            member.user.userId
                        },
                        onClick = { onOpenMember(member.user.userId) },
                        trailing = if (member.isOnline) {
                            { StatusLabel(stringResource(R.string.online)) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun StatusLabel(text: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

private const val REFRESH_INTERVAL_MILLIS = 60_000L
