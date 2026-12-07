package com.sendbird.chat.sample.groupchannel.operators.compose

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
import com.sendbird.chat.compose.ui.navigation.MemberInfoDestination
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class OperatorsCustomization : SampleCustomization() {

    override fun groupChannelCreateParams(params: GroupChannelCreateParams) {
        // A new channel has no operators otherwise, so the creator becomes the first one.
        SendbirdChat.currentUser?.let { params.operatorUserIds = listOf(it.userId) }
        // A distinct channel could be an existing one with these members, without these operators.
        params.isDistinct = false
    }

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(OperatorsDestination(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.operators))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<OperatorsDestination> { entry ->
            val channelUrl = entry.toRoute<OperatorsDestination>().channelUrl
            OperatorsRoute(
                viewModel = viewModel { OperatorsViewModel(channelUrl) },
                onBack = { navigator.back() },
                onOpenOperator = { userId -> navigator.navigate(MemberInfoDestination(channelUrl, userId)) },
            )
        }
    }
}

