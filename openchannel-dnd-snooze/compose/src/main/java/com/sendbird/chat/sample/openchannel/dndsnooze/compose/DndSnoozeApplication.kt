package com.sendbird.chat.sample.openchannel.dndsnooze.compose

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

/**
 * Do Not Disturb, a daily time range without push notifications, is part of the shared settings
 * screen: see SettingsScreen.kt and DoNotDisturb.kt. This sample adds snooze, which turns push
 * notifications off once until a given time, on a screen opened from the main top bar.
 */
class DndSnoozeApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)

        @Composable
        override fun MainTopBarActions(navigator: SampleNavigator) {
            TextButton(onClick = { navigator.navigate(SnoozeRoute) }) {
                Text(stringResource(R.string.snooze))
            }
        }

        override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
            sampleDestination<SnoozeRoute> {
                SnoozeScreen(viewModel = viewModel { SnoozeViewModel() }, onBack = navigator::back)
            }
        }
    }
}
