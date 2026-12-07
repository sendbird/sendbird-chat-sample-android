package com.sendbird.chat.sample.groupchannel.ban.compose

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
import com.sendbird.chat.compose.MemberHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class BanUnbanUserCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // Only operators can ban users, so the creator becomes the first operator of the channel.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(BannedUsersDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_block), contentDescription = stringResource(R.string.banned_users))
        }
    }

    @Composable
    override fun MemberInfoExtras(member: MemberHandle) {
        BanControl(viewModel { BanStateViewModel(member.channelUrl, member.userId) }, member)
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<BannedUsersDestination> { entry ->
            val channelUrl = entry.toRoute<BannedUsersDestination>().channelUrl
            BannedUsersRoute(
                viewModel = viewModel { BannedUsersViewModel(channelUrl) },
                onBack = { navigator.back() },
            )
        }
    }
}

