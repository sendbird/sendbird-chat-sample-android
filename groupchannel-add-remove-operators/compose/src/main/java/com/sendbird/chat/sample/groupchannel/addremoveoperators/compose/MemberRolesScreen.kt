package com.sendbird.chat.sample.groupchannel.addremoveoperators.compose

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.MemberListQueryParams
import com.sendbird.android.user.query.MemberListQuery
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.PagedList
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.components.UserRow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class MemberRolesDestination(val channelUrl: String)

@Immutable
data class MemberRoleItem(val user: UserItem, val isOperator: Boolean)

class MemberRolesViewModel(channelUrl: String) : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        var query: MemberListQuery? = null
        PageSource(hasNext = { query?.hasNext ?: true }) {
            val memberQuery = query ?: GroupChannel.awaitGetChannel(channelUrl)
                .createMemberListQuery(MemberListQueryParams(limit = PAGE_SIZE))
                .also { query = it }
            memberQuery.awaitNext().map { MemberRoleItem(loadedUsers.toUserItem(it), isOperator = it.role == Role.OPERATOR) }
        }
    }
    val members: StateFlow<PagedState<MemberRoleItem>> = pager.state

    /** True after a member was opened, whose role may have changed there. */
    private var isStale = false

    init {
        pager.loadMore()
        viewModelScope.launch {
            reconnections().collect {
                pager.updateItems { items -> items.map { it.copy(user = loadedUsers.rebuild(it.user)) } }
            }
        }
    }

    fun loadMore() = pager.loadMore()

    fun onOpenMember() {
        isStale = true
    }

    fun onResume() {
        if (isStale) {
            isStale = false
            pager.refresh()
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}

@Composable
fun MemberRolesRoute(viewModel: MemberRolesViewModel, onBack: () -> Unit, onOpenMember: (userId: String) -> Unit) {
    val members by viewModel.members.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    MemberRolesScreen(
        members = members,
        onBack = onBack,
        onLoadMore = viewModel::loadMore,
        onOpenMember = { userId ->
            viewModel.onOpenMember()
            onOpenMember(userId)
        },
    )
}

@Composable
fun MemberRolesScreen(
    members: PagedState<MemberRoleItem>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenMember: (userId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier, topBar = { BackTopAppBar(stringResource(R.string.member_roles), onBack) }) { padding ->
        PagedList(members, onLoadMore, key = { it.user.userId }, contentPadding = padding) { item ->
            UserRow(
                user = item.user,
                onClick = { onOpenMember(item.user.userId) },
                trailing = if (item.isOperator) {
                    { StatusLabel(stringResource(R.string.operator)) }
                } else {
                    null
                },
            )
        }
    }
}

@Composable
fun StatusLabel(text: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}
