package com.sendbird.chat.compose.ui.invite

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitInvite
import com.sendbird.android.ktx.extension.user.query.awaitNext
import com.sendbird.android.params.ApplicationUserListQueryParams
import com.sendbird.chat.compose.data.reconnections
import com.sendbird.chat.compose.ui.PageSource
import com.sendbird.chat.compose.ui.PagedState
import com.sendbird.chat.compose.ui.QueryPager
import com.sendbird.chat.compose.ui.components.LoadedUsers
import com.sendbird.chat.compose.ui.components.UserItem
import com.sendbird.chat.compose.ui.navigation.InviteMembersDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class InviteMembersUiState(
    val selectedIds: Set<String> = emptySet(),
    val isInviting: Boolean = false,
)

sealed interface InviteMembersEvent {
    data object Invited : InviteMembersEvent
    data class Failed(val message: String) : InviteMembersEvent
}

class InviteMembersViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val channelUrl = savedStateHandle.toRoute<InviteMembersDestination>().channelUrl

    private val _state = MutableStateFlow(InviteMembersUiState())
    val state: StateFlow<InviteMembersUiState> = _state.asStateFlow()

    private val _events = Channel<InviteMembersEvent>(Channel.BUFFERED)
    val events: Flow<InviteMembersEvent> = _events.receiveAsFlow()

    private val channel = CompletableDeferred<GroupChannel>()

    private val loadedUsers = LoadedUsers()

    private val pager = QueryPager(viewModelScope) {
        /**
         * #################### SECURITY TIPS ####################
         * Before launching, review "Allow retrieving user list" in Sendbird Dashboard > Settings > Application >
         * Security > Access control list. It is on by default so that samples run without setup.
         * Most apps should turn it off, because while it is on, any user can list your users.
         * #################### SECURITY TIPS ####################
         */
        val query = SendbirdChat.createApplicationUserListQuery(ApplicationUserListQueryParams(limit = PAGE_SIZE))
        PageSource(hasNext = { query.hasNext }) {
            val memberIds = channel.await().members.map { it.userId }.toSet()
            loadedUsers.toUserItems(query.awaitNext().filter { it.userId !in memberIds })
        }
    }
    val users: StateFlow<PagedState<UserItem>> = pager.state

    init {
        viewModelScope.launch {
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl) }
                .onSuccess { channel.complete(it) }
                .onFailure { channel.completeExceptionally(it) }
        }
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

    fun invite() {
        val selected = _state.value.selectedIds
        if (selected.isEmpty() || _state.value.isInviting) return
        _state.update { it.copy(isInviting = true) }
        viewModelScope.launch {
            runCatchingCancellable { channel.await().awaitInvite(selected.toList()) }
                .onSuccess { _events.send(InviteMembersEvent.Invited) }
                .onFailure { e ->
                    _state.update { it.copy(isInviting = false) }
                    _events.send(InviteMembersEvent.Failed(e.toUserMessage()))
                }
        }
    }

    private companion object {
        const val PAGE_SIZE = 30
    }
}
