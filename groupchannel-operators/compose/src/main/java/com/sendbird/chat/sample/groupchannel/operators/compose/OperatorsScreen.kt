package com.sendbird.chat.sample.groupchannel.operators.compose

import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.user.query.OperatorListQuery
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.BackTopAppBar
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.PagedUserList
import com.sendbird.chat.compose.ui.components.UserItem
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data class OperatorsDestination(val channelUrl: String)

class OperatorsViewModel(channelUrl: String) : ViewModel() {

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        var query: OperatorListQuery? = null
        PageSource(hasNext = { query?.hasNext ?: true }) {
            val operatorQuery = query ?: GroupChannel.awaitGetChannel(channelUrl)
                .createOperatorListQuery(PAGE_SIZE)
                .also { query = it }
            loadedUsers.toUserItems(operatorQuery.awaitNext())
        }
    }
    val operators: StateFlow<PagedState<UserItem>> = pager.state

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

@Composable
fun OperatorsRoute(viewModel: OperatorsViewModel, onBack: () -> Unit, onOpenOperator: (userId: String) -> Unit) {
    val operators by viewModel.operators.collectAsStateWithLifecycle()
    OperatorsScreen(operators = operators, onBack = onBack, onLoadMore = viewModel::loadMore, onOpenOperator = onOpenOperator)
}

@Composable
fun OperatorsScreen(
    operators: PagedState<UserItem>,
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenOperator: (userId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(modifier = modifier, topBar = { BackTopAppBar(stringResource(R.string.operators), onBack) }) { padding ->
        PagedUserList(
            state = operators,
            onLoadMore = onLoadMore,
            contentPadding = padding,
            onUserClick = { onOpenOperator(it.userId) },
        )
    }
}
