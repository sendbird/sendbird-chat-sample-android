package com.sendbird.chat.sample.openchannel.threading.compose

import com.sendbird.chat.compose.SampleApplication

class OpenChannelThreadingApplication : SampleApplication() {
    override fun createCustomization() = ThreadingCustomization(this)
}
