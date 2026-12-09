package com.sendbird.chat.sample.openchannel.friends.compose

import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.sampleDestination

class FriendsApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)

        @Composable
        override fun MainTopBarActions(navigator: SampleNavigator) {
            TextButton(onClick = { navigator.navigate(FriendsRoute) }) {
                Text(stringResource(R.string.friends))
            }
        }

        override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
            sampleDestination<FriendsRoute> {
                FriendsScreen(
                    viewModel = viewModel { FriendsViewModel() },
                    onBack = navigator::back,
                    onAddFriends = { navigator.navigate(AddFriendsRoute) },
                )
            }
            sampleDestination<AddFriendsRoute> {
                AddFriendsScreen(viewModel = viewModel { AddFriendsViewModel() }, onBack = navigator::back)
            }
        }
    }
}
