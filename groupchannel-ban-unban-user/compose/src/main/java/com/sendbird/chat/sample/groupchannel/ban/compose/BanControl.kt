package com.sendbird.chat.sample.groupchannel.ban.compose

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.ktx.extension.channel.awaitBanUser
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.android.ktx.extension.channel.awaitUnbanUser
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
import com.sendbird.chat.compose.R as CommonR

@Immutable
data class BanStateUiState(
    /** False until the member is loaded, and for the current user, who can't ban themselves. */
    val isShown: Boolean = false,
    val name: String = "",
    /** True when the current user is an operator of the channel. */
    val canBan: Boolean = false,
    val isBanned: Boolean = false,
    val isUpdating: Boolean = false,
)

class BanStateViewModel(private val channelUrl: String, private val userId: String) : ViewModel() {

    private val _state = MutableStateFlow(BanStateUiState())
    val state: StateFlow<BanStateUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            runCatchingCancellable { GroupChannel.awaitGetChannel(channelUrl) }
                .onSuccess { channel ->
                    val member = channel.members.firstOrNull { it.userId == userId }
                    _state.update {
                        it.copy(
                            isShown = member != null && userId != SendbirdChat.currentUser?.userId,
                            name = member?.nickname.orEmpty().ifBlank { userId },
                            canBan = channel.myRole == Role.OPERATOR,
                        )
                    }
                }
                .onFailure { _messages.send(it.toUserMessage()) }
        }
    }

    /** Bans the user until an operator unbans them. A banned user is no longer a member of the channel. */
    fun ban(reason: String) = update(banned = true) { it.awaitBanUser(userId, reason, BAN_INDEFINITELY) }

    fun unban() = update(banned = false) { it.awaitUnbanUser(userId) }

    private fun update(banned: Boolean, call: suspend (GroupChannel) -> Unit) {
        if (_state.value.isUpdating) return
        _state.update { it.copy(isUpdating = true) }
        viewModelScope.launch {
            runCatchingCancellable { call(GroupChannel.awaitGetChannel(channelUrl)) }
                .onSuccess { _state.update { it.copy(isBanned = banned, isUpdating = false) } }
                .onFailure { e ->
                    _state.update { it.copy(isUpdating = false) }
                    _messages.send(e.toUserMessage())
                }
        }
    }

    private companion object {
        const val BAN_INDEFINITELY = -1
    }
}

/** Bans the member, or unbans the user again right after a ban. */
@Composable
fun BanControl(viewModel: BanStateViewModel, member: MemberHandle) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEvents(viewModel.messages) { member.showMessage(it) }
    if (!state.isShown) return
    var isConfirming by rememberSaveable { mutableStateOf(false) }
    val enabled = state.canBan && !state.isUpdating
    ListItem(
        supportingContent = {
            val description = when {
                !state.canBan -> R.string.only_operators_ban
                state.isBanned -> R.string.member_banned
                else -> R.string.ban_member_description
            }
            Text(stringResource(description))
        },
        trailingContent = {
            if (state.isBanned) {
                OutlinedButton(onClick = viewModel::unban, enabled = enabled) { Text(stringResource(R.string.unban)) }
            } else {
                OutlinedButton(onClick = { isConfirming = true }, enabled = enabled) { Text(stringResource(R.string.ban)) }
            }
        },
    ) {
        Text(stringResource(R.string.ban_member))
    }
    if (isConfirming) {
        val reason = stringResource(R.string.ban_reason)
        AlertDialog(
            onDismissRequest = { isConfirming = false },
            text = { Text(stringResource(R.string.ban_confirm, state.name)) },
            confirmButton = {
                TextButton(onClick = {
                    isConfirming = false
                    viewModel.ban(reason)
                }) { Text(stringResource(R.string.ban)) }
            },
            dismissButton = {
                TextButton(onClick = { isConfirming = false }) { Text(stringResource(CommonR.string.cancel)) }
            },
        )
    }
}
