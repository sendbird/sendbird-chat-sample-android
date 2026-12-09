package com.sendbird.chat.sample.openchannel.compose

import com.sendbird.chat.compose.ChannelKind
import com.sendbird.chat.compose.SampleApplication
import com.sendbird.chat.compose.SampleCustomization

class OpenChannelBasicApplication : SampleApplication() {
    override fun createCustomization() = object : SampleCustomization() {
        override val channelKinds = listOf(ChannelKind.Open)
    }
}
