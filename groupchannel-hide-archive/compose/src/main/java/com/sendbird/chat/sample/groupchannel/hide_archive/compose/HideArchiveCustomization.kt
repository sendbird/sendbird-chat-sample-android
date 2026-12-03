package com.sendbird.chat.sample.groupchannel.hide_archive.compose

import android.content.Context
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import com.sendbird.android.channel.query.HiddenChannelFilter
import com.sendbird.android.ktx.extension.channel.awaitHide
import com.sendbird.android.params.GroupChannelListQueryParams
import com.sendbird.chat.compose.ChannelListHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.grouplist.GroupChannelItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination
import com.sendbird.chat.compose.ui.runCatchingCancellable
import com.sendbird.chat.compose.ui.toUserMessage
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable
data object HiddenChannelsDestination

/**
 * Hides and archives channels from the channel list, and lists them on a screen of their own.
 *
 * Both take a channel out of the list. A hidden channel comes back when it gets a new message. An
 * archived channel stays out until the user unarchives it.
 */
class HideArchiveCustomization(private val context: Context) : SampleCustomization() {

    override fun groupChannelListQueryParams(params: GroupChannelListQueryParams) {
        params.hiddenChannelFilter = HiddenChannelFilter.UNHIDDEN
    }

    override fun groupChannelActions(item: GroupChannelItem, list: ChannelListHandle): List<CustomAction> = listOf(
        CustomAction(context.getString(R.string.hide)) { hide(item, list, archive = false) },
        CustomAction(context.getString(R.string.archive)) { hide(item, list, archive = true) },
    )

    private fun hide(item: GroupChannelItem, list: ChannelListHandle, archive: Boolean) {
        val channel = list.channelOf(item.url) ?: return
        list.scope.launch {
            runCatchingCancellable { channel.awaitHide(hidePreviousMessages = false, allowAutoUnhide = !archive) }
                .onSuccess { list.showMessage(context.getString(if (archive) R.string.channel_archived else R.string.channel_hidden)) }
                .onFailure { list.showMessage(it.toUserMessage()) }
        }
    }

    @Composable
    override fun MainTopBarActions(navigator: SampleNavigator) {
        TextButton(onClick = { navigator.navigate(HiddenChannelsDestination) }) {
            Text(stringResource(R.string.hidden_channels_short))
        }
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<HiddenChannelsDestination> {
            HiddenChannelsRoute(viewModel = viewModel { HiddenChannelsViewModel() }, navigator = navigator)
        }
    }
}
