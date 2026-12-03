package com.sendbird.chat.sample.openchannel.copymessage.compose

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.toRoute
import com.sendbird.android.message.BaseMessage
import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.ChatHandle
import com.sendbird.chat.compose.CustomAction
import com.sendbird.chat.compose.SampleCustomization
import com.sendbird.chat.compose.SampleNavigator
import com.sendbird.chat.compose.ui.chat.MessageItem
import com.sendbird.chat.compose.ui.navigation.sampleDestination

/** Copies a text or file message to another open channel, picked on a screen of this sample. */
class CopyMessageCustomization(private val copyLabel: String) : SampleCustomization() {

    override val channelKinds = listOf(ChannelKind.Open)

    override fun decorateMessage(message: BaseMessage, item: MessageItem): MessageItem =
        item.copy(hasExtraActions = item.canCopyToChannel)

    override fun messageActions(item: MessageItem, chat: ChatHandle): List<CustomAction> {
        if (!item.canCopyToChannel) return emptyList()
        return listOf(
            CustomAction(copyLabel) { chat.navigator.navigate(CopyMessageRoute(chat.channelUrl, item.messageId)) },
        )
    }

    override fun NavGraphBuilder.destinations(navigator: SampleNavigator) {
        sampleDestination<CopyMessageRoute> { entry ->
            val route = entry.toRoute<CopyMessageRoute>()
            CopyMessageScreen(
                viewModel = viewModel { CopyMessageViewModel(route.channelUrl, route.messageId) },
                onBack = navigator::back,
            )
        }
    }

    private val MessageItem.canCopyToChannel: Boolean
        get() = isSent && (kind == MessageItem.Kind.Text || kind == MessageItem.Kind.File)
}
