package com.sendbird.chat.sample.groupchannel.membersandoperators.compose

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.MemberInfoDestination
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class MembersAndOperatorsCustomization : SampleCustomization() {

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(MembersAndOperatorsDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.members_and_operators))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<MembersAndOperatorsDestination> { entry ->
            val channelUrl = entry.toRoute<MembersAndOperatorsDestination>().channelUrl
            MembersAndOperatorsRoute(
                viewModel = viewModel { MembersAndOperatorsViewModel(channelUrl) },
                onBack = { navigator.back() },
                onOpenMember = { userId -> navigator.navigate(MemberInfoDestination(channelUrl, userId)) },
            )
        }
    }
}

