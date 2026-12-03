package com.sendbird.chat.sample.groupchannel.addremoveoperators.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.ktx.extension.channel.awaitAddOperators
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitRemoveOperators
import com.sendbird.chat.compose.MemberHandle
import com.sendbird.chat.compose.ui.components.CollectEvents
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

@Immutable
data class OperatorRoleUiState(
    val isLoaded: Boolean = false,
    val isOperator: Boolean = false,
    /** True when the current user is an operator of the channel. */
    val canChange: Boolean = false,
    val isUpdating: Boolean = false,
)

class OperatorRoleViewModel(private val channelUrl: String, private val userId: String) : ViewModel() {

    private val _state = MutableStateFlow(OperatorRoleUiState())
    val state: StateFlow<OperatorRoleUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl) }
                .onSuccess { channel ->
                    val member = channel.members.firstOrNull { it.userId == userId }
                    _state.update {
                        it.copy(
                            isLoaded = member != null,
                            isOperator = member?.role == Role.OPERATOR,
                            canChange = channel.myRole == Role.OPERATOR,
                        )
                    }
                }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    fun setOperator(operator: Boolean) {
        if (_state.value.isUpdating) return
        _state.update { it.copy(isUpdating = true) }
        viewModelScope.launch {
            runCatchingCancellable {
                val channel = GroupChannel.awaitGetChannel(channelUrl)
                if (operator) channel.awaitAddOperators(listOf(userId)) else channel.awaitRemoveOperators(listOf(userId))
            }
                .onSuccess {
                    val isMe = userId == SendbirdChat.currentUser?.userId
                    _state.update {
                        it.copy(isOperator = operator, canChange = if (isMe) operator else it.canChange, isUpdating = false)
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(isUpdating = false) }
                    _messages.send(e.toUserMessage())
                }
        }
    }
}

/** The role of a member, which operators can change. */
@Composable
fun OperatorSwitch(viewModel: OperatorRoleViewModel, member: MemberHandle) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEvents(viewModel.messages) { member.showMessage(it) }
    if (!state.isLoaded) return
    val enabled = state.canChange && !state.isUpdating
    ListItem(
        modifier = Modifier.fillMaxWidth().toggleable(
            value = state.isOperator,
            enabled = enabled,
            role = SemanticsRole.Switch,
            onValueChange = viewModel::setOperator,
        ),
        supportingContent = {
            Text(stringResource(if (state.canChange) R.string.operator_description else R.string.only_operators_change_roles))
        },
        trailingContent = { Switch(checked = state.isOperator, onCheckedChange = null, enabled = enabled) },
    ) {
        Text(stringResource(R.string.operator))
    }
}
