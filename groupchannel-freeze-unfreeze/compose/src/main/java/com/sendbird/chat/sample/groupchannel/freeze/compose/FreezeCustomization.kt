package com.sendbird.chat.sample.groupchannel.freeze.compose

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sendbird.android.SendbirdChat
import com.sendbird.android.channel.GroupChannel
import com.sendbird.android.channel.Role
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization

/**
 * Lets operators freeze and unfreeze a chat, and shows when a chat is frozen. The user is an operator
 * of the channels they create.
 */
class FreezeCustomization(private val context: Context) : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        params.operatorUserIds = listOfNotNull(SendbirdChat.currentUser?.userId)
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    /**
     * The server refuses messages from other members while the channel is frozen
     * (SendbirdError.ERR_CHANNEL_IS_FROZEN), so they are stopped here instead of being shown as failed.
     */
    override fun groupChatSendBlockedReason(channel: GroupChannel): String? {
        if (!channel.isFrozen || channel.myRole == Role.OPERATOR) return null
        return context.getString(R.string.channel_frozen_send_msg)
    }

    /** Only operators can freeze and unfreeze a channel. */
    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        val viewModel = freezeViewModel(chat)
        val state by viewModel.state.collectAsStateWithLifecycle()
        if (!state.isLoaded || !state.isOperator) return
        TextButton(onClick = { viewModel.toggle(onError = chat::showMessage) }, enabled = !state.isUpdating) {
            Text(stringResource(if (state.isFrozen) R.string.unfreeze else R.string.freeze))
        }
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        val state by freezeViewModel(chat).state.collectAsStateWithLifecycle()
        if (!state.isFrozen) return
        Surface(color = MaterialTheme.colorScheme.errorContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.channel_frozen),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
    }
}

/** Scoped to the chat's destination, so the top bar and the header share it. */
@Composable
private fun freezeViewModel(chat: ChatHandle): FreezeViewModel =
    viewModel(key = "freeze") { FreezeViewModel(chat.channelUrl) }
