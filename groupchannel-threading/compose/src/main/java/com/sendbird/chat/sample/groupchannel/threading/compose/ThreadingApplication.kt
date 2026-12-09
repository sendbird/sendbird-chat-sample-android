package com.sendbird.chat.sample.groupchannel.threading.compose

import com.sendbird.chat.compose.SampleApplication

class ThreadingApplication : SampleApplication() {
    override fun createCustomization() = ThreadingCustomization(this)
}
