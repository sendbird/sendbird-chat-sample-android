package com.sendbird.chat.compose.ui.grouplist

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.sendbird.android.channel.GroupChannel
import com.sendbird.chat.compose.ChannelListHandle
import com.sendbird.chat.compose.LocalSampleCustomization
import com.sendbird.chat.compose.LocalSampleNavigator
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.components.DialogAction
import kotlinx.coroutines.CoroutineScope

/** Where the group channel list shows what a sample adds. The defaults show nothing. */
class ChannelListSlots(
    val rowAccessory: @Composable (GroupChannelItem) -> Unit = {},
    val extraActions: (GroupChannelItem) -> List<DialogAction> = { emptyList() },
)

@Composable
internal fun rememberChannelListSlots(
    scope: CoroutineScope,
    channelOf: (String) -> GroupChannel?,
    showMessage: (String) -> Unit,
    refresh: () -> Unit,
): ChannelListSlots {
    val customization = LocalSampleCustomization.current
    val navigator = LocalSampleNavigator.current
    val currentChannelOf by rememberUpdatedState(channelOf)
    val currentShowMessage by rememberUpdatedState(showMessage)
    val currentRefresh by rememberUpdatedState(refresh)
    val handle = remember(scope, navigator) {
        object : ChannelListHandle {
            override val scope: CoroutineScope = scope
            override val navigator: SampleNavigator = navigator
            override fun channelOf(url: String): GroupChannel? = currentChannelOf(url)
            override fun showMessage(text: String) = currentShowMessage(text)
            override fun refresh() = currentRefresh()
        }
    }
    return remember(customization, handle) {
        ChannelListSlots(
            rowAccessory = { item -> customization.GroupChannelRowAccessory(item) },
            extraActions = { item -> customization.groupChannelActions(item, handle).map { DialogAction(it.label, it.onClick) } },
        )
    }
}
