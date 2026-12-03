package com.sendbird.chat.sample.openchannel.adminmessasge.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

/**
 * The shared open chat already shows admin messages: `toMessageItem()` in ChatModels.kt gives an
 * `AdminMessage` the kind `Admin`, and `AdminMessageRow` in MessageList.kt draws it as centered text
 * without a sender. Admin messages are sent from the Sendbird Dashboard or the Platform API, not from
 * the SDK.
 */
class AdminMessageApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
