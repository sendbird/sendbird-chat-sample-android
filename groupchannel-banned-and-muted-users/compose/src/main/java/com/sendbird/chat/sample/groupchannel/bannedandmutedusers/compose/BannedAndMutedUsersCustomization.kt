package com.sendbird.chat.sample.groupchannel.bannedandmutedusers.compose

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.SendbirdChat
import com.sendbird.android.params.GroupChannelCreateParams
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class BannedAndMutedUsersCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // Only operators can list banned and muted users, so the creator becomes the first operator of the channel.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(RestrictedUsersDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_block), contentDescription = stringResource(R.string.banned_and_muted_users))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<RestrictedUsersDestination> { entry ->
            val channelUrl = entry.toRoute<RestrictedUsersDestination>().channelUrl
            RestrictedUsersRoute(
                viewModel = viewModel { RestrictedUsersViewModel(channelUrl) },
                onBack = { navigator.back() },
            )
        }
    }
}

