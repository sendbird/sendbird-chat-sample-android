package com.sendbird.chat.sample.groupchannel.scheduledmessage.compose

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.sampleContainer
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import kotlinx.serialization.Serializable

@Serializable
data class ScheduledMessagesRoute(val channelUrl: String)

/**
 * The clock button in a chat opens the channel's scheduled messages, where new messages are
 * scheduled and pending ones are sent now, rescheduled or canceled. The server sends a scheduled
 * message at its time, and the chat then shows it like any other message.
 */
class ScheduledMessageCustomization : SampleCustomization() {

    @Composable
    override fun ChatTopBarActions(chat: ChatHandle) {
        IconButton(onClick = { chat.navigator.navigate(ScheduledMessagesRoute(chat.channelUrl)) }) {
            Icon(painterResource(R.drawable.ic_schedule), contentDescription = stringResource(R.string.scheduled_messages))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<ScheduledMessagesRoute> { entry ->
            val channelUrl = entry.toRoute<ScheduledMessagesRoute>().channelUrl
            val appContext = LocalContext.current.applicationContext
            val appScope = appContext.sampleContainer.appScope
            ScheduledMessagesScreen(
                viewModel = viewModel { ScheduledMessagesViewModel(channelUrl, appContext, appScope) },
                onBack = navigator::back,
            )
        }
    }
}
