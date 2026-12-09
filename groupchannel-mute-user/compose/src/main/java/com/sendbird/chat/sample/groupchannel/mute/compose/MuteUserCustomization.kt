package com.sendbird.chat.sample.groupchannel.mute.compose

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
import com.sendbird.chat.compose.ui.navigation.MemberInfoDestination
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class MuteUserCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // Only operators can mute members, so the creator becomes the first operator of the channel.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(MemberMuteStatesDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.mute_states))
        }
    }

    @Composable
    override fun MemberInfoExtras(member: MemberHandle) {
        if (member.userId == SendbirdChat.currentUser?.userId) return
        MuteSwitch(viewModel { MuteStateViewModel(member.channelUrl, member.userId) }, member)
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<MemberMuteStatesDestination> { entry ->
            val channelUrl = entry.toRoute<MemberMuteStatesDestination>().channelUrl
            MemberMuteStatesRoute(
                viewModel = viewModel { MemberMuteStatesViewModel(channelUrl) },
                onBack = { navigator.back() },
                onOpenMember = { userId -> navigator.navigate(MemberInfoDestination(channelUrl, userId)) },
            )
        }
    }
}

