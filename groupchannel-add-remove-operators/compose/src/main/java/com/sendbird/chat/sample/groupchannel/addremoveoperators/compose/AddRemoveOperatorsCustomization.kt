package com.sendbird.chat.sample.groupchannel.addremoveoperators.compose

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

class AddRemoveOperatorsCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // Only operators can change roles, so the creator becomes the first operator of the channel.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(MemberRolesDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.member_roles))
        }
    }

    @Composable
    override fun MemberInfoExtras(member: MemberHandle) {
        OperatorSwitch(viewModel { OperatorRoleViewModel(member.channelUrl, member.userId) }, member)
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<MemberRolesDestination> { entry ->
            val channelUrl = entry.toRoute<MemberRolesDestination>().channelUrl
            MemberRolesRoute(
                viewModel = viewModel { MemberRolesViewModel(channelUrl) },
                onBack = { navigator.back() },
                onOpenMember = { userId -> navigator.navigate(MemberInfoDestination(channelUrl, userId)) },
            )
        }
    }
}

