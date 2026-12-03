package com.sendbird.chat.sample.openchannel.categorizechannels.compose

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import com.sendbird.android.channel.OpenChannel
import com.sendbird.android.ktx.extension.channel.awaitGetChannel
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.navigation.OpenChatDestination
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.openlist.OpenChannelItem
import com.sendbird.chat.compose.ui.runCatchingCancellable

/** The custom type that puts an open channel in the "MEME" category. */
const val MEME_CHANNEL_TYPE = "MEME"

/** Marks a MEME channel in the open channel list, copied from the SDK channel when the list loads it. */
private data object Meme

/**
 * Categorizes open channels by their custom type. The main top bar opens the list of MEME channels,
 * where new channels are created with that custom type, and the chat of a MEME channel is marked.
 */
class CategorizeChannelsCustomization : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateOpenChannel(channel: OpenChannel, item: OpenChannelItem): OpenChannelItem =
        if (channel.customType == MEME_CHANNEL_TYPE) item.copy(extra = Meme) else item

    @Composable
    override fun OpenChannelRowAccessory(item: OpenChannelItem) {
        if (item.extra != Meme) return
        Text(stringResource(R.string.meme_channel), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
    }

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        TextButton(onClick = { navigator.navigate(MemeChannelsRoute) }) {
            Text(stringResource(R.string.meme))
        }
    }

    @Composable
    override fun ChatHeader(chat: ChatHandle) {
        var isMeme by remember(chat) { mutableStateOf(false) }
        LaunchedEffect(chat) {
            // The SDK caches the channel that the chat loaded, so this rarely goes to the server.
            runCatchingCancellable { OpenChannel.awaitGetChannel(chat.channelUrl) }
                .onSuccess { isMeme = it.customType == MEME_CHANNEL_TYPE }
        }
        if (!isMeme) return
        Surface(color = MaterialTheme.colorScheme.tertiaryContainer, modifier = Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.meme_channel),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<MemeChannelsRoute> {
            MemeChannelsScreen(
                viewModel = viewModel { MemeChannelsViewModel() },
                onBack = navigator::back,
                onOpenChannel = { navigator.navigate(OpenChatDestination(it)) },
            )
        }
    }
}
