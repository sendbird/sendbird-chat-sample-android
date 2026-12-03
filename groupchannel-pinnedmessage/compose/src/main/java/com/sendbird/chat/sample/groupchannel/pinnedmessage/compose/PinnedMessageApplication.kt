package com.sendbird.chat.sample.groupchannel.pinnedmessage.compose

import com.sendbird.chat.compose.SampleApplication

class PinnedMessageApplication : SampleApplication() {
    override fun createCustomization() = PinnedMessageCustomization(this)
}
