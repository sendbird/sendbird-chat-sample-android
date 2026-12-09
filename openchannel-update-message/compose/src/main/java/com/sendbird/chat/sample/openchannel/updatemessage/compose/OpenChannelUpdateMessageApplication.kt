package com.sendbird.chat.sample.openchannel.updatemessage.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared app already updates messages: a long press on a text message of the current user
 * offers Edit, the input then edits that message, and `OpenChatViewModel.onSend` sends the change
 * with `awaitUpdateUserMessage`. Other users' updates arrive through the open channel handler
 * (`SendbirdFlows.openChannelEvents`).
 */
class OpenChannelUpdateMessageApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
