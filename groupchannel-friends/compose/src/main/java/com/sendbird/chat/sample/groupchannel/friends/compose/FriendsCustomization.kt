package com.sendbird.chat.sample.groupchannel.friends.compose

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class FriendsCustomization : SampleCustomization() {

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        IconButton(onClick = { navigator.navigate(FriendsDestination) }) {
            Icon(painterResource(R.drawable.ic_group), contentDescription = stringResource(R.string.friends))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<FriendsDestination> { entry ->
            FriendsRoute(
                viewModel = viewModel { FriendsViewModel() },
                onBack = { navigator.back() },
                onAddFriends = { navigator.navigate(AddFriendsDestination) },
            )
        }
        sampleDestination<AddFriendsDestination> { entry ->
            AddFriendsRoute(
                viewModel = viewModel { AddFriendsViewModel() },
                onBack = { navigator.back() },
            )
        }
    }
}

